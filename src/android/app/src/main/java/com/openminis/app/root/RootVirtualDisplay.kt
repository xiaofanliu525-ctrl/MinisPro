package com.openminis.app.root

import java.io.File

/**
 * Root-powered hidden background virtual display controller.
 *
 * Allows MinisPro SkyDive to launch, capture, and interact with apps on an
 * off-screen display so the user can keep using their main screen uninterrupted
 * ("never fight over the screen").
 */
class RootVirtualDisplay(
    private val widthPx: Int = 1080,
    private val heightPx: Int = 2400,
    private val densityDpi: Int = 420,
) {
    @Volatile var activeDisplayId: Int? = null
        private set

    private var prevOverlaySetting: String? = null

    /**
     * Provisions a virtual secondary display using Android's shell/root overlay
     * display facility (`overlay_display_devices`) when no external virtual display
     * daemon is attached, returning its displayId.
     */
    suspend fun ensureCreated(auditLog: RootAuditLog? = null, sessionId: String = "skydive"): Result<Int> {
        activeDisplayId?.let { return Result.success(it) }
        val env = RootShellManager.detect()
        if (!env.available) {
            return Result.failure(IllegalStateException("后台隐藏副屏需要 Root 权限（Magisk / KernelSU / APatch）"))
        }

        val beforeIds = queryDisplayIds()
        prevOverlaySetting = RootShellManager.exec("settings get global overlay_display_devices").stdout.trim()
        val spec = "${widthPx}x${heightPx}/${densityDpi}"
        val setRes = RootShellManager.exec(
            command = "settings put global overlay_display_devices '$spec'",
            auditLog = auditLog,
            sessionId = sessionId,
            summaryZh = "创建后台虚拟副屏（$spec）",
            undoCommand = if (prevOverlaySetting.isNullOrBlank() || prevOverlaySetting == "null") {
                "settings delete global overlay_display_devices"
            } else {
                "settings put global overlay_display_devices '${prevOverlaySetting}'"
            },
        )
        if (!setRes.ok) {
            return Result.failure(IllegalStateException("无法创建虚拟副屏: ${setRes.stderr}"))
        }

        // Wait briefly for DisplayManager to register the new display.
        repeat(10) {
            val afterIds = queryDisplayIds()
            val added = (afterIds - beforeIds).firstOrNull { it != 0 }
            if (added != null) {
                activeDisplayId = added
                return Result.success(added)
            }
            kotlinx.coroutines.delay(250)
        }
        return Result.failure(IllegalStateException("虚拟副屏已请求但系统未注册新 displayId"))
    }

    suspend fun launchAppOnVirtualDisplay(packageName: String, activityComponent: String? = null): Result<RootCommandResult> {
        val id = activeDisplayId ?: return Result.failure(IllegalStateException("虚拟副屏尚未启动"))
        val cmd = if (!activityComponent.isNullOrBlank()) {
            "am start --display $id -n '$activityComponent'"
        } else {
            "monkey -p '$packageName' -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; " +
                "act=\$(cmd package resolve-activity --brief '$packageName' | tail -n 1); " +
                "am start --display $id -n \"\$act\""
        }
        return Result.success(RootShellManager.exec(cmd, timeoutSeconds = 15))
    }

    suspend fun captureFramePng(outFile: File): Result<File> {
        val id = activeDisplayId ?: return Result.failure(IllegalStateException("虚拟副屏尚未启动"))
        outFile.parentFile?.mkdirs()
        val res = RootShellManager.exec("screencap -d $id -p '${outFile.absolutePath}'", timeoutSeconds = 10)
        return if (res.ok && outFile.length() > 0) Result.success(outFile)
        else Result.failure(IllegalStateException("副屏截帧失败: ${res.stderr}"))
    }

    suspend fun tap(x: Int, y: Int): RootCommandResult {
        val id = activeDisplayId ?: return RootCommandResult(-1, "", "虚拟副屏未启动", 0L)
        return RootShellManager.exec("input -d $id tap $x $y", timeoutSeconds = 5)
    }

    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int = 260): RootCommandResult {
        val id = activeDisplayId ?: return RootCommandResult(-1, "", "虚拟副屏未启动", 0L)
        return RootShellManager.exec("input -d $id swipe $x1 $y1 $x2 $y2 $durationMs", timeoutSeconds = 8)
    }

    suspend fun keyEvent(keyCode: Int): RootCommandResult {
        val id = activeDisplayId ?: return RootCommandResult(-1, "", "虚拟副屏未启动", 0L)
        return RootShellManager.exec("input -d $id keyevent $keyCode", timeoutSeconds = 5)
    }

    suspend fun destroy(auditLog: RootAuditLog? = null, sessionId: String = "skydive") {
        val restoreCmd = if (prevOverlaySetting.isNullOrBlank() || prevOverlaySetting == "null") {
            "settings delete global overlay_display_devices"
        } else {
            "settings put global overlay_display_devices '$prevOverlaySetting'"
        }
        RootShellManager.exec(
            command = restoreCmd,
            auditLog = auditLog,
            sessionId = sessionId,
            summaryZh = "销毁后台虚拟副屏并恢复系统设置",
        )
        activeDisplayId = null
        prevOverlaySetting = null
    }

    private suspend fun queryDisplayIds(): Set<Int> {
        val out = RootShellManager.exec("dumpsys display", timeoutSeconds = 6).stdout
        return Regex("""(?:displayId=|mDisplayId=)(\d+)""").findAll(out).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
    }
}
