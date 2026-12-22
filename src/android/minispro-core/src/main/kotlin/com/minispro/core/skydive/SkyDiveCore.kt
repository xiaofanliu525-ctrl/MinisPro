package com.minispro.core.skydive

import com.minispro.core.memory.BiTemporalMemoryCore
import com.minispro.core.policy.PolicyTier
import com.minispro.core.runtime.EffortLevel
import com.minispro.core.runtime.ModelCapabilities
import com.minispro.core.runtime.ModelProfileAdapter
import com.minispro.core.runtime.TaskKind
import kotlinx.serialization.Serializable

@Serializable
enum class SkyDiveState {
    IDLE,
    RUNNING_FAST,
    RUNNING_SLOW_RECOVERY,
    PAUSED_USER_TOUCH,
    PAUSED_SENSITIVE,
    STOPPED,
}

@Serializable
enum class SkyDiveDisplayMode {
    MAIN_SCREEN,
    ROOT_VIRTUAL_DISPLAY,
}

@Serializable
data class SkyDiveAction(
    val kind: String, // tap | long_press | swipe | type | back | home | annotate | wait | done
    val normX: Float? = null, // 0..1000
    val normY: Float? = null, // 0..1000
    val normX2: Float? = null,
    val normY2: Float? = null,
    val text: String? = null,
    val reason: String = "",
)

@Serializable
data class FrameGateDecision(
    val shouldSendToModel: Boolean,
    val reason: String,
    val diffBits: Int,
)

@Serializable
data class SensitiveCheckResult(
    val isSensitive: Boolean,
    val reasonZh: String = "",
)

/**
 * Pure-JVM controller core for MinisPro's OpenAI Skydive-inspired real-time
 * phone control loop:
 * - Adaptive frame-diff gating (static screens cost 0 tokens)
 * - Fast/slow dual-brain effort routing (snappy taps on DeepSeek/VLM, deep thought on recovery)
 * - Voice barge-in steering (invalidates stale queued action batches immediately)
 * - Physical touch instant-yield on MAIN_SCREEN (ignored on isolated ROOT_VIRTUAL_DISPLAY)
 * - Sensitive action guard (automatically bypassed ONLY in FULL_AUTO policy tier)
 */
