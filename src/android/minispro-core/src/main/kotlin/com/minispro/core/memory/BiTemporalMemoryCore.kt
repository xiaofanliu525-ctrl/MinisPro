package com.minispro.core.memory

import kotlinx.serialization.Serializable

@Serializable
enum class MemoryFactStatus { ACTIVE, SUPERSEDED, CONTESTED }

@Serializable
enum class MemoryFactKind { PREFERENCE, FACT, DECISION, PROCEDURE, EPISODE }

@Serializable
data class BiTemporalFact(
    val id: String,
    val subjectKey: String,
    val kind: MemoryFactKind,
    val content: String,
    val status: MemoryFactStatus = MemoryFactStatus.ACTIVE,
    val validFromMs: Long,
    val validToMs: Long? = null,
    val supersededById: String? = null,
    val sourceSessionId: String? = null,
    val sourceMessageId: String? = null,
    val confidence: Float = 0.8f,
    val accessCount: Int = 0,
    val pinned: Boolean = false,
)

@Serializable
data class MemoryEntityNode(
    val id: String,
    val name: String,
    val type: String, // person | project | app | place | concept | tool
    val summary: String = "",
)

@Serializable
data class MemoryEdge(
    val id: String,
    val subjectId: String,
    val predicate: String,
    val objectId: String,
    val validFromMs: Long,
    val validToMs: Long? = null,
    val evidenceFactId: String? = null,
    val weight: Float = 1.0f,
)

@Serializable
data class RankedMemoryHit(
    val id: String,
    val rrfScore: Double,
    val matchedChannels: List<String>,
    val explanationZh: String,
)

/**
 * Pure-JVM core for MinisPro Memory v2:
 * - Bi-temporal superseding (keeps historical truth instead of overwriting)
 * - Time-travel snapshot queries (`asOfMs`)
 * - 1-2 hop weighted graph expansion (HippoRAG-style associative recall)
 * - Multi-signal RRF fusion with human-readable RecallExplanation
 * - 64-bit dHash perceptual fingerprint distance for visual memory dedup
 */
object BiTemporalMemoryCore {

    /**
     * Supersedes [oldFact] with [newFact] at [changeTimeMs], preserving the full
     * evolution chain for the Time-Travel slider.
     */
    fun supersede(
        oldFact: BiTemporalFact,
        newFact: BiTemporalFact,
        changeTimeMs: Long = newFact.validFromMs,
    ): Pair<BiTemporalFact, BiTemporalFact> {
        val retired = oldFact.copy(
            status = MemoryFactStatus.SUPERSEDED,
            validToMs = changeTimeMs,
            supersededById = newFact.id,
        )
        return retired to newFact.copy(status = MemoryFactStatus.ACTIVE, validFromMs = changeTimeMs, validToMs = null)
    }

    /** True iff [fact] was considered valid at [asOfMs]. */
    fun isValidAt(fact: BiTemporalFact, asOfMs: Long): Boolean {
        if (fact.validFromMs > asOfMs) return false
        val end = fact.validToMs
        return end == null || end > asOfMs
    }

    /** True iff [edge] was valid at [asOfMs]. */
    fun isEdgeValidAt(edge: MemoryEdge, asOfMs: Long): Boolean {
        if (edge.validFromMs > asOfMs) return false
        val end = edge.validToMs
        return end == null || end > asOfMs
    }

    /**
     * Expands from [seedEntityIds] across up to [maxHops] valid edges, returning
     * scored reachable entity IDs for multi-hop associative recall.
     */
    fun expandGraph(
        seedEntityIds: Set<String>,
        edges: List<MemoryEdge>,
        asOfMs: Long? = null,
        maxHops: Int = 2,
        damping: Double = 0.65,
    ): Map<String, Double> {
        val activeEdges = if (asOfMs == null) edges else edges.filter { isEdgeValidAt(it, asOfMs) }
        val adjacency = HashMap<String, MutableList<Pair<String, Float>>>()
        for (e in activeEdges) {
            adjacency.getOrPut(e.subjectId) { mutableListOf() }.add(e.objectId to e.weight)
            adjacency.getOrPut(e.objectId) { mutableListOf() }.add(e.subjectId to e.weight)
        }
        val scores = HashMap<String, Double>()
        var frontier = seedEntityIds.associateWith { 1.0 }
        frontier.forEach { (id, s) -> scores[id] = s }

        repeat(maxHops) {
            val next = HashMap<String, Double>()
            for ((node, score) in frontier) {
                val neighbors = adjacency[node].orEmpty()
                if (neighbors.isEmpty()) continue
                val totalW = neighbors.sumOf { it.second.toDouble() }.coerceAtLeast(1e-6)
                for ((nbr, w) in neighbors) {
                    val contrib = score * damping * (w / totalW)
                    next[nbr] = (next[nbr] ?: 0.0) + contrib
                    scores[nbr] = (scores[nbr] ?: 0.0) + contrib
                }
            }
            frontier = next
        }
        return scores
    }

    /**
     * Reciprocal Rank Fusion across heterogeneous retrieval channels
     * (e.g. `fts5`, `graph`, `vector`, `visual`).
     */
    fun rrfFuse(
        channelRankings: Map<String, List<String>>,
        k: Int = 60,
        weights: Map<String, Double> = emptyMap(),
    ): List<RankedMemoryHit> {
        val scoreMap = HashMap<String, Double>()
        val channelMap = HashMap<String, MutableList<Pair<String, Int>>>()
        for ((channel, orderedIds) in channelRankings) {
            val w = weights[channel] ?: 1.0
            orderedIds.forEachIndexed { idx, id ->
                val rank = idx + 1
                scoreMap[id] = (scoreMap[id] ?: 0.0) + w / (k + rank)
                channelMap.getOrPut(id) { mutableListOf() }.add(channel to rank)
            }
        }
        return scoreMap.entries
            .sortedByDescending { it.value }
            .map { (id, score) ->
                val hits = channelMap[id].orEmpty()
                val desc = hits.joinToString("、") { (ch, r) -> "${channelLabelZh(ch)}第${r}名" }
                RankedMemoryHit(
                    id = id,
                    rrfScore = score,
                    matchedChannels = hits.map { it.first },
                    explanationZh = "命中通道：$desc",
                )
            }
    }

    private fun channelLabelZh(ch: String): String = when (ch) {
        "fts5" -> "中文全文"
        "graph" -> "关系网联想"
        "vector" -> "语义向量"
        "visual" -> "视觉截图"
        else -> ch
    }

    /** Hamming distance between two 64-bit perceptual dHashes (0 = identical). */
    fun hammingDistance64(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /** True when two screen/image frames are visually near-identical. */
    fun isSameVisualFrame(hashA: Long, hashB: Long, maxDistance: Int = 4): Boolean =
        hammingDistance64(hashA, hashB) <= maxDistance
}
