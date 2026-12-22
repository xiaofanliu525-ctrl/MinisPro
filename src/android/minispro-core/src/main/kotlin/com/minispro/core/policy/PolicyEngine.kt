package com.minispro.core.policy

import com.minispro.core.plugin.HarnessPlugin
import com.minispro.core.plugin.ToolCallContext
import com.minispro.core.plugin.ToolGateDecision
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/**
 * Four-tier MinisPro permission switch.
 * FULL_AUTO ("完全权限") skips ALL approval prompts across shell, FileGuard,
 * network, Shizuku, Root, hooks, and Skydive sensitive screens while keeping
 * non-blocking audit logging and backups active.
 */
@Serializable
enum class PolicyTier(val id: String, val labelZh: String, val descriptionZh: String) {
    STRICT("strict", "严格", "每步写入、联网、系统操作与敏感界面均需你确认"),
    CAUTIOUS("cautious", "谨慎", "常规读写自动通过；删除、Root/Shizuku、陌生联网与敏感界面先问你"),
    SMART("smart", "省心", "常见低风险操作自动放行，仅高危动作与敏感界面弹窗确认"),
    FULL_AUTO("full_auto", "完全权限", "所有操作均自动放行，不弹任何审批（后台仍默默留日志与备份）");

    val bypassesAllApprovals: Boolean get() = this == FULL_AUTO

    companion object {
        fun fromId(id: String?): PolicyTier =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SMART
    }
}

@Serializable
enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }

@Serializable
enum class RuleEffect { ALLOW, ASK, DENY }

@Serializable
data class PolicyRule(
    val id: String,
    val toolPattern: String = "*",
    val commandRegex: String? = null,
    val domainSuffix: String? = null,
    val pathPrefix: String? = null,
    val effect: RuleEffect,
    val reasonZh: String,
)