class SkyDiveSessionStateMachine(
    val displayMode: SkyDiveDisplayMode = SkyDiveDisplayMode.MAIN_SCREEN,
    private val frameDiffThresholdBits: Int = 4,
    private val escalateAfterFailedReflections: Int = 2,
) {
    @Volatile var state: SkyDiveState = SkyDiveState.IDLE
        private set

    @Volatile var generationToken: Long = 0L
        private set

    private var lastSentFrameHash: Long? = null
    private var failedReflections = 0
    private val pendingSteerQueue = ArrayDeque<String>()

    fun start() {
        state = SkyDiveState.RUNNING_FAST
        failedReflections = 0
        lastSentFrameHash = null
        generationToken++
    }

    fun stop() {
        state = SkyDiveState.STOPPED
        generationToken++
        pendingSteerQueue.clear()
    }

    /** Called on manual screen touch. Only yields on MAIN_SCREEN; ROOT_VIRTUAL_DISPLAY is isolated. */
    fun onUserPhysicalTouch(): Boolean {
        if (displayMode == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY) return false
        if (state == SkyDiveState.RUNNING_FAST || state == SkyDiveState.RUNNING_SLOW_RECOVERY) {
            state = SkyDiveState.PAUSED_USER_TOUCH
            generationToken++
            return true
        }
        return false
    }

    /** User speaks/types mid-run: cancels stale action generation and redirects immediately. */
    fun onVoiceBargeIn(instruction: String): Long {
        generationToken++
        pendingSteerQueue.addLast(instruction)
        if (state == SkyDiveState.PAUSED_USER_TOUCH || state == SkyDiveState.RUNNING_SLOW_RECOVERY) {
            state = SkyDiveState.RUNNING_FAST
        }
        return generationToken
    }

    fun drainSteeringInstructions(): List<String> {
        val out = pendingSteerQueue.toList()
        pendingSteerQueue.clear()
        return out
    }

    fun resume() {
        if (state == SkyDiveState.PAUSED_USER_TOUCH || state == SkyDiveState.PAUSED_SENSITIVE) {
            state = SkyDiveState.RUNNING_FAST
            generationToken++
        }
    }

    /** Decides whether a captured frame meaningfully changed and deserves sending to the VLM. */
    fun evaluateFrame(dHash: Long, forceSend: Boolean = false): FrameGateDecision {
        val prev = lastSentFrameHash
        if (forceSend || prev == null) {
            lastSentFrameHash = dHash
            return FrameGateDecision(true, if (prev == null) "first_frame" else "forced", 64)
        }
        val dist = BiTemporalMemoryCore.hammingDistance64(prev, dHash)
        return if (dist > frameDiffThresholdBits) {
            lastSentFrameHash = dHash
            FrameGateDecision(true, "screen_changed", dist)
        } else {
            FrameGateDecision(false, "static_skipped", dist)
        }
    }

    /** Reflection check after executing an action: escalates to slow brain after repeated stalls. */
    fun recordReflection(screenChanged: Boolean): SkyDiveState {
        if (screenChanged) {
            failedReflections = 0
            state = SkyDiveState.RUNNING_FAST
        } else {
            failedReflections++
            if (failedReflections >= escalateAfterFailedReflections) {
                state = SkyDiveState.RUNNING_SLOW_RECOVERY
            }
        }
        return state
    }

    fun currentEffort(capabilities: ModelCapabilities, manualLock: EffortLevel? = null): EffortLevel {
        val kind = if (state == SkyDiveState.RUNNING_SLOW_RECOVERY) TaskKind.UI_RECOVERY else TaskKind.UI_ACTION
        return ModelProfileAdapter.recommendEffort(capabilities, kind, manualLock)
    }

    fun checkSensitiveAction(
        policyTier: PolicyTier,
        isPasswordScreen: Boolean,
        isSecureFlag: Boolean,
        packageName: String,
        targetLabel: String,
    ): SensitiveCheckResult {
        val check = detectSensitive(isPasswordScreen, isSecureFlag, packageName, targetLabel)
        if (!check.isSensitive) return check
        if (policyTier.bypassesAllApprovals) {
            return SensitiveCheckResult(false, "完全权限已自动放行：${check.reasonZh}")
        }
        state = SkyDiveState.PAUSED_SENSITIVE
        generationToken++
        return check
    }

    companion object {
        private val SENSITIVE_KEYWORDS = listOf(
            "支付", "付款", "转账", "确认订单", "立即购买", "发红包", "发送", "删除", "卸载", "清空", "格式化",
            "pay now", "transfer", "checkout", "confirm order", "delete", "uninstall", "send message",
        )
        private val SENSITIVE_PACKAGES = listOf(
            "alipay", "wallet", "bank", "unionpay", "paypal", "com.tencent.mm.plugin.wallet",
        )

        fun detectSensitive(
            isPasswordScreen: Boolean,
            isSecureFlag: Boolean,
            packageName: String,
            targetLabel: String,
        ): SensitiveCheckResult {
            if (isPasswordScreen) return SensitiveCheckResult(true, "检测到密码输入框")
            if (isSecureFlag) return SensitiveCheckResult(true, "检测到受保护安全界面（FLAG_SECURE）")
            val pkg = packageName.lowercase()
            if (SENSITIVE_PACKAGES.any { pkg.contains(it) }) {
                return SensitiveCheckResult(true, "涉及支付或银行类应用（$packageName）")
            }
            val lbl = targetLabel.lowercase()
            val hit = SENSITIVE_KEYWORDS.firstOrNull { lbl.contains(it) }
            if (hit != null) {
                return SensitiveCheckResult(true, "目标操作命中敏感词「$hit」")
            }
            return SensitiveCheckResult(false)
        }

        /** Converts normalized 0..1000 coordinates to actual screen pixels. */
        fun toPixel(normX: Float, normY: Float, widthPx: Int, heightPx: Int): Pair<Int, Int> {
            val x = ((normX.coerceIn(0f, 1000f) / 1000f) * widthPx).toInt().coerceIn(0, (widthPx - 1).coerceAtLeast(0))
            val y = ((normY.coerceIn(0f, 1000f) / 1000f) * heightPx).toInt().coerceIn(0, (heightPx - 1).coerceAtLeast(0))
            return x to y
        }
    }
}
