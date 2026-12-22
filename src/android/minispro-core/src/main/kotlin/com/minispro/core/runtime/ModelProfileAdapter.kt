package com.minispro.core.runtime

import kotlinx.serialization.Serializable

/**
 * MinisPro execution mode controlling tool availability, planning discipline,
 * and autonomy posture.
 */
@Serializable
enum class ExecutionMode(val id: String, val labelZh: String, val descriptionZh: String) {
    CHAT("chat", "对话", "轻快聊天，不强行挂任务清单或复杂流程"),
    PLAN("plan", "规划", "只读排查与方案撰写，确认前禁止改动文件或执行写入"),
    BUILD("build", "执行", "完整工程工具、进度清单与自动快照回退"),
    AUTONOMOUS("autonomous", "自治", "长程多步自动推进，结束前自动复核验证");

    val isReadOnlyPlan: Boolean get() = this == PLAN
    val enablesChecklist: Boolean get() = this == BUILD || this == AUTONOMOUS
    val enablesAutoVerify: Boolean get() = this == AUTONOMOUS

    companion object {
        fun fromId(id: String?): ExecutionMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CHAT
    }
}

@Serializable
enum class EffortLevel(val id: String, val labelZh: String) {
    OFF("off", "关闭"),
    LOW("low", "低"),
    MEDIUM("medium", "中"),
    HIGH("high", "高"),
    MAX("max", "满血");

    companion object {
        fun fromId(id: String?): EffortLevel =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MEDIUM
    }
}

@Serializable
enum class TaskKind {
    CHAT,
    UI_ACTION,
    UI_RECOVERY,
    FILE_EDIT,
    PLANNING,
    DEBUGGING,
    VERIFICATION,
    CONSOLIDATION,
}

@Serializable
data class ModelCapabilities(
    val family: String,
    val supportsNativeVision: Boolean,
    val supportsNativeVideo: Boolean,
    val supportsReasoningField: Boolean,
    val requiresReasoningReplayWithTools: Boolean,
    val supportsParallelToolCalls: Boolean,
    val usesDsmlTokens: Boolean,
    val contextWindow: Int,
)

/**
 * Model-agnostic capability detector and dual-brain effort router.
 *
 * Includes first-class late-2026 DeepSeek V4 / V4.1-Flash traits:
 * - Native multimodal understanding
 * - Parallel tool calling
 * - Mandatory verbatim `reasoning_content` replay during tool loops
 * - DSML token leak hygiene
 * - Fast/slow effort switching so UI taps stay snappy while debugging gets deep thought
 */
object ModelProfileAdapter {

    private val DSML_BLOCK_REGEX = Regex("""<\｜DSML｜[^>]*>[\s\S]*?</\｜DSML｜[^>]*>""")
    private val DSML_TAG_REGEX = Regex("""</?\｜DSML｜[^>]*>""")

