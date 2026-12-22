package com.openminis.app.root

import android.content.Context
import com.minispro.core.policy.PolicyEngine
import com.minispro.core.plugin.ToolCallContext
import com.minispro.core.plugin.ToolGateDecision
import com.minispro.core.runtime.ExecutionMode
import java.io.File

/**
 * Curated Root convenience toolbox exposing real superuser utilities
 * while flowing uniformly through the 4-tier PolicyEngine (incl. FULL_AUTO)
 * and RootAuditLog with one-tap undo wherever reversible.
 */
class RootToolbox(
    private val context: Context,
    private val auditLog: RootAuditLog = RootAuditLog(context),
    private val policyEngine: PolicyEngine,
) {
    private suspend fun checkPolicy(sessionId: String, action: String, cmd: String): ToolGateDecision =
        policyEngine.onBeforeTool(
            ToolCallContext(
                sessionId = sessionId,
                turnId = "root_${System.currentTimeMillis()}",
                callId = "rc_${System.nanoTime()}",
                toolName = "root_tool",
                argsJson = "{\"action\":\"$action\"}",
                mode = ExecutionMode.BUILD,
                command = cmd,
            ),
        )

    suspend fun freezeApp(packageName: String, sessionId: String): Pair<ToolGateDecision, RootCommandResult?> {
        val cmd = "pm disable-user --user 0 '$packageName'"
        val gate = checkPolicy(sessionId, "freeze", cmd)
        if (gate !is ToolGateDecision.Proceed) return gate to null
        val res = RootShellManager.exec(
            command = cmd,
            auditLog = auditLog,
            sessionId = sessionId,
            summaryZh = "冻结应用 $packageName",
            undoCommand = "pm enable '$packageName'",
        )
        return gate to res
    }

    suspend fun unfreezeApp(packageName: String, sessionId: String): Pair<ToolGateDecision, RootCommandResult?> {
        val cmd = "pm enable '$packageName'"
        val gate = checkPolicy(sessionId, "unfreeze", cmd)
        if (gate !is ToolGateDecision.Proceed) return gate to null
        val res = RootShellManager.exec(
            command = cmd,
            auditLog = auditLog,
            sessionId = sessionId,
            summaryZh = "解冻应用 $packageName",
            undoCommand = "pm disable-user --user 0 '$packageName'",
        )
        return gate to res
    }

    suspend fun whitelistKeepAlive(sessionId: String): Pair<ToolGateDecision, RootCommandResult?> {
        val pkg = context.packageName
        val cmd = "dumpsys deviceidle whitelist +$pkg && cmd appops set $pkg RUN_IN_BACKGROUND allow && cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow"
        val gate = checkPolicy(sessionId, "keepalive", cmd)
        if (gate !is ToolGateDecision.Proceed) return gate to null
        val res = RootShellManager.exec(
            command = cmd,
            auditLog = auditLog,
            sessionId = sessionId,
            summaryZh = "配置 MinisPro 后台免杀白名单",
            undoCommand = "dumpsys deviceidle whitelist -$pkg",
        )
        return gate to res
    }

    suspend fun backupAppData(packageName: String, sessionId: String): Pair<ToolGateDecision, File?> {
        val outDir = File(context.filesDir, "minispro/app-backups").apply { mkdirs() }
        val tarFile = File(outDir, "${packageName}_${System.currentTimeMillis()}.tar.gz")
        val cmd = "tar -czf '${tarFile.absolutePath}' -C /data/data '$packageName' --exclude='*/cache*' --exclude='*/code_cache*'"
        val gate = checkPolicy(sessionId, "backup_app", cmd)
        if (gate !is ToolGateDecision.Proceed) return gate to null
        val res = RootShellManager.exec(
            command = cmd,
            timeoutSeconds = 120,
            auditLog = auditLog,
            sessionId = sessionId,
            summaryZh = "备份应用数据 $packageName",
        )
        return gate to if (res.ok && tarFile.exists()) tarFile else null
    }

    suspend fun readDiagnostics(): RootCommandResult = RootShellManager.exec(
        command = "echo '=== BATTERY ==='; dumpsys battery | head -n 25; echo '=== THERMAL ==='; dumpsys thermalservice 2>/dev/null | head -n 25; echo '=== TOP ==='; top -b -n 1 | head -n 15",
        timeoutSeconds = 10,
    )

    suspend fun readSystemLogs(lines: Int = 120): RootCommandResult = RootShellManager.exec(
        command = "logcat -d -t ${lines.coerceIn(20, 500)} -v brief",
        timeoutSeconds = 10,
    )
}
