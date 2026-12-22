package com.minispro.core.thinking

import com.minispro.core.runtime.EffortLevel
import kotlinx.serialization.Serializable

@Serializable
enum class TraceNodeKind(val labelZh: String) {
    OBSERVE("输入与观察"),
    THOUGHT("真实思考"),
    DECISION("决策选择"),
    TOOL_CALL("调用工具"),
    RECOVERY("报错改道"),
    VERIFY("复核自检"),
}

@Serializable
data class ThinkingTraceNode(
    val id: String,
    val parentId: String? = null,
    val branchId: String = "main",
    val kind: TraceNodeKind,
    val title: String,
    val content: String,
    val effort: EffortLevel = EffortLevel.OFF,
    val durationMs: Long = 0L,
    val tokensUsed: Int = 0,
    val success: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Serializable
data class TraceHotspot(
    val slowestNode: ThinkingTraceNode?,
    val costliestNode: ThinkingTraceNode?,
    val totalDurationMs: Long,
    val totalTokens: Int,
    val recoveryCount: Int,
)

@Serializable
data class BranchComparison(
    val branchA: String,
    val branchB: String,
    val nodesOnlyInA: List<ThinkingTraceNode>,
    val nodesOnlyInB: List<ThinkingTraceNode>,
    val durationDeltaMs: Long,
    val tokenDelta: Int,
)

/**
 * Structured reasoning trace backing the inline Thought Flow Card and the
 * full-screen Brain X-Ray visualizer ("what was going on inside its head").
 */
class ThinkingTraceGraph(private val nodes: List<ThinkingTraceNode>) {

    fun allNodes(): List<ThinkingTraceNode> = nodes

    fun forBranch(branchId: String = "main"): List<ThinkingTraceNode> =
        nodes.filter { it.branchId == branchId }.sortedBy { it.timestampMs }

    fun hotspots(branchId: String = "main"): TraceHotspot {
        val list = forBranch(branchId)
        return TraceHotspot(
            slowestNode = list.maxByOrNull { it.durationMs },
            costliestNode = list.maxByOrNull { it.tokensUsed },
            totalDurationMs = list.sumOf { it.durationMs },
            totalTokens = list.sumOf { it.tokensUsed },
            recoveryCount = list.count { it.kind == TraceNodeKind.RECOVERY },
        )
    }

    fun compactSummaryZh(branchId: String = "main"): String {
        val list = forBranch(branchId)
        if (list.isEmpty()) return "暂无思考轨迹"
        val steps = list.groupingBy { it.kind }.eachCount()
        val parts = mutableListOf<String>()
        steps[TraceNodeKind.THOUGHT]?.let { parts.add("思考 ${it}次") }
        steps[TraceNodeKind.TOOL_CALL]?.let { parts.add("工具 ${it}次") }
        steps[TraceNodeKind.RECOVERY]?.let { parts.add("改道 ${it}次") }
        steps[TraceNodeKind.VERIFY]?.let { parts.add("复核 ${it}次") }
        return parts.joinToString(" · ")
    }

    fun compareBranches(branchA: String, branchB: String): BranchComparison {
        val a = forBranch(branchA)
        val b = forBranch(branchB)
        val sigA = a.map { "${it.kind}:${it.title}" }.toSet()
        val sigB = b.map { "${it.kind}:${it.title}" }.toSet()
        return BranchComparison(
            branchA = branchA,
            branchB = branchB,
            nodesOnlyInA = a.filter { "${it.kind}:${it.title}" !in sigB },
            nodesOnlyInB = b.filter { "${it.kind}:${it.title}" !in sigA },
            durationDeltaMs = b.sumOf { it.durationMs } - a.sumOf { it.durationMs },
            tokenDelta = b.sumOf { it.tokensUsed } - a.sumOf { it.tokensUsed },
        )
    }
}
