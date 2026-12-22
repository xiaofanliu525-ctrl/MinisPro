package com.openminis.app.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.minispro.core.edit.ApplyPatchEngine
import com.minispro.core.edit.HashlineEditEngine
import com.minispro.core.plugin.ToolCallContext
import com.minispro.core.plugin.ToolGateDecision
import com.minispro.core.policy.PolicyTier
import com.minispro.core.runtime.ExecutionMode
import com.minispro.core.skydive.SkyDiveDisplayMode
import com.minispro.core.thinking.TraceNodeKind
import com.openminis.app.pro.ProHarnessHub
import com.openminis.app.root.RootShellManager
import com.openminis.app.sandbox.PRootKernel
import com.openminis.app.skydive.SkyDiveRuntime
import com.openminis.app.skydive.SkyDiveStartFailure
import com.openminis.app.tools.ToolExecutionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * Clean bridge between the legacy `ChatViewModel.kt` and MinisPro's decoupled
 * `:minispro-core`, Root, Experience, Memory v2, Thinking Trace, and Skydive engines.
 */
object ProHarnessBridge {

    enum class UtilitySheet {
        NONE,
        ROOT_TOOLBOX,
        FREEZE_APP,
        AUDIT_HOOKS,
        STEPS,
        ARTIFACTS,
        DIFF,
        REWIND,
    }

    @Volatile private var skyDive: SkyDiveRuntime? = null
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _showSlashSheet = MutableStateFlow(false)
    val showSlashSheet: StateFlow<Boolean> = _showSlashSheet.asStateFlow()

    private val _showMemoryHub = MutableStateFlow(false)
    val showMemoryHub: StateFlow<Boolean> = _showMemoryHub.asStateFlow()

    private val _showBrainXRay = MutableStateFlow(false)
    val showBrainXRay: StateFlow<Boolean> = _showBrainXRay.asStateFlow()

    private val _activeUtilitySheet = MutableStateFlow(UtilitySheet.NONE)
    val activeUtilitySheet: StateFlow<UtilitySheet> = _activeUtilitySheet.asStateFlow()

    private val _skydiveIssue = MutableStateFlow<SkyDiveStartFailure?>(null)
    val skydiveIssue: StateFlow<SkyDiveStartFailure?> = _skydiveIssue.asStateFlow()

    private val _navEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val navEvents: SharedFlow<String> = _navEvents.asSharedFlow()

    fun openSlashSheet() { _showSlashSheet.value = true }
    fun closeSlashSheet() { _showSlashSheet.value = false }
    fun openMemoryHub() { _showMemoryHub.value = true }
    fun closeMemoryHub() { _showMemoryHub.value = false }
    fun openBrainXRay() { _showBrainXRay.value = true }
    fun closeBrainXRay() { _showBrainXRay.value = false }
    fun closeUtilitySheet() { _activeUtilitySheet.value = UtilitySheet.NONE }
    fun dismissSkydiveIssue() { _skydiveIssue.value = null }

    fun skydive(context: Context): SkyDiveRuntime {
        val existing = skyDive
        if (existing != null) return existing
        return synchronized(this) {
            skyDive ?: SkyDiveRuntime(context.applicationContext, ProHarnessHub.get(context)).also { skyDive = it }
        }
    }

