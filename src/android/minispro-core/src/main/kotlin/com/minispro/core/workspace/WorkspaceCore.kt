package com.minispro.core.workspace

import com.minispro.core.plugin.HarnessPlugin
import com.minispro.core.plugin.RequestContext
import com.minispro.core.plugin.ToolCallContext
import com.minispro.core.plugin.ToolGateDecision
import com.minispro.core.runtime.ExecutionMode
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
enum class StepStatus { PENDING, IN_PROGRESS, DONE, SKIPPED, FAILED }

@Serializable
data class TaskStep(val title: String, val status: StepStatus)

@Serializable
data class ChecklistState(
    val focus: String = "",
    val steps: List<TaskStep> = emptyList(),
) {
    val completedCount: Int get() = steps.count { it.status == StepStatus.DONE || it.status == StepStatus.SKIPPED }
    val totalCount: Int get() = steps.size
    val progressFraction: Float get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount
}

@Serializable
enum class ArtifactKind(val id: String, val labelZh: String) {
    IMPLEMENTATION_PLAN("implementation_plan", "执行方案"),
    WALKTHROUGH("walkthrough", "完成总结"),
    DIFF_REPORT("diff_report", "改动对比"),
    EXPERIENCE_DRAFT("experience_draft", "经验草稿"),
}

@Serializable
data class ArtifactRecord(
    val id: String,
    val sessionId: String,
    val kind: ArtifactKind,
    val title: String,
    val markdownContent: String,
    val version: Int = 1,
    val approved: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Discovers and merges hierarchical rule files (`AGENTS.md`, `CLAUDE.md`, `MINISPRO.md`)
 * from global root -> project root (`.git`) -> current working directory, capped at 32 KiB.
 */
object AgentsRuleLoader {
    private val CANDIDATE_NAMES = listOf("MINISPRO.md", "AGENTS.md", "CLAUDE.md")
    const val MAX_TOTAL_BYTES = 32 * 1024

    fun loadMerged(cwd: File, globalRuleFile: File? = null): String {
        val sources = mutableListOf<Pair<String, String>>()
        if (globalRuleFile != null && globalRuleFile.isFile) {
            sources.add(globalRuleFile.absolutePath to globalRuleFile.readText(Charsets.UTF_8))
        }

        val chain = mutableListOf<File>()
        var cur: File? = cwd.canonicalFile
        while (cur != null) {
            chain.add(cur)
            if (File(cur, ".git").exists()) break
            cur = cur.parentFile
        }
        for (dir in chain.asReversed()) {
            for (name in CANDIDATE_NAMES) {
                val f = File(dir, name)
                if (f.isFile) {
                    sources.add(f.absolutePath to f.readText(Charsets.UTF_8))
                }
            }
        }

        if (sources.isEmpty()) return ""
        val out = StringBuilder()
        var bytes = 0
        for ((path, body) in sources) {
            val section = "<!-- rules: $path -->\n${body.trim()}\n\n"
            val sBytes = section.toByteArray(Charsets.UTF_8).size
            if (bytes + sBytes > MAX_TOTAL_BYTES) break
            out.append(section)
            bytes += sBytes
        }
        return out.toString().trim()
    }
}

/**
 * Enforces read-only planning in PLAN mode (removes write/exec tools from both
 * the schema and dispatch gate until the user explicitly approves the plan).
 */
class PlanModePlugin : HarnessPlugin {
    override val id: String = "minispro.plan_mode"
    override val priority: Int = 20

    private val blockedInPlanMode = setOf(
        "file_write",
        "file_edit",
        "apply_patch",
        "shell_execute",
        "pty_write",
        "root_tool",
        "skydive_control",
    )

    override suspend fun onRequest(ctx: RequestContext): RequestContext {
        if (ctx.mode != ExecutionMode.PLAN) return ctx
        val readOnlyTools = ctx.enabledTools.filterNot { it in blockedInPlanMode }
        return ctx.copy(
            enabledTools = readOnlyTools,
            extraContextBlocks = ctx.extraContextBlocks +
                "[当前为规划模式] 你只能读取、排查并输出清晰方案（等待用户点击「批准执行」后再切换为执行模式）。",
        )
    }

    override suspend fun onBeforeTool(ctx: ToolCallContext): ToolGateDecision {
        if (ctx.mode == ExecutionMode.PLAN && ctx.toolName in blockedInPlanMode) {
            return ToolGateDecision.Deny("当前处于「规划模式（只读）」，请先输出执行方案等用户批准后再切到执行模式。")
        }
        return ToolGateDecision.Proceed(ctx)
    }
}
