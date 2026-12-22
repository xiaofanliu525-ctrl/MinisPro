package com.openminis.app.root

import android.content.Context
import java.io.File

/**
 * Optional native-speed Linux chroot runtime powered by Root.
 * Runs directly on the host ARM64 kernel without PRoot's ptrace overhead
 * while bind-mounting the exact same `/var/minis/` directories.
 * Falls back cleanly to standard PRoot when disabled or unrooted.
 */
class NativeChrootRuntime(private val context: Context) {

    private val chrootDir = File(context.filesDir, "minispro-chroot")
    private val minisSharedHost = File(context.filesDir, "minis-global")

    fun rootfsPath(): String = chrootDir.absolutePath

    suspend fun isReady(): Boolean {
        if (!RootShellManager.detect().available) return false
        val res = RootShellManager.exec("[ -x '${chrootDir.absolutePath}/bin/sh' ] && echo OK || echo NO")
        return res.ok && res.stdout.trim() == "OK"
    }

    suspend fun ensureMounted(sessionWorkspaceHostDir: File? = null): Result<Unit> {
        val env = RootShellManager.detect()
        if (!env.available) return Result.failure(IllegalStateException("无 Root 权限，请继续使用 PRoot 沙箱"))
        val r = chrootDir.absolutePath
        if (!File(r, "bin/sh").exists()) {
            return Result.failure(IllegalStateException("尚未准备原生 chroot 根文件系统：$r"))
        }

        val mountScript = buildString {
            appendLine("set -e")
            appendLine("mkdir -p '$r/proc' '$r/sys' '$r/dev' '$r/dev/pts' '$r/var/minis' '$r/var/minis/workspace' '$r/var/minis/shared' '$r/var/minis/memory'")
            appendLine("mountpoint -q '$r/proc' || mount -t proc proc '$r/proc'")
            appendLine("mountpoint -q '$r/sys' || mount -t sysfs sys '$r/sys'")
            appendLine("mountpoint -q '$r/dev' || mount --bind /dev '$r/dev'")
            appendLine("mountpoint -q '$r/dev/pts' || mount --bind /dev/pts '$r/dev/pts'")
            if (minisSharedHost.exists()) {
                appendLine("mountpoint -q '$r/var/minis/shared' || mount --bind '${minisSharedHost.absolutePath}/shared' '$r/var/minis/shared' 2>/dev/null || true")
                appendLine("mountpoint -q '$r/var/minis/memory' || mount --bind '${minisSharedHost.absolutePath}/memory' '$r/var/minis/memory' 2>/dev/null || true")
            }
            if (sessionWorkspaceHostDir != null && sessionWorkspaceHostDir.exists()) {
                appendLine("mountpoint -q '$r/var/minis/workspace' && umount -l '$r/var/minis/workspace' || true")
                appendLine("mount --bind '${sessionWorkspaceHostDir.absolutePath}' '$r/var/minis/workspace'")
            }
            appendLine("cp /etc/resolv.conf '$r/etc/resolv.conf' 2>/dev/null || printf 'nameserver 223.5.5.5\\nnameserver 1.1.1.1\\n' > '$r/etc/resolv.conf'")
        }
        val res = RootShellManager.exec(mountScript, timeoutSeconds = 20)
        return if (res.ok) Result.success(Unit)
        else Result.failure(IllegalStateException("挂载原生 chroot 失败: ${res.stderr}"))
    }

    suspend fun execInChroot(command: String, timeoutSeconds: Long = 120): RootCommandResult {
        val escaped = command.replace("'", "'\\''")
        val r = chrootDir.absolutePath
        val full = "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin chroot '$r' /bin/sh -c '$escaped'"
        return RootShellManager.exec(full, timeoutSeconds = timeoutSeconds)
    }

    suspend fun unmountAll(): RootCommandResult {
        val r = chrootDir.absolutePath
        val cmd = """
            for p in var/minis/workspace var/minis/shared var/minis/memory dev/pts dev sys proc; do
              mountpoint -q '$r'/${'$'}p && umount -l '$r'/${'$'}p || true
            done
        """.trimIndent()
        return RootShellManager.exec(cmd, timeoutSeconds = 15)
    }
}