    private fun toast(context: Context, message: String) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Handles MinisPro's extended slash commands with genuine actions, dedicated
     * Glass sheets, real navigation routes, and immediate Chinese feedback.
     */
    fun handleSlashCommand(id: String, context: Context, sessionId: String): Boolean {
        val hub = ProHarnessHub.get(context)
        return when (id) {
            "brain" -> { openBrainXRay(); true }
            "memory", "recall" -> { openMemoryHub(); true }
            "plan" -> {
                hub.setExecutionMode(ExecutionMode.PLAN)
                toast(context, "已切到「规划」模式（只读规划，零误改）")
                true
            }
            "build" -> {
                hub.setExecutionMode(ExecutionMode.BUILD)
                toast(context, "已切到「执行」模式（完整工具并自动留备份）")
                true
            }
            "auto" -> {
                hub.setExecutionMode(ExecutionMode.AUTONOMOUS)
                toast(context, "已切到「自治」模式（多步自动推进）")
                true
            }
            "policy" -> {
                val next = when (hub.policyTier.value) {
                    PolicyTier.STRICT -> PolicyTier.CAUTIOUS
                    PolicyTier.CAUTIOUS -> PolicyTier.SMART
                    PolicyTier.SMART -> PolicyTier.FULL_AUTO
                    PolicyTier.FULL_AUTO -> PolicyTier.STRICT
                }
                hub.setPolicyTier(next)
                com.openminis.app.fileguard.FileGuardWiring.refresh()
                toast(context, "安全档位已切换为「${next.labelZh}」")
                true
            }
            "consolidate" -> {
                toast(context, "正在整理本地记忆星图…")
                bridgeScope.launch {
                    val created = runCatching { hub.memoryV2.consolidateFromTranscripts(maxRows = 250) }.getOrDefault(0)
                    hub.traceStore.record(
                        sessionId,
                        TraceNodeKind.DECISION,
                        "本地记忆整理完成",
                        if (created > 0) "已从历史对话提炼 $created 条事实并更新记忆星图" else "已扫描历史对话，暂无新的可提炼条目",
                    )
                    mainHandler.post {
                        toast(
                            context,
                            if (created > 0) "已提炼 $created 条新记忆并更新星图" else "已整理完毕（可点星图右上角导入历史对话）",
                        )
                        openMemoryHub()
                    }
                }
                true
            }
            "branch" -> {
                val branchName = "branch-${System.currentTimeMillis() % 1000}"
                hub.traceStore.record(
                    sessionId,
                    TraceNodeKind.DECISION,
                    "创建思考分叉 $branchName",
                    "后续步骤可对比主线与分叉路线",
                    branchId = branchName,
                )
                toast(context, "已创建思考分叉 $branchName")
                openBrainXRay()
                true
            }
            "skydive" -> {
                if (!com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) {
                    toast(context, "Skydive 实时操控暂已下线，方案完善后恢复")
                    return true
                }
                val sd = skydive(context)
                bridgeScope.launch {
                    sd.start(SkyDiveDisplayMode.MAIN_SCREEN).fold(
                        onSuccess = { msg ->
                            hub.traceStore.record(sessionId, TraceNodeKind.DECISION, "启动 Skydive 实时操控", msg)
                            toast(context, msg)
                        },
                        onFailure = { err ->
                            val failure = err as? SkyDiveStartFailure
                                ?: SkyDiveStartFailure(
                                    com.openminis.app.skydive.SkyDiveIssue.A11Y_MISSING,
                                    err.message ?: "Skydive 启动失败",
                                )
                            hub.traceStore.record(sessionId, TraceNodeKind.RECOVERY, "Skydive 启动受阻", failure.messageZh, success = false)
                            _skydiveIssue.value = failure
                            toast(context, failure.messageZh)
                        },
                    )
                }
                true
            }
            "vdisplay" -> {
                if (!com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) {
                    toast(context, "后台副屏功能暂已下线，方案完善后恢复")
                    return true
                }
                val sd = skydive(context)
                bridgeScope.launch {
                    sd.start(SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY).fold(
                        onSuccess = { msg ->
                            hub.traceStore.record(sessionId, TraceNodeKind.DECISION, "启动后台隐藏副屏操控", msg)
                            toast(context, msg)
                        },
                        onFailure = { err ->
                            val failure = err as? SkyDiveStartFailure
                                ?: SkyDiveStartFailure(
                                    com.openminis.app.skydive.SkyDiveIssue.VIRTUAL_DISPLAY_FAILED,
                                    err.message ?: "后台副屏启动失败",
                                )
                            _skydiveIssue.value = failure
                            toast(context, failure.messageZh)
                        },
                    )
                }
                true
            }
            "stop" -> {
                bridgeScope.launch {
                    val activeSd = skyDive
                    if (activeSd != null) {
                        runCatching { activeSd.stop() }
                    }
                    hub.traceStore.record(sessionId, TraceNodeKind.DECISION, "急停任务", "已请求停止当前运行状态")
                    toast(
                        context,
                        if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) "已急停 Skydive 并收起悬浮胶囊" else "已发送停止信号",
                    )
                }
                true
            }
            "learn" -> {
                hub.experienceDistiller.createDraft(
                    sessionId = sessionId,
                    slug = "workflow-${System.currentTimeMillis() % 10000}",
                    titleZh = "待整理经验草稿",
                    whenToUseZh = "由 /learn 从当前会话手动生成，请补充适用场景与步骤",
                    steps = listOf("核对输入条件", "执行核心步骤", "验证结果"),
                    pitfalls = listOf("注意权限档位与目标环境"),
                )
                toast(context, "已生成经验草稿，请在「体检」右滑入库")
                openMemoryHub()
                true
            }
            "root" -> { _activeUtilitySheet.value = UtilitySheet.ROOT_TOOLBOX; true }
            "freeze" -> { _activeUtilitySheet.value = UtilitySheet.FREEZE_APP; true }
            "hooks" -> { _activeUtilitySheet.value = UtilitySheet.AUDIT_HOOKS; true }
            "steps" -> { _activeUtilitySheet.value = UtilitySheet.STEPS; true }
            "artifacts" -> { _activeUtilitySheet.value = UtilitySheet.ARTIFACTS; true }
            "diff" -> { _activeUtilitySheet.value = UtilitySheet.DIFF; true }
            "rewind" -> { _activeUtilitySheet.value = UtilitySheet.REWIND; true }
            "export" -> {
                bridgeScope.launch {
                    val exportDir = File(context.filesDir, "minispro/exports").apply { mkdirs() }
                    val out = File(exportDir, "trace_${sessionId.take(8)}_${System.currentTimeMillis()}.md")
                    val nodes = hub.traceStore.load(sessionId)
                    val facts = hub.memoryV2.listFacts(includeSuperseded = false).take(20)
                    val md = buildString {
                        append("# MinisPro 会话导出\n\n")
                        append("- 会话 ID: `$sessionId`\n")
                        append("- 思考轨迹节点: ${nodes.size}\n\n")
                        if (nodes.isNotEmpty()) {
                            append("## 思考轨迹\n\n")
                            nodes.forEach { n ->
                                append("### ${n.kind.labelZh} · ${n.title} (${n.durationMs}ms)\n${n.content}\n\n")
                            }
                        }
                        if (facts.isNotEmpty()) {
                            append("## 当前活跃记忆\n\n")
                            facts.forEach { f -> append("- ${f.content}\n") }
                        }
                    }
                    out.writeText(md, Charsets.UTF_8)
                    mainHandler.post {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("minispro_export", out.absolutePath))
                        Toast.makeText(context, "已导出并复制路径：${out.name}", Toast.LENGTH_LONG).show()
                    }
                }
                true
            }
            "terminal" -> {
                _navEvents.tryEmit(com.openminis.app.ui.navigation.Routes.terminal())
                true
            }
            "skills" -> {
                _navEvents.tryEmit(com.openminis.app.ui.navigation.Routes.SKILLS)
                true
            }
            "mcp" -> {
                _navEvents.tryEmit(com.openminis.app.ui.navigation.Routes.MCP)
                true
            }
            else -> false
        }
    }

    /** Takes a lightweight non-blocking workspace snapshot before patch/hashline mutations. */
    private fun snapshotBeforeEdit(context: Context, sessionId: String) {
        runCatching {
            val ws = PRootKernel.resolveSessionHostPath(sessionId, "/var/minis/workspace", context) ?: return
            if (!ws.isDirectory) return
            val safe = sessionId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val snapRoot = File(context.filesDir, "minispro/snapshots/$safe").apply { mkdirs() }
            // Keep at most 12 auto snapshots per session
            val existing = snapRoot.listFiles { f -> f.isDirectory }?.sortedByDescending { it.lastModified() }.orEmpty()
            existing.drop(11).forEach { it.deleteRecursively() }
            val dst = File(snapRoot, "auto_${System.currentTimeMillis()}").apply { mkdirs() }
            ws.walkTopDown().maxDepth(3).filter { it.isFile && it.length() <= 2_000_000 }.forEach { f ->
                val target = File(dst, f.relativeTo(ws).path)
                target.parentFile?.mkdirs()
                f.copyTo(target, overwrite = true)
            }
        }
    }

    /**
     * Executes MinisPro extension tools with PolicyEngine (including FULL_AUTO)
     * and structured ThinkingTrace recording. Returns null if [name] is not a
     * MinisPro tool.
     */
    suspend fun executeExtensionTool(
        name: String,
        argsJson: String,
        sessionId: String,
        toolId: String,
        context: Context,
    ): ToolExecutionResult? {
        val supported = buildSet {
            add("apply_patch")
            add("hashline_edit")
            add("root_tool")
            if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) add("skydive_control")
            add("memory_v2_query")
            add("experience_learn")
        }
        if (name !in supported) return null

        val hub = ProHarnessHub.get(context)
        val startMs = System.currentTimeMillis()
        val args = runCatching { JSONObject(argsJson) }.getOrDefault(JSONObject())
        val toolTitle = args.optString("tool_title", name).ifBlank { name }

        val gate = hub.kernel.runBeforeTool(
            ToolCallContext(
                sessionId = sessionId,
                turnId = toolId,
                callId = toolId,
                toolName = name,
                argsJson = argsJson,
                mode = hub.executionMode.value,
                targetPath = args.optString("path").ifBlank { null },
                command = args.optString("command").ifBlank { null },
                justification = args.optString("justification").ifBlank { null },
            ),
        )
        when (gate) {
            is ToolGateDecision.Deny -> return ToolExecutionResult("Error: ${gate.message}", false, toolTitle = toolTitle)
            is ToolGateDecision.NeedsApproval -> return ToolExecutionResult(
                "Error: 需要用户审批才能执行（${gate.reason}）。请向用户说明或在顶栏切换至「完全权限」。",
                false,
                toolTitle = toolTitle,
            )
            is ToolGateDecision.Proceed -> Unit
        }

        val result = when (name) {
            "hashline_edit" -> {
                val path = args.optString("path")
                val file = PRootKernel.resolveSessionHostPath(sessionId, path, context)
                    ?: return ToolExecutionResult("Error: 无法解析路径 $path", false, toolTitle = toolTitle)
                if (!file.isFile) return ToolExecutionResult("Error: 文件不存在 $path", false, toolTitle = toolTitle)
                snapshotBeforeEdit(context, sessionId)
                val res = HashlineEditEngine.applyRangeEdit(
                    file.readText(Charsets.UTF_8),
                    args.optString("start_ref"),
                    args.optString("end_ref"),
                    args.optString("replacement"),
                )
                if (res.ok && res.updatedContent != null) {
                    file.writeText(res.updatedContent!!, Charsets.UTF_8)
                    ToolExecutionResult(res.message, true, toolTitle = toolTitle)
                } else {
                    ToolExecutionResult("Error: ${res.message}", false, toolTitle = toolTitle)
                }
            }
            "apply_patch" -> {
                val patchText = args.optString("patch")
                val parsed = ApplyPatchEngine.parse(patchText)
                if (parsed.isFailure) {
                    ToolExecutionResult("Error: ${parsed.exceptionOrNull()?.message}", false, toolTitle = toolTitle)
                } else {
                    snapshotBeforeEdit(context, sessionId)
                    val ops = parsed.getOrThrow()
                    val log = mutableListOf<String>()
                    var allOk = true
                    for (op in ops) {
                        val host = PRootKernel.resolveSessionHostPath(sessionId, op.path, context)
                        if (host == null) { log.add("路径无效: ${op.path}"); allOk = false; continue }
                        when (op) {
                            is ApplyPatchEngine.PatchOp.AddFile -> {
                                host.parentFile?.mkdirs()
                                host.writeText(op.content, Charsets.UTF_8)
                                log.add("已新建 ${op.path}")
                            }
                            is ApplyPatchEngine.PatchOp.DeleteFile -> {
                                if (host.exists()) host.delete()
                                log.add("已删除 ${op.path}")
                            }
                            is ApplyPatchEngine.PatchOp.UpdateFile -> {
                                if (!host.isFile) { log.add("文件不存在: ${op.path}"); allOk = false; continue }
                                val r = ApplyPatchEngine.applyUpdate(host.readText(Charsets.UTF_8), op.hunks)
                                if (r.ok && r.updatedContent != null) {
                                    host.writeText(r.updatedContent!!, Charsets.UTF_8)
                                    log.add("已更新 ${op.path}（匹配模式：${r.stageUsed}）")
                                } else {
                                    log.add("更新失败 ${op.path}: ${r.error}")
                                    allOk = false
                                }
                            }
                        }
                    }
                    ToolExecutionResult(log.joinToString("\n"), allOk, toolTitle = toolTitle)
                }
            }
            "root_tool" -> {
                val action = args.optString("action")
                val pkg = args.optString("package_name")
                val cmd = args.optString("command")
                when (action) {
                    "exec" -> {
                        val r = RootShellManager.exec(
                            command = cmd,
                            auditLog = hub.rootAuditLog,
                            sessionId = sessionId,
                            summaryZh = args.optString("justification").ifBlank { "执行 Root 命令" },
                        )
                        ToolExecutionResult("exit=${r.exitCode}\n${r.stdout}\n${r.stderr}".trim(), r.ok, toolTitle = toolTitle)
                    }
                    "freeze" -> {
                        val (_, r) = hub.rootToolbox.freezeApp(pkg, sessionId)
                        ToolExecutionResult(r?.let { "exit=${it.exitCode} ${it.stdout} ${it.stderr}".trim() } ?: "被策略拦截", r?.ok == true, toolTitle = toolTitle)
                    }
                    "unfreeze" -> {
                        val (_, r) = hub.rootToolbox.unfreezeApp(pkg, sessionId)
                        ToolExecutionResult(r?.let { "exit=${it.exitCode} ${it.stdout} ${it.stderr}".trim() } ?: "被策略拦截", r?.ok == true, toolTitle = toolTitle)
                    }
                    "keepalive" -> {
                        val (_, r) = hub.rootToolbox.whitelistKeepAlive(sessionId)
                        ToolExecutionResult(r?.let { "exit=${it.exitCode} 已配置免杀白名单" } ?: "被策略拦截", r?.ok == true, toolTitle = toolTitle)
                    }
                    "backup_app" -> {
                        val (_, f) = hub.rootToolbox.backupAppData(pkg, sessionId)
                        ToolExecutionResult(f?.let { "已备份到 ${it.absolutePath}" } ?: "备份失败", f != null, toolTitle = toolTitle)
                    }
                    "diagnostics" -> {
                        val r = hub.rootToolbox.readDiagnostics()
                        ToolExecutionResult(r.stdout.ifBlank { r.stderr }, r.ok, toolTitle = toolTitle)
                    }
                    "logs" -> {
                        val r = hub.rootToolbox.readSystemLogs()
                        ToolExecutionResult(r.stdout.ifBlank { r.stderr }, r.ok, toolTitle = toolTitle)
                    }
                    else -> ToolExecutionResult("Error: 未知 root_tool action=$action", false, toolTitle = toolTitle)
                }
            }
            "skydive_control" -> {
                val sd = skydive(context)
                val action = args.optString("action")
                val mode = if (args.optString("display_mode") == "root_virtual_display") {
                    SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY
                } else {
                    SkyDiveDisplayMode.MAIN_SCREEN
                }
                when (action) {
                    "start" -> sd.start(mode).fold(
                        onSuccess = { ToolExecutionResult(it, true, toolTitle = toolTitle) },
                        onFailure = { ToolExecutionResult("Error: ${it.message}", false, toolTitle = toolTitle) },
                    )
                    "steer" -> { sd.steer(args.optString("goal")); ToolExecutionResult("已插入新指令并取消旧动作批次", true, toolTitle = toolTitle) }
                    "pause" -> { sd.onUserTouch(); ToolExecutionResult("已暂停", true, toolTitle = toolTitle) }
                    "resume" -> { sd.resume(); ToolExecutionResult("已继续", true, toolTitle = toolTitle) }
                    "stop" -> { sd.stop(); ToolExecutionResult("已停止 Skydive", true, toolTitle = toolTitle) }
                    "status" -> ToolExecutionResult("state=${sd.state.value} mode=${sd.displayMode.value}", true, toolTitle = toolTitle)
                    else -> ToolExecutionResult("Error: 未知 skydive_control action=$action", false, toolTitle = toolTitle)
                }
            }
            "memory_v2_query" -> {
                val q = args.optString("query")
                val asOf = if (args.has("as_of_ms") && !args.isNull("as_of_ms")) args.optLong("as_of_ms") else null
                val hits = hub.memoryV2.hybridRecall(q, asOfMs = asOf)
                if (hits.isEmpty()) ToolExecutionResult("未找到相关记忆。", true, toolTitle = toolTitle)
                else ToolExecutionResult(
                    hits.joinToString("\n\n") { "- ${it.snippet}\n  (${it.hit.explanationZh}, score=${"%.4f".format(it.hit.rrfScore)})" },
                    true,
                    toolTitle = toolTitle,
                )
            }
            "experience_learn" -> {
                val draft = hub.experienceDistiller.createDraft(
                    sessionId = sessionId,
                    slug = args.optString("slug"),
                    titleZh = args.optString("title"),
                    whenToUseZh = args.optString("when_to_use"),
                    steps = args.optString("steps").lines().filter { it.isNotBlank() },
                    pitfalls = args.optString("pitfalls").lines().filter { it.isNotBlank() },
                )
                ToolExecutionResult("已生成经验草稿「${draft.titleZh}」（${draft.id}），请在「记忆星图 → 体检」一键收进技能库。", true, toolTitle = toolTitle)
            }
            else -> return null
        }

        val elapsed = System.currentTimeMillis() - startMs
        hub.traceStore.record(
            sessionId = sessionId,
            kind = if (result.success) TraceNodeKind.TOOL_CALL else TraceNodeKind.RECOVERY,
            title = toolTitle,
            content = result.output.take(600),
            durationMs = elapsed,
            success = result.success,
        )
        return result
    }
}
