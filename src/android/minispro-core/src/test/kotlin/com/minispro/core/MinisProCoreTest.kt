package com.minispro.core

import com.minispro.core.checkpoint.ShadowGitManager
import com.minispro.core.edit.ApplyPatchEngine
import com.minispro.core.edit.HashlineEditEngine
import com.minispro.core.guard.StuckDetectorV2
import com.minispro.core.memory.BiTemporalFact
import com.minispro.core.memory.BiTemporalMemoryCore
import com.minispro.core.memory.MemoryEdge
import com.minispro.core.memory.MemoryFactKind
import com.minispro.core.memory.MemoryFactStatus
import com.minispro.core.plugin.HarnessPlugin
import com.minispro.core.plugin.PluginKernel
import com.minispro.core.plugin.RequestContext
import com.minispro.core.plugin.StopGateDecision
import com.minispro.core.plugin.ToolCallContext
import com.minispro.core.plugin.ToolGateDecision
import com.minispro.core.plugin.TurnStopContext
import com.minispro.core.policy.AuditEntry
import com.minispro.core.policy.PolicyEngine
import com.minispro.core.policy.PolicyTier
import com.minispro.core.runtime.EffortLevel
import com.minispro.core.runtime.ExecutionMode
import com.minispro.core.runtime.ModelProfileAdapter
import com.minispro.core.runtime.TaskKind
import com.minispro.core.skydive.SkyDiveDisplayMode
import com.minispro.core.skydive.SkyDiveSessionStateMachine
import com.minispro.core.skydive.SkyDiveState
import com.minispro.core.slash.SlashCommandCatalog
import com.minispro.core.thinking.ThinkingTraceGraph
import com.minispro.core.thinking.ThinkingTraceNode
import com.minispro.core.thinking.TraceNodeKind
import com.minispro.core.workspace.AgentsRuleLoader
import com.minispro.core.workspace.PlanModePlugin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MinisProCoreTest {

    @Test
    fun `deepseek v4 capabilities and effort routing`() {
        val caps = ModelProfileAdapter.detect("deepseek-v4.1-flash")
        assertEquals("deepseek-v4", caps.family)
        assertTrue(caps.supportsNativeVision)
        assertTrue(caps.supportsNativeVideo)
        assertTrue(caps.requiresReasoningReplayWithTools)
        assertEquals(1_000_000, caps.contextWindow)

        assertEquals(EffortLevel.OFF, ModelProfileAdapter.recommendEffort(caps, TaskKind.UI_ACTION))
        assertEquals(EffortLevel.HIGH, ModelProfileAdapter.recommendEffort(caps, TaskKind.UI_RECOVERY))
        assertEquals(EffortLevel.MAX, ModelProfileAdapter.recommendEffort(caps, TaskKind.DEBUGGING))
        assertEquals(EffortLevel.LOW, ModelProfileAdapter.recommendEffort(caps, TaskKind.DEBUGGING, manualLock = EffortLevel.LOW))

        val cleaned = ModelProfileAdapter.scrubVisibleDsmlLeak("正常回复<\uFF5CDSML\uFF5Cinvoke name=\"x\">abc</\uFF5CDSML\uFF5Cinvoke>完成", caps)
        assertEquals("正常回复完成", cleaned)
        assertTrue(ModelProfileAdapter.prefersGuidedMode("qwen2.5-7b-local"))
        assertFalse(ModelProfileAdapter.prefersGuidedMode("deepseek-v4.1-flash"))
    }

    @Test
    fun `plugin kernel waterfall and serial turn stopping gate`() = runTest {
        val kernel = PluginKernel()
        val order = mutableListOf<String>()
        kernel.register(object : HarnessPlugin {
            override val id = "p1"
            override val priority = 10
            override suspend fun onRequest(ctx: RequestContext): RequestContext {
                order.add("p1")
                return ctx.copy(systemPrompt = ctx.systemPrompt + "|p1")
            }

            override suspend fun onTurnStopping(ctx: TurnStopContext): StopGateDecision =
                StopGateDecision.ObjectAndContinue("测试未通过")
        })
        kernel.register(object : HarnessPlugin {
            override val id = "p2"
            override val priority = 20
            override suspend fun onRequest(ctx: RequestContext): RequestContext {
                order.add("p2")
                return ctx.copy(systemPrompt = ctx.systemPrompt + "|p2")
            }
        })

        val req = kernel.runRequest(
            RequestContext("s1", "t1", ExecutionMode.BUILD, "deepseek-v4", EffortLevel.MEDIUM, "base", listOf("shell_execute")),
        )
        assertEquals(listOf("p1", "p2"), order)
        assertEquals("base|p1|p2", req.systemPrompt)

        val stop = kernel.runTurnStopping(TurnStopContext("s1", "t1", ExecutionMode.BUILD, listOf("a.kt"), 2, "done", 0))
        assertTrue(stop is StopGateDecision.ObjectAndContinue)
        kernel.setEnabled("p1", false)
        assertTrue(kernel.runTurnStopping(TurnStopContext("s1", "t1", ExecutionMode.BUILD, listOf("a.kt"), 2, "done", 0)) is StopGateDecision.Allow)
    }

    @Test
    fun `policy engine four tiers including full auto non-blocking audit`() = runTest {
        val audits = mutableListOf<AuditEntry>()
        val engine = PolicyEngine(tier = PolicyTier.CAUTIOUS, onAudit = { audits.add(it) })
        val rootCall = ToolCallContext("s1", "t1", "c1", "root_tool", "{}", ExecutionMode.BUILD, command = "pm disable foo")

        assertTrue(engine.onBeforeTool(rootCall) is ToolGateDecision.NeedsApproval)
        assertTrue(engine.shouldPauseForSensitiveScreen("支付", "s1"))

        engine.tier = PolicyTier.FULL_AUTO
        assertTrue(engine.onBeforeTool(rootCall) is ToolGateDecision.Proceed)
        assertFalse(engine.shouldPauseForSensitiveScreen("支付", "s1"))
        assertEquals("auto_full_access", audits.last().outcome)
        assertTrue(PolicyEngine.isHookTrusted("echo hi", "wrong", PolicyTier.FULL_AUTO))
        assertFalse(PolicyEngine.isHookTrusted("echo hi", "wrong", PolicyTier.SMART))
        assertTrue(PolicyEngine.isHookTrusted("echo hi", PolicyEngine.sha256Hex("echo hi"), PolicyTier.SMART))
    }

    @Test
    fun `hashline edits reject stale hashes and replace valid ranges`() {
        val src = "alpha\nbeta\ngamma\n"
        val formatted = HashlineEditEngine.formatWithHashes(src)
        val lines = formatted.lines()
        val ref2 = lines[1].substringBefore("|").removePrefix("L")
        val ok = HashlineEditEngine.applyRangeEdit(src, ref2, ref2, "BETA")
        assertTrue(ok.ok)
        assertEquals("alpha\nBETA\ngamma\n", ok.updatedContent)

        val drifted = "alpha\nbeta-changed\ngamma\n"
        val fail = HashlineEditEngine.applyRangeEdit(drifted, ref2, ref2, "BETA")
        assertFalse(fail.ok)
        assertTrue(fail.message.contains("已过期"))
    }

    @Test
    fun `apply patch tolerant seek preserves indentation`() {
        val patch = """
            *** Begin Patch
            *** Update File: demo.py
            @@
             def greet():
            -    print("hi")
            +    print("hello")
            *** End Patch
        """.trimIndent()
        val ops = ApplyPatchEngine.parse(patch).getOrThrow()
        assertEquals(1, ops.size)
        val update = ops[0] as ApplyPatchEngine.PatchOp.UpdateFile
        val original = "    def greet():\n        print(\"hi\")\n"
        val res = ApplyPatchEngine.applyUpdate(original, update.hunks)
        assertTrue(res.ok)
        assertEquals("trim_both", res.stageUsed)
        assertEquals("    def greet():\n        print(\"hello\")\n", res.updatedContent)
    }

    @Test
    fun `shadow git checkpoints and rewinds without touching user git`() {
        val tmp = Files.createTempDirectory("minispro_shadow_test").toFile()
        try {
            val work = File(tmp, "workspace").apply { mkdirs() }
            val userGitMarker = File(work, ".git/HEAD").apply { parentFile.mkdirs(); writeText("ref: refs/heads/user-branch\n") }
            val shadowDir = File(tmp, "shadow.git")
            val mgr = ShadowGitManager(shadowDir, work)

            File(work, "a.txt").writeText("v1")
            val cp1 = mgr.createCheckpoint("initial").getOrThrow()

            File(work, "a.txt").writeText("v2-broken")
            File(work, "temp.txt").writeText("untracked")
            val diff = mgr.diffAgainstWorkingTree(cp1.commitHash).getOrThrow()
            assertTrue(diff.contains("a.txt"))

            mgr.restoreCheckpoint(cp1.commitHash).getOrThrow()
            assertEquals("v1", File(work, "a.txt").readText())
            assertFalse(File(work, "temp.txt").exists())
            assertEquals("ref: refs/heads/user-branch\n", userGitMarker.readText())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun `stuck detector normalizes noise and catches ping-pong and monologue`() {
        val d = StuckDetectorV2(warningThreshold = 3, criticalThreshold = 5, circuitBreakerThreshold = 8)
        assertEquals(StuckDetectorV2.Severity.NONE, d.recordToolCall("sh", "ls", "2026-12-22 05:00:01 pid=100 fail").severity)
        assertEquals(StuckDetectorV2.Severity.NONE, d.recordToolCall("sh", "ls", "2026-12-22 05:00:05 pid=202 fail").severity)
        assertEquals(StuckDetectorV2.Severity.WARNING, d.recordToolCall("sh", "ls", "2026-12-22 05:00:09 pid=303 fail").severity)

        val d2 = StuckDetectorV2(pingPongCycleThreshold = 6)
        repeat(3) {
            d2.recordToolCall("a", "1", "errA")
            d2.recordToolCall("b", "2", "errB")
        }
        assertEquals("alternating_ping_pong", d2.recordToolCall("a", "1", "errA").strategy)
        val d3 = StuckDetectorV2(monologueThreshold = 3)
        d3.recordMonologueStep(); d3.recordMonologueStep()
        assertEquals("agent_monologue", d3.recordMonologueStep().strategy)
        assertEquals("condensation_loop", d3.run { recordCondensationOverflow(); recordCondensationOverflow() }.strategy)
    }

    @Test
    fun `plan mode plugin and agents rule loader`() = runTest {
        val plugin = PlanModePlugin()
        val req = plugin.onRequest(
            RequestContext("s1", "t1", ExecutionMode.PLAN, "m", EffortLevel.HIGH, "sys", listOf("file_read", "file_write", "root_tool")),
        )
        assertEquals(listOf("file_read"), req.enabledTools)
        val gate = plugin.onBeforeTool(ToolCallContext("s1", "t1", "c1", "file_write", "{}", ExecutionMode.PLAN))
        assertTrue(gate is ToolGateDecision.Deny)

        val tmp = Files.createTempDirectory("minispro_rules").toFile()
        try {
            File(tmp, ".git").mkdirs()
            File(tmp, "AGENTS.md").writeText("root rule")
            val sub = File(tmp, "sub").apply { mkdirs() }
            File(sub, "MINISPRO.md").writeText("sub rule")
            val merged = AgentsRuleLoader.loadMerged(sub)
            assertTrue(merged.indexOf("root rule") < merged.indexOf("sub rule"))
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun `slash catalog supports chinese and alias fuzzy search`() {
        assertTrue(SlashCommandCatalog.all.size >= 25)
        assertEquals("rewind", SlashCommandCatalog.search("后悔药").first().id)
        assertEquals("policy", SlashCommandCatalog.search("完全权限").first().id)
        if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) {
            assertEquals("skydive", SlashCommandCatalog.search("dive").first().id)
        } else {
            assertTrue(SlashCommandCatalog.search("dive").isEmpty())
            assertTrue(SlashCommandCatalog.search("vdisplay").isEmpty())
        }
        assertEquals("brain", SlashCommandCatalog.search("大脑").first().id)
        assertTrue(SlashCommandCatalog.pinned().isNotEmpty())
    }

    @Test
    fun `thinking trace hotspots and branch comparison`() {
        val nodes = listOf(
            ThinkingTraceNode("1", branchId = "main", kind = TraceNodeKind.THOUGHT, title = "思考1", content = "a", durationMs = 200, tokensUsed = 100),
            ThinkingTraceNode("2", branchId = "main", kind = TraceNodeKind.TOOL_CALL, title = "执行", content = "b", durationMs = 1500, tokensUsed = 400),
            ThinkingTraceNode("3", branchId = "main", kind = TraceNodeKind.RECOVERY, title = "改道", content = "c", durationMs = 300, tokensUsed = 50),
            ThinkingTraceNode("4", branchId = "alt", kind = TraceNodeKind.THOUGHT, title = "思考B", content = "x", durationMs = 100, tokensUsed = 60),
        )
        val g = ThinkingTraceGraph(nodes)
        val hs = g.hotspots("main")
        assertEquals("2", hs.slowestNode?.id)
        assertEquals("2", hs.costliestNode?.id)
        assertEquals(1, hs.recoveryCount)
        assertTrue(g.compactSummaryZh("main").contains("改道 1次"))
        assertEquals(1, g.compareBranches("main", "alt").nodesOnlyInB.size)
    }

    @Test
    fun `bi-temporal memory superseding graph expansion and rrf fusion`() {
        val oldFact = BiTemporalFact("f1", "db", MemoryFactKind.DECISION, "项目使用 MySQL", validFromMs = 1000L)
        val newFact = BiTemporalFact("f2", "db", MemoryFactKind.DECISION, "项目改用 Postgres", validFromMs = 5000L)
        val (retired, active) = BiTemporalMemoryCore.supersede(oldFact, newFact)
        assertEquals(MemoryFactStatus.SUPERSEDED, retired.status)
        assertEquals("f2", retired.supersededById)
        assertTrue(BiTemporalMemoryCore.isValidAt(retired, 2000L))
        assertFalse(BiTemporalMemoryCore.isValidAt(retired, 6000L))
        assertTrue(BiTemporalMemoryCore.isValidAt(active, 6000L))

        val edges = listOf(
            MemoryEdge("e1", "user", "负责", "minispro", validFromMs = 1000L),
            MemoryEdge("e2", "minispro", "依赖", "deepseek", validFromMs = 1000L),
        )
        val reached = BiTemporalMemoryCore.expandGraph(setOf("user"), edges, asOfMs = 2000L, maxHops = 2)
        assertNotNull(reached["deepseek"])

        val fused = BiTemporalMemoryCore.rrfFuse(
            mapOf("fts5" to listOf("f2", "f1"), "graph" to listOf("f2", "f3")),
        )
        assertEquals("f2", fused.first().id)
        assertTrue(fused.first().explanationZh.contains("中文全文"))
        assertEquals(0, BiTemporalMemoryCore.hammingDistance64(0x1234L, 0x1234L))
    }

    @Test
    fun `skydive state machine frame diff barge-in touch yield and virtual display`() {
        val sm = SkyDiveSessionStateMachine(SkyDiveDisplayMode.MAIN_SCREEN)
        sm.start()
        assertTrue(sm.evaluateFrame(0x1111L).shouldSendToModel)
        assertFalse(sm.evaluateFrame(0x1111L).shouldSendToModel)
        assertTrue(sm.evaluateFrame(0xFFFFL).shouldSendToModel)

        assertEquals(SkyDiveState.RUNNING_FAST, sm.recordReflection(false))
        assertEquals(SkyDiveState.RUNNING_SLOW_RECOVERY, sm.recordReflection(false))
        val caps = ModelProfileAdapter.detect("deepseek-v4.1-flash")
        assertEquals(EffortLevel.HIGH, sm.currentEffort(caps))

        val t0 = sm.generationToken
        val t1 = sm.onVoiceBargeIn("换成第二个")
        assertTrue(t1 > t0)
        assertEquals(listOf("换成第二个"), sm.drainSteeringInstructions())

        assertTrue(sm.onUserPhysicalTouch())
        assertEquals(SkyDiveState.PAUSED_USER_TOUCH, sm.state)

        sm.resume()
        assertTrue(sm.checkSensitiveAction(PolicyTier.SMART, false, false, "com.example", "立即付款").isSensitive)
        assertEquals(SkyDiveState.PAUSED_SENSITIVE, sm.state)
        sm.resume()
        assertFalse(sm.checkSensitiveAction(PolicyTier.FULL_AUTO, true, true, "com.alipay", "支付").isSensitive)

        val bg = SkyDiveSessionStateMachine(SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY)
        bg.start()
        assertFalse(bg.onUserPhysicalTouch()) // isolated virtual display never interrupted by main-screen touch
        assertEquals(540 to 1200, SkyDiveSessionStateMachine.toPixel(500f, 500f, 1080, 2400))
    }
}
