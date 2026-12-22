package com.openminis.app.skydive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import com.minispro.core.skydive.SkyDiveAction
import com.minispro.core.skydive.SkyDiveDisplayMode
import com.minispro.core.skydive.SkyDiveSessionStateMachine
import com.minispro.core.skydive.SkyDiveState
import com.openminis.app.accessibility.MinisAccessibilityService
import com.openminis.app.pro.ProHarnessHub
import com.openminis.app.sandbox.offload.A11yGesture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class SkyDiveIssue {
    OVERLAY_MISSING,
    A11Y_MISSING,
    ROOT_MISSING,
    VIRTUAL_DISPLAY_FAILED,
}

data class SkyDiveStartFailure(
    val issue: SkyDiveIssue,
    val messageZh: String,
) : IllegalStateException(messageZh)

/**
 * Android runtime coordinator for Skydive live control v2.2:
 * - Pre-flight checks (Overlay + Accessibility + Root) with clear actionable errors
 * - Real device screen resolution (`currentWindowMetrics`) instead of hardcoded 1080x2400
 * - Draggable touchable floating mini control pill (`暂停/继续` · `副屏/主屏` · `急停`)
 * - Main screen AccessibilityService gestures & screenshots + Root hidden virtual display
 * - 64-bit dHash perceptual frame-diff gating
 */
