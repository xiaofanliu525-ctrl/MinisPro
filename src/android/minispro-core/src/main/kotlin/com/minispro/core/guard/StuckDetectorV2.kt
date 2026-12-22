package com.minispro.core.guard

import java.security.MessageDigest

/**
 * Enhanced stuck/loop detector combining OpenMinis's ToolLoopDetector with
 * OpenHands SDK patterns:
 * - Output noise normalization (timestamps, UUIDs, PIDs, hex pointers)
 * - Alternating ping-pong cycle detection (`A -> B -> A -> B`, >= 6 hops)
 * - Repeated agent monologue without progress (`>= 3`)
 * - Context condensation loop guard (`overflow -> compact -> overflow`, >= 2)
 * - Tuned mobile defaults (warn 5 / critical 10 / circuit 15) configurable per model tier
 */
class StuckDetectorV2(
    val warningThreshold: Int = 5,
    val criticalThreshold: Int = 10,
    val circuitBreakerThreshold: Int = 15,
    val pingPongCycleThreshold: Int = 6,
    val monologueThreshold: Int = 3,
    val condensationLoopThreshold: Int = 2,
    val historyCap: Int = 40,
) {
    enum class Severity { NONE, WARNING, CRITICAL }

    data class Detection(
        val severity: Severity,
        val strategy: String = "none",
        val message: String? = null,
    ) {
        companion object {
            val NONE = Detection(Severity.NONE)
        }
    }

    private data class CallSig(
        val toolName: String,
        val argsHash: String,
        val resultHash: String,
    )

    private val lock = Any()
    private val calls = ArrayDeque<CallSig>()
    private var monologueStreak = 0
    private var condensationStreak = 0

    fun reset() = synchronized(lock) {
        calls.clear()
        monologueStreak = 0
        condensationStreak = 0
    }

    fun recordToolCall(toolName: String, canonicalArgs: String, rawOutput: String): Detection = synchronized(lock) {
        monologueStreak = 0
        condensationStreak = 0
        val argsHash = sha256("$toolName|$canonicalArgs")
        val normalizedOut = normalizeVolatileNoise(rawOutput)
        val resultHash = sha256(normalizedOut)
        calls.addLast(CallSig(toolName, argsHash, resultHash))
        while (calls.size > historyCap) calls.removeFirst()

        // 1. Exact no-progress streak (same tool, same args, normalized identical output)
        val noProgress = countNoProgress(toolName, argsHash, resultHash)
        if (noProgress >= circuitBreakerThreshold) {
            return@synchronized Detection(
                Severity.CRITICAL,
                "global_circuit_breaker",
                "[卡死熔断] 工具 $toolName 连续 $noProgress 次无进展（输出归一化后完全相同），已阻止继续重试。",
            )
        }
        if (noProgress >= criticalThreshold) {
            return@synchronized Detection(
                Severity.CRITICAL,
                "repeated_no_progress",
                "[严重循环] 工具 $toolName 连续 $noProgress 次无实质进展，请停止重试并换一种方法或向用户汇报。",
            )
        }

        // 2. Alternating ping-pong pattern: A -> B -> A -> B ...
        val pingPongLen = countPingPongFromTail()
        if (pingPongLen >= pingPongCycleThreshold) {
            return@synchronized Detection(
                Severity.CRITICAL,
                "alternating_ping_pong",
                "[交替死循环] 检测到两个无进展动作来回交替 $pingPongLen 次，已暂停以避免浪费 token。",
            )
        }

        // 3. Soft warning
        if (noProgress >= warningThreshold) {
            return@synchronized Detection(
                Severity.WARNING,
                "generic_repeat",
                "[循环提醒] 工具 $toolName 相同参数已重复 $noProgress 次且结果无明显变化，建议换个思路。",
            )
        }
        Detection.NONE
    }

    /** Records an assistant reply that produced no tool call and did not complete the task. */
    fun recordMonologueStep(): Detection = synchronized(lock) {
        monologueStreak++
        if (monologueStreak >= monologueThreshold) {
            Detection(
                Severity.CRITICAL,
                "agent_monologue",
                "[空转独白] 已连续 $monologueStreak 轮只输出文本不执行操作，已强制终止本轮以防空烧 token。",
            )
        } else {
            Detection.NONE
        }
    }

    /** Records an overflow -> compact -> overflow cycle. */
    fun recordCondensationOverflow(): Detection = synchronized(lock) {
        condensationStreak++
        if (condensationStreak >= condensationLoopThreshold) {
            Detection(
                Severity.CRITICAL,
                "condensation_loop",
                "[压缩死循环] 上下文连续 $condensationStreak 次压缩后依然超限，已停止重试；请切换更大窗口模型或开新会话。",
            )
        } else {
            Detection.NONE
        }
    }

    fun clearCondensationStreak() = synchronized(lock) {
        condensationStreak = 0
    }

    private fun countNoProgress(toolName: String, argsHash: String, resultHash: String): Int {
        var count = 0
        for (rec in calls.reversed()) {
            if (rec.toolName == toolName && rec.argsHash == argsHash && rec.resultHash == resultHash) {
                count++
            } else if (rec.toolName == toolName && rec.argsHash == argsHash) {
                break
            }
        }
        return count
    }

    private fun countPingPongFromTail(): Int {
        if (calls.size < 4) return 0
        val list = calls.toList()
        val a = list[list.size - 2]
        val b = list[list.size - 1]
        if (a == b) return 0
        var matched = 0
        var idx = list.size - 1
        var expectB = true
        while (idx >= 0) {
            val expected = if (expectB) b else a
            if (list[idx] == expected) {
                matched++
                expectB = !expectB
                idx--
            } else {
                break
            }
        }
        return matched
    }

    companion object {
        private val ISO_TS = Regex("""\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}(?:\.\d+)?Z?""")
        private val UUID_RE = Regex("""[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""", RegexOption.IGNORE_CASE)
        private val HEX_ADDR = Regex("""0x[0-9a-f]{6,}""", RegexOption.IGNORE_CASE)
        private val PID_TIME = Regex("""\b(pid|elapsed|time|ts)[=:]\s*\d+(?:\.\d+)?(?:ms|s)?""", RegexOption.IGNORE_CASE)

        fun normalizeVolatileNoise(text: String): String = text
            .replace(ISO_TS, "<TS>")
            .replace(UUID_RE, "<UUID>")
            .replace(HEX_ADDR, "<ADDR>")
            .replace(PID_TIME, "$1=<N>")
            .trim()

        private fun sha256(s: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
            return bytes.take(12).joinToString("") { "%02x".format(it) }
        }
    }
}
