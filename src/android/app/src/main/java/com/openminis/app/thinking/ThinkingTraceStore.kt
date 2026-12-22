package com.openminis.app.thinking

import android.content.Context
import com.minispro.core.runtime.EffortLevel
import com.minispro.core.thinking.ThinkingTraceGraph
import com.minispro.core.thinking.ThinkingTraceNode
import com.minispro.core.thinking.TraceNodeKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Persists structured reasoning traces (including verbatim DeepSeek
 * `reasoning_content` nodes, tool choices, error recoveries, and verifications)
 * and publishes a live StateFlow for the Inline Thought Card and Brain X-Ray UI.
 */
class ThinkingTraceStore(context: Context) {

    private val dir = File(context.filesDir, "minispro/thinking_traces").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    private val _liveNodes = MutableStateFlow<List<ThinkingTraceNode>>(emptyList())
    val liveNodes: StateFlow<List<ThinkingTraceNode>> = _liveNodes.asStateFlow()

    @Volatile private var activeSessionId: String? = null

    fun bindSession(sessionId: String) {
        activeSessionId = sessionId
        _liveNodes.value = load(sessionId)
    }

    fun record(
        sessionId: String,
        kind: TraceNodeKind,
        title: String,
        content: String,
        effort: EffortLevel = EffortLevel.OFF,
        durationMs: Long = 0L,
        tokensUsed: Int = 0,
        success: Boolean = true,
        parentId: String? = null,
        branchId: String = "main",
    ): ThinkingTraceNode = synchronized(lock) {
        val node = ThinkingTraceNode(
            id = "tn_${UUID.randomUUID().toString().take(8)}",
            parentId = parentId,
            branchId = branchId,
            kind = kind,
            title = title,
            content = content,
            effort = effort,
            durationMs = durationMs,
            tokensUsed = tokensUsed,
            success = success,
        )
        fileFor(sessionId).appendText(json.encodeToString(node) + "\n", Charsets.UTF_8)
        if (sessionId == activeSessionId) {
            _liveNodes.value = _liveNodes.value + node
        }
        node
    }

    fun load(sessionId: String): List<ThinkingTraceNode> = synchronized(lock) {
        val f = fileFor(sessionId)
        if (!f.isFile) return emptyList()
        f.readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() }
            .mapNotNull { runCatching { json.decodeFromString<ThinkingTraceNode>(it) }.getOrNull() }
    }

    fun listSessionsWithTraces(): List<Pair<String, Int>> = synchronized(lock) {
        dir.listFiles { f -> f.isFile && f.extension == "jsonl" }
            ?.map { f ->
                val count = runCatching { f.readLines(Charsets.UTF_8).count { it.isNotBlank() } }.getOrDefault(0)
                f.nameWithoutExtension to count
            }
            ?.filter { it.second > 0 }
            ?.sortedByDescending { it.second }
            ?: emptyList()
    }

    fun hasSessionTraces(sessionId: String): Boolean = synchronized(lock) {
        val f = fileFor(sessionId)
        f.isFile && f.length() > 0L
    }

    fun hasAnyTraces(): Boolean = listSessionsWithTraces().isNotEmpty()

    fun importNodesIfEmpty(
        sessionId: String,
        nodes: List<ThinkingTraceNode>,
        replace: Boolean = false,
    ): Int = synchronized(lock) {
        if (nodes.isEmpty()) return 0
        val f = fileFor(sessionId)
        val existing = if (!replace && f.isFile) {
            f.readLines(Charsets.UTF_8)
                .filter { it.isNotBlank() }
                .mapNotNull { runCatching { json.decodeFromString<ThinkingTraceNode>(it) }.getOrNull() }
        } else {
            emptyList()
        }
        val existingIds = existing.map { it.id }.toSet()
        val added = nodes.filter { it.id !in existingIds }
        if (added.isEmpty() && !replace) return 0
        val merged = (existing + added).sortedBy { it.timestampMs }
        val payload = merged.joinToString("\n") { json.encodeToString(it) } + "\n"
        f.writeText(payload, Charsets.UTF_8)
        if (sessionId == activeSessionId) {
            _liveNodes.value = merged
        }
        added.size
    }

    fun graph(sessionId: String): ThinkingTraceGraph = ThinkingTraceGraph(load(sessionId))

    private fun fileFor(sessionId: String): File {
        val safe = sessionId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, "$safe.jsonl")
    }
}
