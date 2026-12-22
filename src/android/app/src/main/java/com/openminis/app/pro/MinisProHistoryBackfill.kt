package com.openminis.app.pro

import com.minispro.core.thinking.ThinkingTraceNode
import com.minispro.core.thinking.TraceNodeKind
import com.openminis.app.data.repository.ChatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackfillSummary(
    val sessionsScanned: Int,
    val transcriptsIndexed: Int,
    val factsCreated: Int,
    val traceNodesImported: Int,
)

/**
 * One-time / on-demand zero-LLM-cost backfill from OpenMinis Room `minis.db`
 * into MinisPro `MemoryV2Store` (Star Graph + FTS4/5 Chinese index) and
 * `ThinkingTraceStore` (Brain X-Ray heatmap & verbatim DeepSeek thoughts).
 */
object MinisProHistoryBackfill {

    suspend fun run(
        chatRepository: ChatRepository,
        hub: ProHarnessHub,
        forceTraces: Boolean = false,
    ): BackfillSummary = withContext(Dispatchers.IO) {
        val sessions = runCatching { chatRepository.dao.listSessions() }.getOrDefault(emptyList())
        var transcripts = 0
        var importedTraces = 0

        for (s in sessions) {
            val msgs = runCatching { chatRepository.dao.loadMessages(s.id) }.getOrDefault(emptyList())
            val sessionNodes = mutableListOf<ThinkingTraceNode>()
            var turnCounter = 0

            for (m in msgs) {
                val (plainText, toolSummary) = parseParts(m.partsJson)
                if ((m.role == "user" || m.role == "assistant") && plainText.isNotBlank()) {
                    hub.memoryV2.indexTranscript(
                        sessionId = s.id,
                        messageId = m.id,
                        role = m.role,
                        content = plainText,
                        createdAtMs = m.createdAt,
                    )
                    transcripts++
                }
                if (m.role == "assistant") {
                    turnCounter++
                    val rc = m.reasoningContent?.trim().orEmpty()
                    if (rc.isNotBlank()) {
                        sessionNodes.add(
                            ThinkingTraceNode(
                                id = "hist_th_${m.id.take(10)}",
                                kind = TraceNodeKind.THOUGHT,
                                title = "历史推理 #$turnCounter",
                                content = rc,
                                durationMs = (rc.length * 6L).coerceIn(300L, 12000L),
                                tokensUsed = (rc.length / 2).coerceAtLeast(1),
                                success = true,
                                timestampMs = m.createdAt,
                            ),
                        )
                    }
                    if (toolSummary.isNotBlank()) {
                        sessionNodes.add(
                            ThinkingTraceNode(
                                id = "hist_tl_${m.id.take(10)}",
                                kind = TraceNodeKind.TOOL_CALL,
                                title = "工具动作 #$turnCounter",
                                content = toolSummary,
                                durationMs = 450L,
                                success = true,
                                timestampMs = m.createdAt,
                            ),
                        )
                    } else if (plainText.isNotBlank() && rc.isNotBlank()) {
                        sessionNodes.add(
                            ThinkingTraceNode(
                                id = "hist_vf_${m.id.take(10)}",
                                kind = TraceNodeKind.VERIFY,
                                title = "回复摘要 #$turnCounter",
                                content = plainText.take(600),
                                durationMs = 300L,
                                success = true,
                                timestampMs = m.createdAt,
                            ),
                        )
                    }
                }
            }

            if (sessionNodes.isNotEmpty()) {
                importedTraces += hub.traceStore.importNodesIfEmpty(s.id, sessionNodes, replace = forceTraces)
            }
        }

        val facts = runCatching { hub.memoryV2.consolidateFromTranscripts(maxRows = 250) }.getOrDefault(0)
        // Make sure active Brain X-Ray immediately shows the richest session if current draft is blank.
        if (hub.traceStore.liveNodes.value.isEmpty()) {
            hub.traceStore.listSessionsWithTraces().firstOrNull()?.let { (sid, _) ->
                hub.traceStore.bindSession(sid)
            }
        }
        BackfillSummary(
            sessionsScanned = sessions.size,
            transcriptsIndexed = transcripts,
            factsCreated = facts,
            traceNodesImported = importedTraces,
        )
    }

    private fun parseParts(partsJson: String): Pair<String, String> {
        val textBuf = StringBuilder()
        val toolBuf = StringBuilder()
        runCatching {
            val arr = JSONArray(partsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                when (obj.optString("type")) {
                    "text" -> {
                        val v = obj.optString("value").trim()
                        if (v.isNotEmpty()) {
                            if (textBuf.isNotEmpty()) textBuf.append("\n")
                            textBuf.append(v)
                        }
                    }
                    "toolUse" -> {
                        val v = obj.optJSONObject("value") ?: JSONObject()
                        val name = v.optString("name", "tool")
                        val rawInput = v.optString("input", "")
                        val title = runCatching { JSONObject(rawInput).optString("tool_title") }.getOrDefault("")
                        if (toolBuf.isNotEmpty()) toolBuf.append("\n")
                        toolBuf.append("• ").append(if (title.isNotBlank()) "$title ($name)" else name)
                    }
                }
            }
        }
        return textBuf.toString() to toolBuf.toString()
    }
}