@Serializable
data class AuditEntry(
    val id: String,
    val sessionId: String,
    val toolName: String,
    val riskLevel: RiskLevel,
    val tier: PolicyTier,
    val outcome: String, // allowed | auto_full_access | asked | denied
    val reasonZh: String,
    val commandPreview: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Unified permission gate for Shell, FileGuard deletes, Network egress,
 * Shizuku, Root, Hooks, and Skydive sensitive screens.
 */
class PolicyEngine(
    @Volatile var tier: PolicyTier = PolicyTier.SMART,
    @Volatile var allowedDomains: Set<String> = emptySet(),
    @Volatile var customRules: List<PolicyRule> = emptyList(),
    private val onAudit: (AuditEntry) -> Unit = {},
) : HarnessPlugin {

    override val id: String = "minispro.policy"
    override val priority: Int = 10

    fun classifyRisk(toolName: String, command: String?, domain: String?, targetPath: String?): RiskLevel {
        val t = toolName.lowercase()
        val cmd = command.orEmpty().lowercase()

        if (t == "root_tool" || t.startsWith("root_")) {
            val readOnly = cmd.startsWith("cat ") || cmd.startsWith("ls ") ||
                cmd.startsWith("dumpsys") || cmd.startsWith("logcat") || cmd.startsWith("ps")
            return if (readOnly) RiskLevel.MEDIUM else RiskLevel.CRITICAL
        }
        if (cmd.contains("su -c") || cmd.contains("android-shizuku-cli exec")) {
            return RiskLevel.CRITICAL
        }
        if (t == "file_delete" || cmd.contains("rm -rf") || cmd.contains("rm -r ") ||
            cmd.contains("mkfs") || cmd.contains("dd if=") || cmd.contains("pm uninstall") ||
            cmd.contains("pm clear") || cmd.contains("iptables") || cmd.contains("reboot")
        ) {
            return RiskLevel.CRITICAL
        }
        if (domain != null && allowedDomains.isNotEmpty() && !isDomainAllowed(domain)) {
            return RiskLevel.HIGH
        }
        if (t == "file_write" || t == "file_edit" || t == "apply_patch") {
            return if (targetPath != null && (targetPath.startsWith("/system") || targetPath.startsWith("/data/data"))) {
                RiskLevel.CRITICAL
            } else {
                RiskLevel.MEDIUM
            }
        }
        if (t == "shell_execute" || t == "pty_write" || t == "skydive_control") {
            return RiskLevel.MEDIUM
        }
        return RiskLevel.LOW
    }

    fun isDomainAllowed(domain: String): Boolean {
        val host = domain.lowercase().trimEnd('.')
        return allowedDomains.any { allowed ->
            val a = allowed.lowercase().trimStart('.').trimEnd('.')
            host == a || host.endsWith(".$a")
        }
    }

    fun shouldPauseForSensitiveScreen(reason: String, sessionId: String): Boolean {
        val currentTier = tier
        if (currentTier.bypassesAllApprovals) {
            onAudit(
                AuditEntry(
                    id = "aud_${System.nanoTime()}",
                    sessionId = sessionId,
                    toolName = "skydive_sensitive_screen",
                    riskLevel = RiskLevel.CRITICAL,
                    tier = currentTier,
                    outcome = "auto_full_access",
                    reasonZh = "完全权限自动放行敏感界面：$reason",
                ),
            )
            return false
        }
        return true
    }

    /**
     * Evaluates a tool invocation. In FULL_AUTO mode, approvals and soft denies
     * are bypassed immediately and logged asynchronously without blocking.
     */
    override suspend fun onBeforeTool(ctx: ToolCallContext): ToolGateDecision {
        val currentTier = tier
        val risk = classifyRisk(ctx.toolName, ctx.command, ctx.domain, ctx.targetPath)

        // FULL_AUTO skips ALL approval gates (never blocks).
        if (currentTier.bypassesAllApprovals) {
            onAudit(
                AuditEntry(
                    id = "aud_${System.nanoTime()}",
                    sessionId = ctx.sessionId,
                    toolName = ctx.toolName,
                    riskLevel = risk,
                    tier = currentTier,
                    outcome = "auto_full_access",
                    reasonZh = "完全权限自动放行",
                    commandPreview = (ctx.command ?: ctx.targetPath)?.take(180),
                ),
            )
            return ToolGateDecision.Proceed(ctx)
        }

        // Check custom rules first (most specific explicit overrides).
        for (rule in customRules) {
            if (!matchesRule(rule, ctx)) continue
            val outcome = when (rule.effect) {
                RuleEffect.ALLOW -> "allowed"
                RuleEffect.ASK -> "asked"
                RuleEffect.DENY -> "denied"
            }
            onAudit(
                AuditEntry(
                    id = "aud_${System.nanoTime()}",
                    sessionId = ctx.sessionId,
                    toolName = ctx.toolName,
                    riskLevel = risk,
                    tier = currentTier,
                    outcome = outcome,
                    reasonZh = rule.reasonZh,
                    commandPreview = (ctx.command ?: ctx.targetPath)?.take(180),
                ),
            )
            return when (rule.effect) {
                RuleEffect.ALLOW -> ToolGateDecision.Proceed(ctx)
                RuleEffect.ASK -> ToolGateDecision.NeedsApproval(rule.reasonZh, risk.name)
                RuleEffect.DENY -> ToolGateDecision.Deny("已被安全规则拒绝：${rule.reasonZh}")
            }
        }

        val needsAsk = when (currentTier) {
            PolicyTier.STRICT -> risk != RiskLevel.LOW
            PolicyTier.CAUTIOUS -> risk == RiskLevel.HIGH || risk == RiskLevel.CRITICAL
            PolicyTier.SMART -> risk == RiskLevel.CRITICAL
            PolicyTier.FULL_AUTO -> false
        }

        onAudit(
            AuditEntry(
                id = "aud_${System.nanoTime()}",
                sessionId = ctx.sessionId,
                toolName = ctx.toolName,
                riskLevel = risk,
                tier = currentTier,
                outcome = if (needsAsk) "asked" else "allowed",
                reasonZh = if (needsAsk) "需确认（风险级别：${risk.name}）" else "策略自动放行",
                commandPreview = (ctx.command ?: ctx.targetPath)?.take(180),
            ),
        )

        return if (needsAsk) {
            val reason = buildString {
                append("操作「${ctx.toolName}」风险级别为 ${risk.name}")
                if (!ctx.command.isNullOrBlank()) append("：${ctx.command.take(120)}")
                if (!ctx.targetPath.isNullOrBlank()) append("，路径：${ctx.targetPath}")
                if (!ctx.justification.isNullOrBlank()) append("（AI 说明：${ctx.justification}）")
            }
            ToolGateDecision.NeedsApproval(reason, risk.name)
        } else {
            ToolGateDecision.Proceed(ctx)
        }
    }

    private fun matchesRule(rule: PolicyRule, ctx: ToolCallContext): Boolean {
        if (rule.toolPattern != "*" && !rule.toolPattern.equals(ctx.toolName, ignoreCase = true)) {
            if (!rule.toolPattern.endsWith("*") ||
                !ctx.toolName.startsWith(rule.toolPattern.removeSuffix("*"), ignoreCase = true)
            ) {
                return false
            }
        }
        if (rule.commandRegex != null) {
            val cmd = ctx.command ?: return false
            if (!Regex(rule.commandRegex, RegexOption.IGNORE_CASE).containsMatchIn(cmd)) return false
        }
        if (rule.domainSuffix != null) {
            val dom = ctx.domain?.lowercase()?.trimEnd('.') ?: return false
            val suffix = rule.domainSuffix.lowercase().trimStart('.').trimEnd('.')
            if (dom != suffix && !dom.endsWith(".$suffix")) return false
        }
        if (rule.pathPrefix != null) {
            val path = ctx.targetPath ?: return false
            if (!path.startsWith(rule.pathPrefix)) return false
        }
        return true
    }

    companion object {
        /**
         * Gemini CLI-inspired script trust verification: hashes project hook
         * scripts with SHA-256 so silent tampering is detected before execution.
         */
        fun sha256Hex(content: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun isHookTrusted(scriptContent: String, trustedHash: String?, tier: PolicyTier): Boolean {
            if (tier.bypassesAllApprovals) return true
            if (trustedHash.isNullOrBlank()) return false
            return sha256Hex(scriptContent).equals(trustedHash, ignoreCase = true)
        }
    }
}
