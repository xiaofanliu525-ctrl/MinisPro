package com.openminis.app.root

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

enum class RootProvider(val labelZh: String) {
    NONE("未检测到 Root（自动降级 Shizuku / PRoot）"),
    MAGISK("Magisk"),
    KERNEL_SU("KernelSU / SukiSU"),
    APATCH("APatch"),
    GENERIC_SU("通用 su");
}

data class RootCommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long,
) {
    val ok: Boolean get() = exitCode == 0
}

data class RootEnvironmentInfo(
    val available: Boolean,
    val provider: RootProvider,
    val suPath: String?,
    val versionSummary: String,
    val androidSdk: Int,
)

/**
 * Unified Root shell manager supporting Magisk, KernelSU, and APatch.
 * Falls back cleanly when the device is not rooted.
 */
object RootShellManager {

    private val mutex = Mutex()
    @Volatile private var cachedInfo: RootEnvironmentInfo? = null

    private val SU_CANDIDATES = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/debug_ramdisk/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su",
    )

    suspend fun detect(forceRefresh: Boolean = false): RootEnvironmentInfo = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cachedInfo?.takeIf { it.available }?.let { return@withContext it }
        }

        val foundSu = SU_CANDIDATES.firstOrNull { File(it).canExecute() } ?: "su"
        val check = runRaw(foundSu, "id", timeoutSeconds = 5)
        val info = if (!check.ok || !check.stdout.contains("uid=0")) {
            RootEnvironmentInfo(
                available = false,
                provider = RootProvider.NONE,
                suPath = null,
                versionSummary = check.stderr.ifBlank { "未取得 uid=0（请检查 SukiSU/Magisk 授权）" }.take(120),
                androidSdk = android.os.Build.VERSION.SDK_INT,
            )
        } else {
            // Probe provider & version FROM INSIDE su shell (unprivileged app UID cannot stat /data/adb/*)
            val probeCmd = buildString {
                append("if [ -d /data/adb/ksu ]; then echo 'PROV:KSU'; ")
                append("elif [ -d /data/adb/ap ]; then echo 'PROV:AP'; ")
                append("elif [ -d /data/adb/magisk ]; then echo 'PROV:MAGISK'; ")
                append("else echo 'PROV:GENERIC'; fi; ")
                append("su -v 2>/dev/null || magisk -v 2>/dev/null || ksud -V 2>/dev/null || apd -V 2>/dev/null || true")
            }
            val verRes = runRaw(foundSu, probeCmd, timeoutSeconds = 5)
            val rawOut = verRes.stdout.trim()
            val lines = rawOut.lines().map { it.trim() }.filter { it.isNotBlank() }
            val provTag = lines.firstOrNull { it.startsWith("PROV:") }.orEmpty()
            val verText = lines.filterNot { it.startsWith("PROV:") }.joinToString(" ").ifBlank { "uid=0" }.take(120)
            val provider = when {
                provTag == "PROV:KSU" || verText.contains("ksu", ignoreCase = true) || verText.contains("sukisu", ignoreCase = true) -> RootProvider.KERNEL_SU
                provTag == "PROV:AP" || verText.contains("apatch", ignoreCase = true) -> RootProvider.APATCH
                provTag == "PROV:MAGISK" || verText.contains("magisk", ignoreCase = true) -> RootProvider.MAGISK
                else -> RootProvider.GENERIC_SU
            }
            RootEnvironmentInfo(
                available = true,
                provider = provider,
                suPath = foundSu,
                versionSummary = verText,
                androidSdk = android.os.Build.VERSION.SDK_INT,
            )
        }
        // Only cache positive grants so newly authorized Root works immediately without killing the app.
        cachedInfo = if (info.available) info else null
        info
    }

    suspend fun exec(
        command: String,
        timeoutSeconds: Long = 30,
        auditLog: RootAuditLog? = null,
        sessionId: String = "system",
        summaryZh: String? = null,
        undoCommand: String? = null,
    ): RootCommandResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val env = detect()
            if (!env.available || env.suPath == null) {
                return@withContext RootCommandResult(-1, "", "设备未 Root 或未授予 MinisPro Root 权限", 0L)
            }
            val result = runRaw(env.suPath, command, timeoutSeconds)
            if (auditLog != null && summaryZh != null) {
                auditLog.record(
                    sessionId = sessionId,
                    summaryZh = summaryZh,
                    command = command,
                    exitCode = result.exitCode,
                    undoCommand = undoCommand,
                )
            }
            result
        }
    }

    private fun runRaw(suBinary: String, command: String, timeoutSeconds: Long): RootCommandResult {
        val start = System.currentTimeMillis()
        return try {
            val proc = ProcessBuilder(suBinary, "-c", command).start()
            val outBuf = StringBuilder()
            val errBuf = StringBuilder()
            val outThread = Thread {
                proc.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                    val chunk = CharArray(4096)
                    var n = r.read(chunk)
                    while (n >= 0 && outBuf.length < 256_000) {
                        outBuf.append(chunk, 0, n)
                        n = r.read(chunk)
                    }
                }
            }.apply { isDaemon = true; start() }
            val errThread = Thread {
                proc.errorStream.bufferedReader(Charsets.UTF_8).use { r ->
                    val chunk = CharArray(4096)
                    var n = r.read(chunk)
                    while (n >= 0 && errBuf.length < 64_000) {
                        errBuf.append(chunk, 0, n)
                        n = r.read(chunk)
                    }
                }
            }.apply { isDaemon = true; start() }

            val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return RootCommandResult(-124, outBuf.toString(), "Root 命令超时（>${timeoutSeconds}s）", System.currentTimeMillis() - start)
            }
            outThread.join(1000)
            errThread.join(1000)
            RootCommandResult(proc.exitValue(), outBuf.toString(), errBuf.toString(), System.currentTimeMillis() - start)
        } catch (t: Throwable) {
            RootCommandResult(-1, "", t.message ?: t.javaClass.simpleName, System.currentTimeMillis() - start)
        }
    }
}
