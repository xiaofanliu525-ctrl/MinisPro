package com.minispro.core.runtime

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.Serializable

/**
 * Immutable append-only event stream emitted by :minispro-core.
 * Shared across UI timelines, Brain X-Ray visualizers, audit logs, and evals.
 */
@Serializable
sealed interface HarnessEvent {
    val sessionId: String
    val timestampMs: Long

    @Serializable
    data class TurnStarted(
        override val sessionId: String,
        val turnId: String,
        val mode: ExecutionMode,
        val promptPreview: String,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class ModelRequestPrepared(
        override val sessionId: String,
        val turnId: String,
        val modelId: String,
        val effort: EffortLevel,
        val toolCount: Int,
        val estimatedTokens: Int,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class ThoughtRecorded(
        override val sessionId: String,
        val turnId: String,
        val nodeId: String,
        val content: String,
        val effort: EffortLevel,
        val durationMs: Long,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class ToolCallRequested(
        override val sessionId: String,
        val turnId: String,
        val callId: String,
        val toolName: String,
        val argsSummary: String,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class ToolCallGated(
        override val sessionId: String,
        val turnId: String,
        val callId: String,
        val toolName: String,
        val outcome: String, // allowed | auto_full_access | asked | denied | blocked
        val reason: String,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class ToolCallCompleted(
        override val sessionId: String,
        val turnId: String,
        val callId: String,
        val toolName: String,
        val success: Boolean,
        val durationMs: Long,
        val outputSummary: String,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class CheckpointCreated(
        override val sessionId: String,
        val turnId: String,
        val checkpointId: String,
        val label: String,
        val changedFilesCount: Int,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class LoopDetected(
        override val sessionId: String,
        val turnId: String,
        val strategy: String,
        val severity: String, // warning | critical
        val message: String,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class TurnStoppingObjected(
        override val sessionId: String,
        val turnId: String,
        val pluginId: String,
        val feedback: String,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class TurnCompleted(
        override val sessionId: String,
        val turnId: String,
        val status: String, // ok | stopped | error
        val durationMs: Long,
        val totalTokens: Int,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class RootActionAudited(
        override val sessionId: String,
        val auditId: String,
        val summaryZh: String,
        val command: String,
        val reversible: Boolean,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent

    @Serializable
    data class SkyDiveEvent(
        override val sessionId: String,
        val kind: String, // frame_sent | frame_skipped | action | barge_in | touch_yield | sensitive_pause | escalated
        val detail: String,
        val displayId: Int = 0,
        override val timestampMs: Long = System.currentTimeMillis(),
    ) : HarnessEvent
}

class HarnessEventBus(extraBufferCapacity: Int = 256) {
    private val _events = MutableSharedFlow<HarnessEvent>(extraBufferCapacity = extraBufferCapacity)
    val events: SharedFlow<HarnessEvent> = _events.asSharedFlow()

    fun emit(event: HarnessEvent) {
        _events.tryEmit(event)
    }
}
