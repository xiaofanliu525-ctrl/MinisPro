package com.minispro.core.plugin

import com.minispro.core.runtime.EffortLevel
import com.minispro.core.runtime.ExecutionMode
import com.minispro.core.runtime.HarnessEventBus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PluginContext(
    val eventBus: HarnessEventBus,
)

data class StepContext(
    val sessionId: String,
    val turnId: String,
    val mode: ExecutionMode,
    val userText: String,
    val metadata: Map<String, String> = emptyMap(),
)

sealed interface StepDecision {
    data class Continue(val context: StepContext) : StepDecision
    data class Reject(val reason: String) : StepDecision
}

data class RequestContext(
    val sessionId: String,
    val turnId: String,
    val mode: ExecutionMode,
    val modelId: String,
    val effort: EffortLevel,
    val systemPrompt: String,
    val enabledTools: List<String>,
    val extraContextBlocks: List<String> = emptyList(),
    val metadata: Map<String, String> = emptyMap(),
)

data class RequestErrorContext(
    val sessionId: String,
    val turnId: String,
    val modelId: String,
    val errorMessage: String,
    val attempt: Int,
)

sealed interface ErrorAction {
    data object PassThrough : ErrorAction
    data class Retry(val reason: String, val downgradeEffort: EffortLevel? = null, val compactFirst: Boolean = false) : ErrorAction
    data class Abort(val userMessage: String) : ErrorAction
}

data class ToolCallContext(
    val sessionId: String,
    val turnId: String,
    val callId: String,
    val toolName: String,
    val argsJson: String,
    val mode: ExecutionMode,
    val targetPath: String? = null,
    val command: String? = null,
    val domain: String? = null,
    val justification: String? = null,
)

sealed interface ToolGateDecision {
    data class Proceed(val context: ToolCallContext) : ToolGateDecision
    data class NeedsApproval(val reason: String, val riskLevel: String) : ToolGateDecision
    data class Deny(val message: String) : ToolGateDecision
}

data class ToolResultContext(
    val sessionId: String,
    val turnId: String,
    val callId: String,
    val toolName: String,
    val argsJson: String,
    val output: String,
    val success: Boolean,
    val durationMs: Long,
    val stderr: String? = null,
)

data class TurnStopContext(
    val sessionId: String,
    val turnId: String,
    val mode: ExecutionMode,
    val filesModified: List<String>,
    val toolsExecuted: Int,
    val finalText: String,
    val verificationRetriesUsed: Int,
)

sealed interface StopGateDecision {
    data object Allow : StopGateDecision
    data class ObjectAndContinue(val feedback: String) : StopGateDecision
}

/**
 * DeepSeek Harness (`dsh`)-inspired unprivileged plugin contract.
 * Every capability (policy, hooks, plan-mode lock, stuck detector, verification
 * gate, experience distillation, rules injection) mounts cleanly as a plugin.
 */
interface HarnessPlugin {
    val id: String
    val priority: Int get() = 100

    fun onMount(ctx: PluginContext) {}
    fun onUnmount() {}

    suspend fun onPreStep(ctx: StepContext): StepDecision = StepDecision.Continue(ctx)
    suspend fun onRequest(ctx: RequestContext): RequestContext = ctx
    suspend fun onRequestError(ctx: RequestErrorContext): ErrorAction = ErrorAction.PassThrough
    suspend fun onBeforeTool(ctx: ToolCallContext): ToolGateDecision = ToolGateDecision.Proceed(ctx)
    suspend fun onAfterTool(ctx: ToolResultContext): ToolResultContext = ctx
    suspend fun onTurnStopping(ctx: TurnStopContext): StopGateDecision = StopGateDecision.Allow
}

class PluginKernel(
    val eventBus: HarnessEventBus = HarnessEventBus(),
) {
    private val mutex = Mutex()
    private val plugins = mutableListOf<HarnessPlugin>()
    private val disabledIds = mutableSetOf<String>()

    suspend fun register(plugin: HarnessPlugin) = mutex.withLock {
        plugins.removeAll { it.id == plugin.id }
        plugins.add(plugin)
        plugins.sortWith(compareBy<HarnessPlugin> { it.priority }.thenBy { it.id })
        if (plugin.id !in disabledIds) {
            plugin.onMount(PluginContext(eventBus))
        }
    }

    suspend fun unregister(pluginId: String) = mutex.withLock {
        val existing = plugins.firstOrNull { it.id == pluginId } ?: return@withLock
        plugins.remove(existing)
        existing.onUnmount()
    }

    suspend fun setEnabled(pluginId: String, enabled: Boolean) = mutex.withLock {
        val plugin = plugins.firstOrNull { it.id == pluginId } ?: return@withLock
        if (enabled && disabledIds.remove(pluginId)) {
            plugin.onMount(PluginContext(eventBus))
        } else if (!enabled && disabledIds.add(pluginId)) {
            plugin.onUnmount()
        }
    }

    suspend fun activePlugins(): List<HarnessPlugin> = mutex.withLock {
        plugins.filter { it.id !in disabledIds }
    }

    /** Waterfall: first Reject stops the step. */
    suspend fun runPreStep(initial: StepContext): StepDecision {
        var current = initial
        for (p in activePlugins()) {
            when (val d = p.onPreStep(current)) {
                is StepDecision.Continue -> current = d.context
                is StepDecision.Reject -> return d
            }
        }
        return StepDecision.Continue(current)
    }

    /** Waterfall: transforms outbound LLM request in priority order. */
    suspend fun runRequest(initial: RequestContext): RequestContext {
        var current = initial
        for (p in activePlugins()) {
            current = p.onRequest(current)
        }
        return current
    }

    /** Waterfall: first non-PassThrough error recovery wins. */
    suspend fun runRequestError(ctx: RequestErrorContext): ErrorAction {
        for (p in activePlugins()) {
            val action = p.onRequestError(ctx)
            if (action !is ErrorAction.PassThrough) return action
        }
        return ErrorAction.PassThrough
    }

    /** Waterfall: Deny beats NeedsApproval; NeedsApproval short-circuits lower-priority hooks. */
    suspend fun runBeforeTool(initial: ToolCallContext): ToolGateDecision {
        var current = initial
        for (p in activePlugins()) {
            when (val d = p.onBeforeTool(current)) {
                is ToolGateDecision.Proceed -> current = d.context
                is ToolGateDecision.NeedsApproval -> return d
                is ToolGateDecision.Deny -> return d
            }
        }
        return ToolGateDecision.Proceed(current)
    }

    /** Waterfall: transforms tool output (redaction, reminders, post-snapshot, telemetry). */
    suspend fun runAfterTool(initial: ToolResultContext): ToolResultContext {
        var current = initial
        for (p in activePlugins()) {
            current = p.onAfterTool(current)
        }
        return current
    }

    /** Serial governance gate: any plugin may object to ending the turn. */
    suspend fun runTurnStopping(ctx: TurnStopContext): StopGateDecision {
        for (p in activePlugins()) {
            val d = p.onTurnStopping(ctx)
            if (d is StopGateDecision.ObjectAndContinue) return d
        }
        return StopGateDecision.Allow
    }
}
