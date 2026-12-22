package com.openminis.app.ui.pro

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openminis.app.pro.ProHarnessHub
import com.openminis.app.root.RootAuditRecord
import com.openminis.app.root.RootEnvironmentInfo
import com.openminis.app.root.RootShellManager
import com.openminis.app.sandbox.PRootKernel
import com.openminis.app.skydive.SkyDiveIssue
import com.openminis.app.skydive.SkyDiveStartFailure
import com.openminis.app.ui.components.rememberIosBounceOverscrollEffect
import com.openminis.app.ui.motion.MinisProColors
import com.openminis.app.ui.motion.rememberMinisHaptics
import com.openminis.app.ui.motion.springPress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RootToolboxSheet(
    hub: ProHarnessHub,
    sessionId: String,
    focusFreeze: Boolean = false,
    onOpenTerminal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberMinisHaptics()
    val bounce = rememberIosBounceOverscrollEffect()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var env by remember { mutableStateOf<RootEnvironmentInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var outputText by remember { mutableStateOf("") }
    var packageInput by remember { mutableStateOf("") }
    var audits by remember { mutableStateOf(hub.rootAuditLog.list(30)) }

    fun refresh(force: Boolean = true) {
        scope.launch {
            env = withContext(Dispatchers.IO) { RootShellManager.detect(forceRefresh = force) }
            audits = withContext(Dispatchers.IO) { hub.rootAuditLog.list(30) }
        }
    }

    LaunchedEffect(Unit) { refresh(force = true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MinisProColors.cardBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = if (focusFreeze) "冻结 / 解冻应用" else "Root 工具箱",
                subtitle = env?.let { if (it.available) "${it.provider.labelZh} · ${it.versionSummary}" else it.versionSummary } ?: "正在检测 Root 环境…",
                accent = if (env?.available == true) MinisProColors.success else MinisProColors.warning,
                onDismiss = onDismiss,
            )

            // Quick Root Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickActionPill(Icons.Rounded.Refresh, "刷新状态", MinisProColors.accent, Modifier.weight(1f)) {
                    haptics.tick(); refresh(force = true)
                }
                QuickActionPill(Icons.Rounded.Shield, "保活白名单", MinisProColors.success, Modifier.weight(1f)) {
                    if (busy) return@QuickActionPill
                    haptics.tick(); busy = true
                    scope.launch {
                        val (gate, res) = withContext(Dispatchers.IO) { hub.rootToolbox.whitelistKeepAlive(sessionId) }
                        outputText = res?.let { if (it.ok) "已配置 MinisPro 后台免杀白名单" else "失败：${it.stderr}" } ?: "被当前权限策略拦截：$gate"
                        audits = withContext(Dispatchers.IO) { hub.rootAuditLog.list(30) }
                        busy = false
                    }
                }
                QuickActionPill(Icons.Rounded.Terminal, "打开终端", MinisProColors.brain, Modifier.weight(1f)) {
                    onDismiss(); onOpenTerminal()
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickActionPill(Icons.Rounded.CheckCircle, "系统体检", MinisProColors.accent, Modifier.weight(1f)) {
                    if (busy) return@QuickActionPill
                    haptics.tick(); busy = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) { hub.rootToolbox.readDiagnostics() }
                        outputText = (res.stdout + if (res.stderr.isNotBlank()) "\n${res.stderr}" else "").trim().take(2400)
                        busy = false
                    }
                }
                QuickActionPill(Icons.Rounded.Description, "系统日志", MinisProColors.memory, Modifier.weight(1f)) {
                    if (busy) return@QuickActionPill
                    haptics.tick(); busy = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) { hub.rootToolbox.readSystemLogs(80) }
                        outputText = (res.stdout + if (res.stderr.isNotBlank()) "\n${res.stderr}" else "").trim().take(2400)
                        busy = false
                    }
                }
            }

            // Freeze / Unfreeze input card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MinisProColors.cardBgElevated)
                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("应用冻结 / 解冻（输入包名）", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MinisProColors.cardBg)
                            .border(0.7.dp, MinisProColors.hairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (packageInput.isEmpty()) {
                            Text("例如：com.tencent.mm", style = MaterialTheme.typography.bodySmall, color = MinisProColors.textSecondary)
                        }
                        BasicTextField(
                            value = packageInput,
                            onValueChange = { packageInput = it.trim() },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = MinisProColors.textPrimary, fontFamily = FontFamily.Monospace),
                            cursorBrush = SolidColor(MinisProColors.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    SmallColorButton("冻结", MinisProColors.warning) {
                        if (packageInput.isBlank() || busy) return@SmallColorButton
                        haptics.tick(); busy = true
                        scope.launch {
                            val (_, res) = withContext(Dispatchers.IO) { hub.rootToolbox.freezeApp(packageInput, sessionId) }
                            outputText = res?.let { if (it.ok) "已冻结 $packageInput（下方可一键撤销）" else "冻结失败：${it.stderr}" } ?: "被策略拦截"
                            audits = withContext(Dispatchers.IO) { hub.rootAuditLog.list(30) }
                            busy = false
                        }
                    }
                    SmallColorButton("解冻", MinisProColors.success) {
                        if (packageInput.isBlank() || busy) return@SmallColorButton
                        haptics.tick(); busy = true
                        scope.launch {
                            val (_, res) = withContext(Dispatchers.IO) { hub.rootToolbox.unfreezeApp(packageInput, sessionId) }
                            outputText = res?.let { if (it.ok) "已解冻 $packageInput" else "解冻失败：${it.stderr}" } ?: "被策略拦截"
                            audits = withContext(Dispatchers.IO) { hub.rootAuditLog.list(30) }
                            busy = false
                        }
                    }
                }
            }

            if (outputText.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (MinisProColors.isDark) Color(0xFF0D1117) else Color(0xFFEEF2F6))
                        .border(0.7.dp, MinisProColors.hairline, RoundedCornerShape(16.dp))
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("执行输出", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MinisProColors.accent, modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Rounded.ContentCopy, "复制",
                            tint = MinisProColors.textSecondary,
                            modifier = Modifier.size(16.dp).springPress {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("root_output", outputText))
                                Toast.makeText(context, "已复制输出", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LazyColumn(Modifier.fillMaxWidth()) {
                        item {
                            Text(
                                text = outputText,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, lineHeight = 16.sp),
                                color = MinisProColors.textPrimary,
                            )
                        }
                    }
                }
            }

            // Recent Root audit log with 1-tap undo
            Text("最近 Root 操作记录（${audits.size}）", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textSecondary)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp).overscroll(bounce),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (audits.isEmpty()) {
                    item {
                        Text("暂无 Root 操作记录，所有命令都会留存审计以便撤销。", style = MaterialTheme.typography.bodySmall, color = MinisProColors.textSecondary)
                    }
                }
                items(audits, key = { it.id }) { rec ->
                    RootAuditRow(rec) {
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { hub.rootAuditLog.undo(rec.id) }
                            outputText = r.fold(
                                onSuccess = { if (it.ok) "已撤销：${rec.summaryZh}" else "撤销失败：${it.stderr}" },
                                onFailure = { it.message ?: "无法撤销" },
                            )
                            audits = withContext(Dispatchers.IO) { hub.rootAuditLog.list(30) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RootAuditRow(rec: RootAuditRecord, onUndo: () -> Unit) {
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MinisProColors.cardBgElevated)
            .border(0.6.dp, MinisProColors.hairline, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(rec.summaryZh, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = "${fmt.format(Date(rec.timestampMs))} · exit=${rec.exitCode} · ${rec.command.take(40)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MinisProColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (rec.undoCommand != null && !rec.undone) {
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MinisProColors.accentBg)
                    .springPress(onClick = onUndo)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(Icons.Rounded.Restore, null, tint = MinisProColors.accent, modifier = Modifier.size(13.dp))
                Text("撤销", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MinisProColors.accent)
            }
        } else if (rec.undone) {
            Text("已撤销", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProAuditSheet(
    hub: ProHarnessHub,
    onDismiss: () -> Unit,
) {
    val policyTier by hub.policyTier.collectAsState()
    val policyAudits by hub.recentAudits.collectAsState()
    val rootAudits = remember { hub.rootAuditLog.list(40) }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MinisProColors.cardBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "策略钩子与审计日志",
                subtitle = "当前权限档位：${policyTier.labelZh}（${policyTier.descriptionZh}）",
                accent = if (policyTier.bypassesAllApprovals) MinisProColors.danger else MinisProColors.accent,
                onDismiss = onDismiss,
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (policyAudits.isEmpty() && rootAudits.isEmpty()) {
                    item {
                        Text("本次运行暂无触发工具审计记录。执行命令、改文件或 Root 操作后会自动记在这里。", style = MaterialTheme.typography.bodySmall, color = MinisProColors.textSecondary)
                    }
                }
                items(policyAudits, key = { it.id }) { a ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MinisProColors.cardBgElevated)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, null, tint = MinisProColors.accent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(a.toolName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary, modifier = Modifier.weight(1f))
                            Text(fmt.format(Date(a.timestampMs)), style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                        }
                        Text("${a.outcome} · ${a.reasonZh}", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                    }
                }
                items(rootAudits, key = { it.id }) { r ->
                    RootAuditRow(r) {}
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProWorkspaceSheet(
    hub: ProHarnessHub,
    sessionId: String,
    focusArtifacts: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val checklist by hub.checklist.collectAsState()
    val workspaceFiles = remember(sessionId) {
        val ws = PRootKernel.resolveSessionHostPath(sessionId, "/var/minis/workspace", context)
        val shared = PRootKernel.resolveSessionHostPath(sessionId, "/var/minis/shared", context)
        buildList {
            ws?.takeIf { it.isDirectory }?.listFiles()?.sortedByDescending { it.lastModified() }?.take(25)?.forEach { add("workspace" to it) }
            shared?.takeIf { it.isDirectory }?.listFiles()?.sortedByDescending { it.lastModified() }?.take(15)?.forEach { add("shared" to it) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MinisProColors.cardBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = if (focusArtifacts) "方案与工作区产物" else "任务清单与步骤",
                subtitle = "清单 ${checklist.completedCount}/${checklist.totalCount} · 产物 ${workspaceFiles.size} 个",
                accent = MinisProColors.accent,
                onDismiss = onDismiss,
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (checklist.steps.isNotEmpty()) {
                    item {
                        Text("当前步骤清单", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textSecondary)
                    }
                    items(checklist.steps) { step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MinisProColors.cardBgElevated)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle, null,
                                tint = if (step.status.name == "DONE") MinisProColors.success else MinisProColors.textSecondary.copy(alpha = 0.5f),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(step.title, style = MaterialTheme.typography.bodySmall, color = MinisProColors.textPrimary)
                        }
                    }
                }
                item {
                    Text("会话与共享目录文件", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textSecondary)
                }
                if (workspaceFiles.isEmpty()) {
                    item {
                        Text("当前工作区暂时没有文件。", style = MaterialTheme.typography.bodySmall, color = MinisProColors.textSecondary)
                    }
                }
                items(workspaceFiles, key = { it.second.absolutePath }) { (bucket, f) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MinisProColors.cardBgElevated)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (f.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description, null, tint = MinisProColors.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("/var/minis/$bucket/${f.name} · ${if (f.isDirectory) "文件夹" else "${f.length()} B"}", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProSnapshotsSheet(
    sessionId: String,
    focusRewind: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberMinisHaptics()
    val wsDir = remember(sessionId) { PRootKernel.resolveSessionHostPath(sessionId, "/var/minis/workspace", context) }
    val snapRoot = remember(sessionId) {
        val safe = sessionId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        File(context.filesDir, "minispro/snapshots/$safe").apply { mkdirs() }
    }
    var snaps by remember { mutableStateOf<List<File>>(emptyList()) }
    var diffPreview by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }

    fun reload() {
        snaps = snapRoot.listFiles { f -> f.isDirectory }?.sortedByDescending { it.lastModified() }.orEmpty()
    }
    LaunchedEffect(Unit) { reload() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MinisProColors.cardBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = if (focusRewind) "工作区快照回退" else "改动对比与快照",
                subtitle = "免 git 本地安全备份，随时对比或一键退回",
                accent = MinisProColors.accent,
                onDismiss = onDismiss,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickActionPill(Icons.Rounded.History, "立即拍快照", MinisProColors.accent, Modifier.weight(1f)) {
                    scope.launch {
                        val msg = withContext(Dispatchers.IO) {
                            val src = wsDir ?: return@withContext "工作区目录不可用"
                            if (!src.exists()) src.mkdirs()
                            val dst = File(snapRoot, "snap_${System.currentTimeMillis()}").apply { mkdirs() }
                            var copied = 0
                            src.walkTopDown().maxDepth(4).filter { it.isFile && it.length() <= 4_000_000 }.forEach { f ->
                                val rel = f.relativeTo(src)
                                val out = File(dst, rel.path)
                                out.parentFile?.mkdirs()
                                f.copyTo(out, overwrite = true)
                                copied++
                            }
                            "已保存快照（$copied 个文件）"
                        }
                        reload()
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        haptics.confirm()
                    }
                }
            }
            if (diffPreview.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 120.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MinisProColors.cardBgElevated)
                        .padding(10.dp),
                ) {
                    Text(diffPreview, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = MinisProColors.textPrimary)
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (snaps.isEmpty()) {
                    item {
                        Text("还没有工作区快照。点上方「立即拍快照」，或等 AI 用补丁修改文件时自动生成。", style = MaterialTheme.typography.bodySmall, color = MinisProColors.textSecondary)
                    }
                }
                items(snaps, key = { it.name }) { snapDir ->
                    val fileCount = remember(snapDir) { snapDir.walkTopDown().count { it.isFile } }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MinisProColors.cardBgElevated)
                            .border(0.6.dp, MinisProColors.hairline, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(fmt.format(Date(snapDir.lastModified())), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
                            Text("包含 $fileCount 个文件", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                        }
                        SmallColorButton("对比", MinisProColors.accent) {
                            scope.launch {
                                diffPreview = withContext(Dispatchers.IO) {
                                    val src = wsDir ?: return@withContext "工作区不可用"
                                    val snapFiles = snapDir.walkTopDown().filter { it.isFile }.associateBy { it.relativeTo(snapDir).path }
                                    val curFiles = if (src.exists()) src.walkTopDown().maxDepth(4).filter { it.isFile && it.length() <= 4_000_000 }.associateBy { it.relativeTo(src).path } else emptyMap()
                                    val added = curFiles.keys - snapFiles.keys
                                    val removed = snapFiles.keys - curFiles.keys
                                    val modified = (curFiles.keys intersect snapFiles.keys).filter { k ->
                                        curFiles[k]!!.length() != snapFiles[k]!!.length() || !curFiles[k]!!.readBytes().contentEquals(snapFiles[k]!!.readBytes())
                                    }
                                    if (added.isEmpty() && removed.isEmpty() && modified.isEmpty()) "与当前工作区完全一致，无改动。"
                                    else buildString {
                                        if (added.isNotEmpty()) append("+ 新增: ${added.joinToString(", ")}\n")
                                        if (modified.isNotEmpty()) append("~ 修改: ${modified.joinToString(", ")}\n")
                                        if (removed.isNotEmpty()) append("- 删除: ${removed.joinToString(", ")}")
                                    }.trim()
                                }
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        SmallColorButton("回退", MinisProColors.warning) {
                            scope.launch {
                                val msg = withContext(Dispatchers.IO) {
                                    val src = wsDir ?: return@withContext "工作区不可用"
                                    if (!src.exists()) src.mkdirs()
                                    var restored = 0
                                    snapDir.walkTopDown().filter { it.isFile }.forEach { sf ->
                                        val rel = sf.relativeTo(snapDir)
                                        val target = File(src, rel.path)
                                        target.parentFile?.mkdirs()
                                        sf.copyTo(target, overwrite = true)
                                        restored++
                                    }
                                    "已回退 $restored 个文件至 ${fmt.format(Date(snapDir.lastModified()))}"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                haptics.confirm()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SkyDiveIssueDialog(
    issue: SkyDiveStartFailure,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val (btnLabel, action) = when (issue.issue) {
        SkyDiveIssue.OVERLAY_MISSING -> "去开启悬浮窗" to {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        SkyDiveIssue.A11Y_MISSING -> "去开启无障碍" to {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        SkyDiveIssue.ROOT_MISSING, SkyDiveIssue.VIRTUAL_DISPLAY_FAILED -> "知道了" to {}
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MinisProColors.cardBg,
        icon = { Icon(Icons.Rounded.WarningAmber, null, tint = MinisProColors.warning) },
        title = { Text("Skydive 暂时无法启动", color = MinisProColors.textPrimary, fontWeight = FontWeight.Bold) },
        text = { Text(issue.messageZh, color = MinisProColors.textSecondary) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); action() }) {
                Text(btnLabel, color = MinisProColors.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = if (issue.issue == SkyDiveIssue.OVERLAY_MISSING || issue.issue == SkyDiveIssue.A11Y_MISSING) {
            { TextButton(onClick = onDismiss) { Text("取消", color = MinisProColors.textSecondary) } }
        } else null,
    )
}

@Composable
private fun SheetHeader(
    title: String,
    subtitle: String,
    accent: Color,
    onDismiss: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (MinisProColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                .springPress { onDismiss() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, "关闭", tint = MinisProColors.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = if (MinisProColors.isDark) 0.18f else 0.11f))
            .border(0.6.dp, color.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .springPress(pressedScale = 0.95f, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
private fun SmallColorButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(color.copy(alpha = if (MinisProColors.isDark) 0.22f else 0.14f))
            .border(0.6.dp, color.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
            .springPress(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
    }
}
