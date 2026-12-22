package com.openminis.app.memory.v2

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.minispro.core.memory.BiTemporalFact
import com.minispro.core.memory.BiTemporalMemoryCore
import com.minispro.core.memory.MemoryEdge
import com.minispro.core.memory.MemoryEntityNode
import com.minispro.core.memory.MemoryFactKind
import com.minispro.core.memory.MemoryFactStatus
import com.minispro.core.memory.RankedMemoryHit
import com.openminis.app.shared.JiebaEngine
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class VisualMemoryItem(
    val id: String,
    val filePath: String,
    val pHash: Long,
    val appPackage: String?,
    val caption: String,
    val ocrText: String,
    val linkedEntityId: String?,
    val capturedAtMs: Long,
)

@Serializable
data class HybridRecallResult(
    val hit: RankedMemoryHit,
    val fact: BiTemporalFact? = null,
    val visual: VisualMemoryItem? = null,
    val snippet: String = "",
)

/**
 * Dedicated SQLite + FTS5 database for MinisPro Memory v2.
 * Uses OpenMinis's existing CppJieba JNI engine (`JiebaEngine`) to pre-tokenize
 * Chinese text into FTS5 columns so BM25 recall is instant and accurate without
 * touching the upstream `AppDatabase` schema.
 */
class MemoryV2Store(private val context: Context) :
    SQLiteOpenHelper(context, "minispro_memory_v2.db", null, 1) {

    private val jieba by lazy { JiebaEngine(context.applicationContext) }

    @Volatile
    private var ftsModeCache: String? = null

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
        db.execSQL(
            """
            CREATE TABLE facts (
                id TEXT PRIMARY KEY,
                subject_key TEXT NOT NULL,
                kind TEXT NOT NULL,
                content TEXT NOT NULL,
                tokens TEXT NOT NULL,
                status TEXT NOT NULL,
                valid_from_ms INTEGER NOT NULL,
                valid_to_ms INTEGER,
                superseded_by_id TEXT,
                source_session_id TEXT,
                source_message_id TEXT,
                confidence REAL NOT NULL,
                access_count INTEGER NOT NULL DEFAULT 0,
                pinned INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE entities (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                summary TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE edges (
                id TEXT PRIMARY KEY,
                subject_id TEXT NOT NULL,
                predicate TEXT NOT NULL,
                object_id TEXT NOT NULL,
                valid_from_ms INTEGER NOT NULL,
                valid_to_ms INTEGER,
                evidence_fact_id TEXT,
                weight REAL NOT NULL DEFAULT 1.0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE visual_items (
                id TEXT PRIMARY KEY,
                file_path TEXT NOT NULL,
                phash INTEGER NOT NULL,
                app_package TEXT,
                caption TEXT NOT NULL,
                ocr_text TEXT NOT NULL,
                tokens TEXT NOT NULL,
                linked_entity_id TEXT,
                captured_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE transcript_index (
                id TEXT PRIMARY KEY,
                session_id TEXT NOT NULL,
                message_id TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                tokens TEXT NOT NULL,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_facts_subject ON facts(subject_key)")
        db.execSQL("CREATE INDEX idx_edges_subj ON edges(subject_id)")
        db.execSQL("CREATE INDEX idx_edges_obj ON edges(object_id)")
        db.execSQL("CREATE INDEX idx_visual_app ON visual_items(app_package)")
        ensureFtsTable(db)
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        if (!db.isReadOnly) {
            ensureFtsTable(db)
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        ensureFtsTable(db)
    }

    /**
     * Android's system SQLite often omits `fts5` (observed on ColorOS / Android 16).
     * Probe `fts5` -> `fts4` -> `none` (plain token scan) so Memory v2 never crashes.
     */
    private fun ensureFtsTable(db: SQLiteDatabase): String {
        db.execSQL("CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
        val saved = readFtsModeFromMeta(db)
        if (saved == FTS_NONE) {
            ftsModeCache = FTS_NONE
            return FTS_NONE
        }
        if ((saved == FTS_5 || saved == FTS_4) && tableExists(db, "facts_fts")) {
            ftsModeCache = saved
            return saved
        }
        val mode = when {
            tryExecFts(db, "CREATE VIRTUAL TABLE IF NOT EXISTS facts_fts USING fts5(id UNINDEXED, tokens)") -> FTS_5
            tryExecFts(db, "CREATE VIRTUAL TABLE IF NOT EXISTS facts_fts USING fts4(id, tokens, notindexed=id)") -> FTS_4
            else -> FTS_NONE
        }
        val cv = ContentValues().apply {
            put("k", META_FTS_MODE)
            put("v", mode)
        }
        db.insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        ftsModeCache = mode
        return mode
    }

    private fun currentFtsMode(db: SQLiteDatabase): String {
        ftsModeCache?.let { return it }
        val saved = readFtsModeFromMeta(db)
        if (saved != null) {
            ftsModeCache = saved
            return saved
        }
        return if (!db.isReadOnly) ensureFtsTable(db) else FTS_NONE
    }

    private fun readFtsModeFromMeta(db: SQLiteDatabase): String? =
        runCatching {
            db.rawQuery("SELECT v FROM meta WHERE k = ?", arrayOf(META_FTS_MODE)).use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()

    private fun tableExists(db: SQLiteDatabase, name: String): Boolean =
        runCatching {
            db.rawQuery("SELECT 1 FROM sqlite_master WHERE name = ? LIMIT 1", arrayOf(name)).use { it.moveToFirst() }
        }.getOrDefault(false)

    private fun tryExecFts(db: SQLiteDatabase, sql: String): Boolean =
        runCatching {
            db.execSQL(sql)
            true
        }.getOrDefault(false)

    /** Zero-LLM-cost indexing for every user/assistant message as chats happen. */
    fun indexTranscript(sessionId: String, messageId: String, role: String, content: String, createdAtMs: Long = System.currentTimeMillis()) {
        if (content.isBlank()) return
        val tokens = tokenizeZh(content)
        val cv = ContentValues().apply {
            put("id", "$sessionId:$messageId")
            put("session_id", sessionId)
            put("message_id", messageId)
            put("role", role)
            put("content", content.take(8000))
            put("tokens", tokens)
            put("created_at_ms", createdAtMs)
        }
        writableDatabase.insertWithOnConflict("transcript_index", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Inserts a bi-temporal fact, automatically superseding any active fact on the same subjectKey. */
    fun upsertFactSuperseding(
        subjectKey: String,
        kind: MemoryFactKind,
        content: String,
        sourceSessionId: String? = null,
        sourceMessageId: String? = null,
        confidence: Float = 0.85f,
        nowMs: Long = System.currentTimeMillis(),
    ): BiTemporalFact {
        val db = writableDatabase
        val newId = "f_${UUID.randomUUID().toString().take(8)}"
        val incoming = BiTemporalFact(
            id = newId,
            subjectKey = subjectKey,
            kind = kind,
            content = content,
            status = MemoryFactStatus.ACTIVE,
            validFromMs = nowMs,
            sourceSessionId = sourceSessionId,
            sourceMessageId = sourceMessageId,
            confidence = confidence,
        )
        val activeSameSubject = listFacts(includeSuperseded = false).firstOrNull {
            it.subjectKey == subjectKey
        }
        if (activeSameSubject != null && activeSameSubject.content == content) {
            return activeSameSubject
        }
        val existingActive = activeSameSubject?.takeIf { it.content != content }
        db.beginTransaction()
        try {
            if (existingActive != null) {
                val (retired, _) = BiTemporalMemoryCore.supersede(existingActive, incoming, nowMs)
                val upd = ContentValues().apply {
                    put("status", retired.status.name)
                    put("valid_to_ms", retired.validToMs)
                    put("superseded_by_id", retired.supersededById)
                }
                db.update("facts", upd, "id = ?", arrayOf(retired.id))
            }
            val tokens = tokenizeZh(content)
            val cv = ContentValues().apply {
                put("id", incoming.id)
                put("subject_key", incoming.subjectKey)
                put("kind", incoming.kind.name)
                put("content", incoming.content)
                put("tokens", tokens)
                put("status", incoming.status.name)
                put("valid_from_ms", incoming.validFromMs)
                putNull("valid_to_ms")
                putNull("superseded_by_id")
                put("source_session_id", incoming.sourceSessionId)
                put("source_message_id", incoming.sourceMessageId)
                put("confidence", incoming.confidence)
                put("access_count", 0)
                put("pinned", 0)
            }
            val rowId = db.insertOrThrow("facts", null, cv)
            when (currentFtsMode(db)) {
                FTS_5 -> runCatching {
                    db.execSQL("INSERT INTO facts_fts(rowid, id, tokens) VALUES (?, ?, ?)", arrayOf<Any>(rowId, incoming.id, tokens))
                }
                FTS_4 -> runCatching {
                    db.execSQL("INSERT INTO facts_fts(docid, id, tokens) VALUES (?, ?, ?)", arrayOf<Any>(rowId, incoming.id, tokens))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return incoming
    }

    fun upsertEntity(entity: MemoryEntityNode) {
        val cv = ContentValues().apply {
            put("id", entity.id)
            put("name", entity.name)
            put("type", entity.type)
            put("summary", entity.summary)
        }
        writableDatabase.insertWithOnConflict("entities", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun upsertEdge(edge: MemoryEdge) {
        val cv = ContentValues().apply {
            put("id", edge.id)
            put("subject_id", edge.subjectId)
            put("predicate", edge.predicate)
            put("object_id", edge.objectId)
            put("valid_from_ms", edge.validFromMs)
            if (edge.validToMs != null) put("valid_to_ms", edge.validToMs) else putNull("valid_to_ms")
            put("evidence_fact_id", edge.evidenceFactId)
            put("weight", edge.weight)
        }
        writableDatabase.insertWithOnConflict("edges", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun saveVisualItem(item: VisualMemoryItem) {
        val cv = ContentValues().apply {
            put("id", item.id)
            put("file_path", item.filePath)
            put("phash", item.pHash)
            put("app_package", item.appPackage)
            put("caption", item.caption)
            put("ocr_text", item.ocrText)
            put("tokens", tokenizeZh("${item.caption} ${item.ocrText} ${item.appPackage.orEmpty()}"))
            put("linked_entity_id", item.linkedEntityId)
            put("captured_at_ms", item.capturedAtMs)
        }
        writableDatabase.insertWithOnConflict("visual_items", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listFacts(includeSuperseded: Boolean = true, asOfMs: Long? = null): List<BiTemporalFact> {
        val out = mutableListOf<BiTemporalFact>()
        val sql = if (includeSuperseded || asOfMs != null) "SELECT * FROM facts ORDER BY pinned DESC, valid_from_ms DESC"
        else "SELECT * FROM facts WHERE status = 'ACTIVE' ORDER BY pinned DESC, valid_from_ms DESC"
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                val f = BiTemporalFact(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    subjectKey = c.getString(c.getColumnIndexOrThrow("subject_key")),
                    kind = runCatching { MemoryFactKind.valueOf(c.getString(c.getColumnIndexOrThrow("kind"))) }.getOrDefault(MemoryFactKind.FACT),
                    content = c.getString(c.getColumnIndexOrThrow("content")),
                    status = runCatching { MemoryFactStatus.valueOf(c.getString(c.getColumnIndexOrThrow("status"))) }.getOrDefault(MemoryFactStatus.ACTIVE),
                    validFromMs = c.getLong(c.getColumnIndexOrThrow("valid_from_ms")),
                    validToMs = if (c.isNull(c.getColumnIndexOrThrow("valid_to_ms"))) null else c.getLong(c.getColumnIndexOrThrow("valid_to_ms")),
                    supersededById = if (c.isNull(c.getColumnIndexOrThrow("superseded_by_id"))) null else c.getString(c.getColumnIndexOrThrow("superseded_by_id")),
                    sourceSessionId = if (c.isNull(c.getColumnIndexOrThrow("source_session_id"))) null else c.getString(c.getColumnIndexOrThrow("source_session_id")),
                    sourceMessageId = if (c.isNull(c.getColumnIndexOrThrow("source_message_id"))) null else c.getString(c.getColumnIndexOrThrow("source_message_id")),
                    confidence = c.getFloat(c.getColumnIndexOrThrow("confidence")),
                    accessCount = c.getInt(c.getColumnIndexOrThrow("access_count")),
                    pinned = c.getInt(c.getColumnIndexOrThrow("pinned")) == 1,
                )
                if (asOfMs == null || BiTemporalMemoryCore.isValidAt(f, asOfMs)) out.add(f)
            }
        }
        return out
    }

    fun listEntities(): List<MemoryEntityNode> {
        val out = mutableListOf<MemoryEntityNode>()
        readableDatabase.rawQuery("SELECT * FROM entities ORDER BY name ASC", null).use { c ->
            while (c.moveToNext()) {
                out.add(
                    MemoryEntityNode(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        type = c.getString(c.getColumnIndexOrThrow("type")),
                        summary = c.getString(c.getColumnIndexOrThrow("summary")),
                    ),
                )
            }
        }
        return out
    }

    fun listEdges(asOfMs: Long? = null): List<MemoryEdge> {
        val out = mutableListOf<MemoryEdge>()
        readableDatabase.rawQuery("SELECT * FROM edges ORDER BY valid_from_ms DESC", null).use { c ->
            while (c.moveToNext()) {
                val e = MemoryEdge(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    subjectId = c.getString(c.getColumnIndexOrThrow("subject_id")),
                    predicate = c.getString(c.getColumnIndexOrThrow("predicate")),
                    objectId = c.getString(c.getColumnIndexOrThrow("object_id")),
                    validFromMs = c.getLong(c.getColumnIndexOrThrow("valid_from_ms")),
                    validToMs = if (c.isNull(c.getColumnIndexOrThrow("valid_to_ms"))) null else c.getLong(c.getColumnIndexOrThrow("valid_to_ms")),
                    evidenceFactId = if (c.isNull(c.getColumnIndexOrThrow("evidence_fact_id"))) null else c.getString(c.getColumnIndexOrThrow("evidence_fact_id")),
                    weight = c.getFloat(c.getColumnIndexOrThrow("weight")),
                )
                if (asOfMs == null || BiTemporalMemoryCore.isEdgeValidAt(e, asOfMs)) out.add(e)
            }
        }
        return out
    }

    fun listVisualItems(appFilter: String? = null, limit: Int = 100): List<VisualMemoryItem> {
        val out = mutableListOf<VisualMemoryItem>()
        val sql = if (appFilter.isNullOrBlank()) "SELECT * FROM visual_items ORDER BY captured_at_ms DESC LIMIT $limit"
        else "SELECT * FROM visual_items WHERE app_package = ? ORDER BY captured_at_ms DESC LIMIT $limit"
        val args = if (appFilter.isNullOrBlank()) null else arrayOf(appFilter)
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out.add(
                    VisualMemoryItem(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        filePath = c.getString(c.getColumnIndexOrThrow("file_path")),
                        pHash = c.getLong(c.getColumnIndexOrThrow("phash")),
                        appPackage = if (c.isNull(c.getColumnIndexOrThrow("app_package"))) null else c.getString(c.getColumnIndexOrThrow("app_package")),
                        caption = c.getString(c.getColumnIndexOrThrow("caption")),
                        ocrText = c.getString(c.getColumnIndexOrThrow("ocr_text")),
                        linkedEntityId = if (c.isNull(c.getColumnIndexOrThrow("linked_entity_id"))) null else c.getString(c.getColumnIndexOrThrow("linked_entity_id")),
                        capturedAtMs = c.getLong(c.getColumnIndexOrThrow("captured_at_ms")),
                    ),
                )
            }
        }
        return out
    }

    fun deleteFact(factId: String) {
        val db = writableDatabase
        db.delete("facts", "id = ?", arrayOf(factId))
        if (currentFtsMode(db) != FTS_NONE) {
            runCatching { db.delete("facts_fts", "id = ?", arrayOf(factId)) }
        }
    }

    fun togglePinFact(factId: String, pinned: Boolean) {
        val cv = ContentValues().apply { put("pinned", if (pinned) 1 else 0) }
        writableDatabase.update("facts", cv, "id = ?", arrayOf(factId))
    }

    /** Multi-signal hybrid recall (Chinese FTS5 + Graph expansion + Visual) with human explanation. */
    fun hybridRecall(query: String, asOfMs: Long? = null, limit: Int = 12): List<HybridRecallResult> {
        val qTokens = tokenizeZh(query).split(" ").filter { it.length >= 2 || it.any { ch -> ch.code >= 0x4E00 } }
        val ftsIds = mutableListOf<String>()
        val factById = listFacts(includeSuperseded = asOfMs != null, asOfMs = asOfMs).associateBy { it.id }

        if (qTokens.isNotEmpty()) {
            val db = readableDatabase
            val ftsMode = currentFtsMode(db)
            val matchQuery = qTokens.joinToString(" OR ") { "\"${it.replace("\"", "")}\"" }
            if (ftsMode == FTS_5 || ftsMode == FTS_4) {
                val sql = if (ftsMode == FTS_5) {
                    "SELECT id FROM facts_fts WHERE facts_fts MATCH ? ORDER BY bm25(facts_fts) LIMIT 30"
                } else {
                    "SELECT id FROM facts_fts WHERE facts_fts MATCH ? LIMIT 30"
                }
                runCatching {
                    db.rawQuery(sql, arrayOf(matchQuery)).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0)
                            if (id in factById) ftsIds.add(id)
                        }
                    }
                }
            }
            if (ftsIds.isEmpty()) {
                // Fallback substring/token overlap match for short queries or ROMs without FTS
                factById.values
                    .map { f -> f to qTokens.count { f.content.contains(it, ignoreCase = true) } }
                    .filter { it.second > 0 }
                    .sortedByDescending { it.second }
                    .forEach { ftsIds.add(it.first.id) }
            }
        }

        val entities = listEntities()
        val edges = listEdges(asOfMs = asOfMs)
        val seedEntityIds = entities.filter { e ->
            query.contains(e.name, ignoreCase = true) || qTokens.any { e.name.contains(it, ignoreCase = true) }
        }.map { it.id }.toSet()
        val graphReached = if (seedEntityIds.isNotEmpty()) {
            BiTemporalMemoryCore.expandGraph(seedEntityIds, edges, asOfMs = asOfMs, maxHops = 2)
        } else {
            emptyMap()
        }
        val graphFactIds = if (graphReached.isNotEmpty()) {
            edges.filter { it.subjectId in graphReached || it.objectId in graphReached }
                .mapNotNull { it.evidenceFactId }
                .filter { it in factById }
                .distinct()
        } else {
            emptyList()
        }

        val visuals = listVisualItems(limit = 80)
        val visualHits = visuals.filter { v ->
            qTokens.any { v.caption.contains(it, true) || v.ocrText.contains(it, true) || v.appPackage.orEmpty().contains(it, true) }
        }
        val visualById = visualHits.associateBy { it.id }

        val fused = BiTemporalMemoryCore.rrfFuse(
            mapOf(
                "fts5" to ftsIds,
                "graph" to graphFactIds,
                "visual" to visualHits.map { it.id },
            ),
            weights = mapOf("fts5" to 1.2, "graph" to 0.9, "visual" to 0.8),
        ).take(limit)

        return fused.map { hit ->
            val f = factById[hit.id]
            val v = visualById[hit.id]
            HybridRecallResult(
                hit = hit,
                fact = f,
                visual = v,
                snippet = f?.content ?: v?.caption ?: "",
            )
        }
    }

    /**
     * Local zero-LLM-cost Sleep-Time Consolidation:
     * Scans recent real messages in `transcript_index`, extracts recurring apps/projects/tools
     * and preference statements, and populates bi-temporal facts + Star Graph entities/edges.
     */
    fun consolidateFromTranscripts(maxRows: Int = 150): Int {
        val rows = mutableListOf<Triple<String, String, String>>() // sessionId, msgId, content
        runCatching {
            readableDatabase.rawQuery(
                "SELECT session_id, message_id, content FROM transcript_index WHERE role = 'user' ORDER BY created_at_ms DESC LIMIT $maxRows",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    rows.add(Triple(c.getString(0), c.getString(1), c.getString(2)))
                }
            }
        }
        if (rows.isEmpty()) return 0

        val knownEntities = listOf(
            Triple("DeepSeek", "tool", "模型"),
            Triple("MinisPro", "project", "项目"),
            Triple("OpenMinis", "project", "项目"),
            Triple("Minis", "project", "项目"),
            Triple("KernelSU", "tool", "Root工具"),
            Triple("SukiSU", "tool", "Root工具"),
            Triple("Magisk", "tool", "Root工具"),
            Triple("APatch", "tool", "Root工具"),
            Triple("Shizuku", "tool", "权限工具"),
            Triple("无障碍", "tool", "系统权限"),
            Triple("Skydive", "project", "实时操控"),
            Triple("Android", "tool", "系统"),
            Triple("Compose", "tool", "UI框架"),
            Triple("Alpine", "tool", "沙盒系统"),
            Triple("GitHub", "app", "平台"),
            Triple("Google Drive", "app", "网盘"),
            Triple("微信", "app", "应用"),
            Triple("抖音", "app", "应用"),
            Triple("B站", "app", "应用"),
            Triple("淘宝", "app", "应用"),
            Triple("小红书", "app", "应用"),
            Triple("记忆图谱", "project", "功能"),
            Triple("记忆星图", "project", "功能"),
            Triple("思考透视", "project", "功能"),
        )
        val userNode = MemoryEntityNode(id = "e_user", name = "我", type = "person", summary = "手机主人")
        upsertEntity(userNode)

        val prefRegex = Regex("(我(?:平时|一般|比较|更)?(?:喜欢|常用|想用|改用|使用|需要)[^。！？\\n]{2,40})")
        val taskRegex = Regex("(?:尝试|帮我|请)([^。！？\\n]{3,36})")
        var created = 0
        val seenFacts = mutableSetOf<String>()
        rows.forEach { (sid, mid, text) ->
            // Extract preference statements as bi-temporal facts
            prefRegex.findAll(text).forEach { m ->
                val sentence = m.value.trim()
                if (sentence.length >= 6 && seenFacts.add(sentence)) {
                    val subjectKey = "pref_${sentence.take(10)}"
                    val fact = upsertFactSuperseding(
                        subjectKey = subjectKey,
                        kind = MemoryFactKind.PREFERENCE,
                        content = sentence,
                        sourceSessionId = sid,
                        sourceMessageId = mid,
                    )
                    created++
                    knownEntities.forEach { (name, type, label) ->
                        if (sentence.contains(name, ignoreCase = true)) {
                            val eid = "e_${name.lowercase().replace(" ", "_")}"
                            upsertEntity(MemoryEntityNode(eid, name, type, "对话中提及的$label"))
                            upsertEdge(
                                MemoryEdge(
                                    id = "edge_user_$eid",
                                    subjectId = userNode.id,
                                    predicate = "关注/使用",
                                    objectId = eid,
                                    validFromMs = fact.validFromMs,
                                    evidenceFactId = fact.id,
                                ),
                            )
                        }
                    }
                }
            }
            // Extract task/request episodes as factual timeline items
            taskRegex.findAll(text).forEach { m ->
                val sentence = m.value.trim()
                if (sentence.length >= 6 && seenFacts.add(sentence)) {
                    val fact = upsertFactSuperseding(
                        subjectKey = "task_${sentence.take(12)}",
                        kind = MemoryFactKind.FACT,
                        content = sentence,
                        sourceSessionId = sid,
                        sourceMessageId = mid,
                        confidence = 0.72f,
                    )
                    created++
                    knownEntities.forEach { (name, type, label) ->
                        if (sentence.contains(name, ignoreCase = true)) {
                            val eid = "e_${name.lowercase().replace(" ", "_")}"
                            upsertEntity(MemoryEntityNode(eid, name, type, "对话中提及的$label"))
                            upsertEdge(
                                MemoryEdge(
                                    id = "edge_user_$eid",
                                    subjectId = userNode.id,
                                    predicate = "让我处理",
                                    objectId = eid,
                                    validFromMs = fact.validFromMs,
                                    evidenceFactId = fact.id,
                                ),
                            )
                        }
                    }
                }
            }
            // Extract co-occurring entities directly from real messages
            val hits = knownEntities.filter { (name, _, _) -> text.contains(name, ignoreCase = true) }
            hits.forEach { (name, type, label) ->
                val eid = "e_${name.lowercase().replace(" ", "_")}"
                upsertEntity(MemoryEntityNode(eid, name, type, "对话中提及的$label"))
                upsertEdge(
                    MemoryEdge(
                        id = "edge_user_$eid",
                        subjectId = userNode.id,
                        predicate = "提及",
                        objectId = eid,
                        validFromMs = System.currentTimeMillis(),
                    ),
                )
            }
            if (hits.size >= 2) {
                for (i in 0 until hits.lastIndex) {
                    val a = "e_${hits[i].first.lowercase().replace(" ", "_")}"
                    val b = "e_${hits[i + 1].first.lowercase().replace(" ", "_")}"
                    upsertEdge(
                        MemoryEdge(
                            id = "edge_${a}_$b",
                            subjectId = a,
                            predicate = "关联",
                            objectId = b,
                            validFromMs = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }
        return created
    }

    /** Returns count summary for the Memory Health dashboard. */
    fun stats(): Map<String, Int> {
        fun count(table: String): Int =
            readableDatabase.rawQuery("SELECT COUNT(*) FROM $table", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val contested = readableDatabase.rawQuery("SELECT COUNT(*) FROM facts WHERE status='CONTESTED'", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        return mapOf(
            "facts" to count("facts"),
            "entities" to count("entities"),
            "edges" to count("edges"),
            "visuals" to count("visual_items"),
            "transcripts" to count("transcript_index"),
            "contested" to contested,
        )
    }

    private fun tokenizeZh(text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return ""
        val jiebaTokens = runCatching {
            if (jieba.ensureInitialized()) jieba.segment(clean) else emptyList()
        }.getOrDefault(emptyList())
        return if (jiebaTokens.isNotEmpty()) {
            jiebaTokens.filter { it.isNotBlank() }.joinToString(" ")
        } else {
            clean.lowercase().split(Regex("[\\s,.;:!?，。！？；：、（）()\\[\\]{}\"'`]+")).filter { it.isNotBlank() }.joinToString(" ")
        }
    }

    companion object {
        private const val META_FTS_MODE = "fts_mode"
        private const val FTS_5 = "fts5"
        private const val FTS_4 = "fts4"
        private const val FTS_NONE = "none"
    }
}