class SkyDiveRuntime(
    private val context: Context,
    private val hub: ProHarnessHub,
) {
    private val hud = SkyDiveOverlayHud(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val runtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sm = SkyDiveSessionStateMachine(SkyDiveDisplayMode.MAIN_SCREEN)

    private val _state = MutableStateFlow(SkyDiveState.IDLE)
    val state: StateFlow<SkyDiveState> = _state.asStateFlow()

    private val _displayMode = MutableStateFlow(SkyDiveDisplayMode.MAIN_SCREEN)
    val displayMode: StateFlow<SkyDiveDisplayMode> = _displayMode.asStateFlow()

    private val _lastIssue = MutableStateFlow<SkyDiveStartFailure?>(null)
    val lastIssue: StateFlow<SkyDiveStartFailure?> = _lastIssue.asStateFlow()

    init {
        hud.controlListener = object : SkyDiveOverlayHud.ControlListener {
            override fun onTogglePause() {
                val cur = _state.value
                if (cur == SkyDiveState.PAUSED_USER_TOUCH || cur == SkyDiveState.PAUSED_SENSITIVE) {
                    resume()
                    showToast("Skydive 已继续")
                } else {
                    onUserTouch()
                    showToast("Skydive 已暂停让权")
                }
            }

            override fun onSwitchDisplayMode() {
                val nextMode = if (_displayMode.value == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY) {
                    SkyDiveDisplayMode.MAIN_SCREEN
                } else {
                    SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY
                }
                runtimeScope.launch {
                    val res = start(nextMode)
                    res.fold(
                        onSuccess = { showToast(it) },
                        onFailure = { showToast(it.message ?: "切换显示模式失败") },
                    )
                }
            }

            override fun onStop() {
                runtimeScope.launch {
                    stop()
                    showToast("已急停 Skydive")
                }
            }
        }
    }

    fun realScreenSize(): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width().coerceAtLeast(1) to b.height().coerceAtLeast(1)
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
        }
    }

    suspend fun start(mode: SkyDiveDisplayMode = SkyDiveDisplayMode.MAIN_SCREEN): Result<String> {
        _lastIssue.value = null
        if (mode == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY) {
            val id = hub.rootVirtualDisplay.ensureCreated(hub.rootAuditLog, "skydive").getOrElse { err ->
                val isRootErr = err.message?.contains("Root") == true
                val failure = SkyDiveStartFailure(
                    issue = if (isRootErr) SkyDiveIssue.ROOT_MISSING else SkyDiveIssue.VIRTUAL_DISPLAY_FAILED,
                    messageZh = err.message ?: "无法创建后台虚拟副屏",
                )
                _lastIssue.value = failure
                return Result.failure(failure)
            }
            _displayMode.value = mode
            sm = SkyDiveSessionStateMachine(mode)
            sm.start()
            _state.value = sm.state
            if (hud.canDrawOverlays()) {
                hud.show(sm.state, mode, hub.policyTier.value.bypassesAllApprovals)
                hud.updateBanner(sm.state, hub.policyTier.value.bypassesAllApprovals, mode)
            }
            return Result.success("已在副屏 #$id 开启 Skydive（点「急停」可立即关闭并恢复）")
        }

        // Main screen pre-flight checks so /skydive never fails silently!
        if (!Settings.canDrawOverlays(context)) {
            val f = SkyDiveStartFailure(
                issue = SkyDiveIssue.OVERLAY_MISSING,
                messageZh = "请先开启「悬浮窗权限」，才能显示实时光标和急停胶囊",
            )
            _lastIssue.value = f
            return Result.failure(f)
        }
        if (MinisAccessibilityService.getInstance() == null) {
            val f = SkyDiveStartFailure(
                issue = SkyDiveIssue.A11Y_MISSING,
                messageZh = "无障碍服务尚未就绪，请去系统设置保持开启「MinisPro 无障碍」",
            )
            _lastIssue.value = f
            return Result.failure(f)
        }

        // Tear down virtual display if switching back to main screen
        if (_displayMode.value == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY && hub.rootVirtualDisplay.activeDisplayId != null) {
            runCatching { hub.rootVirtualDisplay.destroy(hub.rootAuditLog, "skydive") }
        }

        _displayMode.value = mode
        sm = SkyDiveSessionStateMachine(mode)
        sm.start()
        _state.value = sm.state
        val fullAuto = hub.policyTier.value.bypassesAllApprovals
        hud.show(sm.state, mode, fullAuto)
        hud.updateBanner(sm.state, fullAuto, mode)

        // Immediate visible pulse near lower-center so user immediately knows Skydive is alive
        val (w, h) = realScreenSize()
        hud.updateCursor(w * 0.5f, h * 0.52f, "已就绪 · 说指令即可", showRipple = true)
        return Result.success("已在主屏开启 Skydive（可拖动悬浮胶囊暂停 / 切副屏 / 急停）")
    }

    fun clearIssue() {
        _lastIssue.value = null
    }

    fun steer(instruction: String) {
        sm.onVoiceBargeIn(instruction)
        _state.value = sm.state
        hud.updateBanner(sm.state, hub.policyTier.value.bypassesAllApprovals, _displayMode.value)
    }

    fun onUserTouch() {
        if (sm.onUserPhysicalTouch()) {
            _state.value = sm.state
            hud.updateBanner(sm.state, hub.policyTier.value.bypassesAllApprovals, _displayMode.value)
        }
    }

    fun resume() {
        sm.resume()
        _state.value = sm.state
        hud.updateBanner(sm.state, hub.policyTier.value.bypassesAllApprovals, _displayMode.value)
    }

    suspend fun stop() {
        sm.stop()
        _state.value = sm.state
        hud.hide()
        if (_displayMode.value == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY || hub.rootVirtualDisplay.activeDisplayId != null) {
            runCatching { hub.rootVirtualDisplay.destroy(hub.rootAuditLog, "skydive") }
        }
        _displayMode.value = SkyDiveDisplayMode.MAIN_SCREEN
    }

    suspend fun executeAction(
        action: SkyDiveAction,
        widthPx: Int = 0,
        heightPx: Int = 0,
        packageName: String = "",
    ): Boolean {
        val (realW, realH) = realScreenSize()
        val w = if (widthPx > 0) widthPx else realW
        val h = if (heightPx > 0) heightPx else realH

        val sensitive = sm.checkSensitiveAction(
            policyTier = hub.policyTier.value,
            isPasswordScreen = false,
            isSecureFlag = false,
            packageName = packageName,
            targetLabel = action.reason.ifBlank { action.text.orEmpty() },
        )
        if (sensitive.isSensitive) {
            _state.value = sm.state
            hud.updateBanner(sm.state, false, _displayMode.value)
            return false
        }

        val (x, y) = SkyDiveSessionStateMachine.toPixel(action.normX ?: 500f, action.normY ?: 500f, w, h)
        if (_displayMode.value == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY) {
            return when (action.kind) {
                "tap" -> hub.rootVirtualDisplay.tap(x, y).ok
                "swipe" -> {
                    val (x2, y2) = SkyDiveSessionStateMachine.toPixel(action.normX2 ?: 500f, action.normY2 ?: 200f, w, h)
                    hub.rootVirtualDisplay.swipe(x, y, x2, y2).ok
                }
                "back" -> hub.rootVirtualDisplay.keyEvent(4).ok
                "home" -> hub.rootVirtualDisplay.keyEvent(3).ok
                else -> false
            }
        }

        hud.updateCursor(x.toFloat(), y.toFloat(), action.reason.take(14), showRipple = action.kind == "tap")
        val a11y = MinisAccessibilityService.getInstance() ?: return false
        return when (action.kind) {
            "tap" -> a11y.dispatchSegments(listOf(A11yGesture.Segment(listOf(x.toFloat() to y.toFloat()), 60L)))
            "swipe" -> {
                val (x2, y2) = SkyDiveSessionStateMachine.toPixel(action.normX2 ?: 500f, action.normY2 ?: 200f, w, h)
                a11y.dispatchSegments(listOf(A11yGesture.Segment(listOf(x.toFloat() to y.toFloat(), x2.toFloat() to y2.toFloat()), 260L)))
            }
            "back" -> a11y.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            "home" -> a11y.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
            else -> false
        }
    }

    /** Computes a compact 64-bit perceptual difference hash (dHash) on any bitmap. */
    fun computeDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val p1 = scaled.getPixel(x, y)
                val p2 = scaled.getPixel(x + 1, y)
                val l1 = ((p1 shr 16) and 0xFF) * 30 + ((p1 shr 8) and 0xFF) * 59 + (p1 and 0xFF) * 11
                val l2 = ((p2 shr 16) and 0xFF) * 30 + ((p2 shr 8) and 0xFF) * 59 + (p2 and 0xFF) * 11
                if (l1 > l2) hash = hash or (1L shl bit)
                bit++
            }
        }
        if (scaled != bitmap) scaled.recycle()
        return hash
    }

    suspend fun captureVirtualDisplayFrame(outFile: File): Bitmap? {
        val f = hub.rootVirtualDisplay.captureFramePng(outFile).getOrNull() ?: return null
        return BitmapFactory.decodeFile(f.absolutePath)
    }

    fun shouldSendFrame(bitmap: Bitmap): Boolean = sm.evaluateFrame(computeDHash(bitmap)).shouldSendToModel

    private fun showToast(msg: String) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
    }
}