    fun detect(modelId: String): ModelCapabilities {
        val m = modelId.lowercase()
        return when {
            m.contains("deepseek-v4") || m.contains("deepseek-flash") || m.contains("deepseek_v4") -> ModelCapabilities(
                family = "deepseek-v4",
                supportsNativeVision = true,
                supportsNativeVideo = m.contains("flash") || m.contains("v4.1"),
                supportsReasoningField = true,
                requiresReasoningReplayWithTools = true,
                supportsParallelToolCalls = true,
                usesDsmlTokens = true,
                contextWindow = 1_000_000,
            )
            m.contains("deepseek-r1") || m.contains("deepseek-reasoner") -> ModelCapabilities(
                family = "deepseek-reasoner",
                supportsNativeVision = false,
                supportsNativeVideo = false,
                supportsReasoningField = true,
                requiresReasoningReplayWithTools = true,
                supportsParallelToolCalls = true,
                usesDsmlTokens = true,
                contextWindow = 128_000,
            )
            m.contains("deepseek") -> ModelCapabilities(
                family = "deepseek-legacy",
                supportsNativeVision = false,
                supportsNativeVideo = false,
                supportsReasoningField = m.contains("v3.2") || m.contains("thinking"),
                requiresReasoningReplayWithTools = m.contains("v3.2") || m.contains("thinking"),
                supportsParallelToolCalls = true,
                usesDsmlTokens = true,
                contextWindow = 128_000,
            )
            m.contains("claude") -> ModelCapabilities(
                family = "anthropic-claude",
                supportsNativeVision = true,
                supportsNativeVideo = false,
                supportsReasoningField = true,
                requiresReasoningReplayWithTools = true,
                supportsParallelToolCalls = true,
                usesDsmlTokens = false,
                contextWindow = 200_000,
            )
            m.contains("gemini") -> ModelCapabilities(
                family = "google-gemini",
                supportsNativeVision = true,
                supportsNativeVideo = true,
                supportsReasoningField = true,
                requiresReasoningReplayWithTools = false,
                supportsParallelToolCalls = true,
                usesDsmlTokens = false,
                contextWindow = 1_000_000,
            )
            m.contains("gpt") || m.startsWith("o3") || m.startsWith("o4") || m.contains("codex") -> ModelCapabilities(
                family = "openai",
                supportsNativeVision = true,
                supportsNativeVideo = m.contains("realtime") || m.contains("gpt-6"),
                supportsReasoningField = true,
                requiresReasoningReplayWithTools = false,
                supportsParallelToolCalls = true,
                usesDsmlTokens = false,
                contextWindow = 256_000,
            )
            else -> ModelCapabilities(
                family = "generic",
                supportsNativeVision = m.contains("vl") || m.contains("vision") || m.contains("gui-owl") || m.contains("autoglm"),
                supportsNativeVideo = false,
                supportsReasoningField = m.contains("think") || m.contains("r1") || m.contains("reason"),
                requiresReasoningReplayWithTools = m.contains("think") || m.contains("deepseek"),
                supportsParallelToolCalls = true,
                usesDsmlTokens = false,
                contextWindow = 128_000,
            )
        }
    }

    /**
     * Recommends thinking effort by task kind. Manual user lock always wins.
     */
    fun recommendEffort(
        capabilities: ModelCapabilities,
        taskKind: TaskKind,
        manualLock: EffortLevel? = null,
    ): EffortLevel {
        if (manualLock != null) return manualLock
        if (!capabilities.supportsReasoningField) return EffortLevel.OFF
        return when (taskKind) {
            TaskKind.UI_ACTION -> EffortLevel.OFF
            TaskKind.CHAT -> EffortLevel.LOW
            TaskKind.FILE_EDIT -> EffortLevel.MEDIUM
            TaskKind.VERIFICATION -> EffortLevel.MEDIUM
            TaskKind.CONSOLIDATION -> EffortLevel.LOW
            TaskKind.UI_RECOVERY -> EffortLevel.HIGH
            TaskKind.PLANNING -> EffortLevel.HIGH
            TaskKind.DEBUGGING -> EffortLevel.MAX
        }
    }

    /**
     * Strips accidental leaked DSML control markup from user-visible text
     * while preserving genuine content.
     */
    fun scrubVisibleDsmlLeak(text: String, capabilities: ModelCapabilities): String {
        if (!capabilities.usesDsmlTokens || !text.contains("DSML")) return text
        return DSML_TAG_REGEX.replace(DSML_BLOCK_REGEX.replace(text, ""), "").trim()
    }

    /**
     * Validates that active-turn assistant tool messages keep verbatim reasoning
     * content when the provider requires it (e.g. DeepSeek thinking + tools).
     */
    fun requiresPreservingReasoning(
        capabilities: ModelCapabilities,
        activeTurnHasToolCalls: Boolean,
        reasoningEnabled: Boolean,
    ): Boolean = capabilities.requiresReasoningReplayWithTools && activeTurnHasToolCalls && reasoningEnabled

    /**
     * Enables extra structured guardrails (Hashline hints, tighter loop caps)
     * automatically for smaller / weaker / local models while keeping frontier
     * models unencumbered.
     */
    fun prefersGuidedMode(modelId: String): Boolean {
        val m = modelId.lowercase()
        val isFrontier = m.contains("claude") || m.contains("gpt-5") || m.contains("gpt-6") ||
            m.contains("gemini-2.5") || m.contains("gemini-3") || m.contains("gemini-4") ||
            m.contains("deepseek-v4") || m.contains("deepseek-r1") || m.contains("codex")
        if (isFrontier) return false
        return m.contains("1b") || m.contains("2b") || m.contains("3b") || m.contains("4b") ||
            m.contains("7b") || m.contains("8b") || m.contains("9b") || m.contains("mini") ||
            m.contains("nano") || m.contains("local") || m.contains("qwen2")
    }
}
