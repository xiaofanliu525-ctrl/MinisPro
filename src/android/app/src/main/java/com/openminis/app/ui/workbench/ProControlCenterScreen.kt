package com.openminis.app.ui.workbench

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minispro.core.policy.PolicyTier
import com.minispro.core.runtime.ExecutionMode
import com.openminis.app.BuildConfig
import com.openminis.app.fileguard.FileGuardWiring
import com.openminis.app.pro.ProHarnessHub
import com.openminis.app.root.RootShellManager
import com.openminis.app.ui.components.glassTopBarColors
import com.openminis.app.ui.components.rememberIosBounceOverscrollEffect
import com.openminis.app.ui.motion.GlassSegmentedControl
import com.openminis.app.ui.motion.HoldToConfirmButton
import com.openminis.app.ui.motion.MinisMotion
import com.openminis.app.ui.motion.MinisProColors
import com.openminis.app.ui.motion.rememberMinisHaptics
import com.openminis.app.ui.motion.springPress
import com.openminis.app.ui.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * MinisPro 2.1 Control Center (replaces old Settings list as primary Hub tab):
 * - Top hero cards: Live Root/KernelSU status + 4-tier Safety Policy (with 0.6s hold for `完全权限`)
 * - Mode segmented switcher (`对话 / 方案 / 动手 / 自动`)
 * - Pending experience skill draft callout
 * - Grouped modern translucent cards for every capability & system setting
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProControlCenterScreen(
    hub: ProHarnessHub,
    onNavigateRoute: (String) -> Unit,
    onJumpToMemory: () -> Unit = {},
    onJumpToBrain: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = rememberMinisHaptics()
    val bounce = rememberIosBounceOverscrollEffect()
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val policyTier by hub.policyTier.collectAsState()
    val mode by hub.executionMode.collectAsState()
    val isFullAuto = policyTier == PolicyTier.FULL_AUTO
    var pendingFullAuto by remember { mutableStateOf(false) }
    var rootLabel by remember { mutableStateOf("探测中…") }
    var rootDetail by remember { mutableStateOf("点此打开 Root 工具箱") }
    var rootOk by remember { mutableStateOf(false) }
    var rootRefreshTick by remember { mutableStateOf(0) }
    val pendingDrafts = remember { hub.experienceDistiller.listPendingDrafts() }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                rootRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(rootRefreshTick) {
        val status = withContext(Dispatchers.IO) { RootShellManager.detect(forceRefresh = true) }
        rootOk = status.available
        rootLabel = if (status.available) "${status.provider.labelZh}" else "未授权 / 无 Root"
        rootDetail = if (status.available) "${status.versionSummary} · 点开工具箱" else "授权后自动识别 · 点开刷新"
    }

    Scaffold(
        containerColor = MinisProColors.pageBg,
        topBar = {
            TopAppBar(
                colors = glassTopBarColors(),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("MinisPro", fontWeight = FontWeight.ExtraBold, color = MinisProColors.textPrimary)
                        Box(
                            modifier = Modifier
                                .background(MinisProColors.accentBg, RoundedCornerShape(8.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MinisProColors.accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .overscroll(bounce),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Dual Hero Status Cards
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Root / KernelSU card
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    if (rootOk) listOf(MinisProColors.success.copy(alpha = 0.18f), MinisProColors.cardBg)
                                    else listOf(MinisProColors.warning.copy(alpha = 0.16f), MinisProColors.cardBg),
                                ),
                            )
                            .border(0.8.dp, if (rootOk) MinisProColors.success.copy(alpha = 0.35f) else MinisProColors.hairline, RoundedCornerShape(22.dp))
                            .springPress {
                                haptics.tick()
                                com.openminis.app.ui.chat.ProHarnessBridge.handleSlashCommand("root", context, "control")
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background((if (rootOk) MinisProColors.success else MinisProColors.warning).copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Terminal, null, tint = if (rootOk) MinisProColors.success else MinisProColors.warning, modifier = Modifier.size(18.dp))
                        }
                        Text("Root 内核", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                        Text(rootLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(rootDetail, style = MaterialTheme.typography.labelSmall, color = if (rootOk) MinisProColors.success else MinisProColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    // Active safety tier hero card
                    val tierColor = when (policyTier) {
                        PolicyTier.FULL_AUTO -> MinisProColors.danger
                        PolicyTier.STRICT -> MinisProColors.success
                        PolicyTier.CAUTIOUS -> MinisProColors.warning
                        PolicyTier.SMART -> MinisProColors.accent
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(listOf(tierColor.copy(alpha = 0.18f), MinisProColors.cardBg)),
                            )
                            .border(if (isFullAuto) 1.dp else 0.8.dp, tierColor.copy(alpha = if (isFullAuto) 0.55f else 0.32f), RoundedCornerShape(22.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(tierColor.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (isFullAuto) Icons.Rounded.WarningAmber else Icons.Rounded.Shield, null, tint = tierColor, modifier = Modifier.size(18.dp))
                        }
                        Text("权限档位", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                        Text(policyTier.labelZh, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tierColor, maxLines = 1)
                    }
                }
            }

            // Inline Mode + 4-Tier Safety Console Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MinisProColors.cardBg)
                        .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(24.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("默认执行模式", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textPrimary)
                    val modes = ExecutionMode.entries
                    GlassSegmentedControl(
                        labels = modes.map { it.labelZh },
                        selectedIndex = modes.indexOf(mode).coerceAtLeast(0),
                        onSelect = { idx -> hub.setExecutionMode(modes[idx]) },
                    )
                    Text("安全审批开关", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        PolicyTier.entries.forEach { tier ->
                            val selected = tier == policyTier
                            val isFull = tier == PolicyTier.FULL_AUTO
                            val c = if (isFull) MinisProColors.danger else MinisProColors.accent
                            val bg by animateColorAsState(
                                targetValue = if (selected) c.copy(alpha = if (MinisProColors.isDark) 0.24f else 0.14f)
                                else MinisProColors.cardBgElevated,
                                animationSpec = MinisMotion.effectsCrisp(),
                                label = "ccTierBg",
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bg)
                                    .border(if (selected) 1.dp else 0.5.dp, if (selected) c.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(12.dp))
                                    .springPress(pressedScale = 0.94f) {
                                        if (isFull && !isFullAuto) {
                                            haptics.tick()
                                            pendingFullAuto = true
                                        } else {
                                            haptics.confirm()
                                            pendingFullAuto = false
                                            hub.setPolicyTier(tier)
                                            FileGuardWiring.refresh()
                                        }
                                    }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tier.labelZh,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) c else MinisProColors.textSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    AnimatedVisibility(visible = pendingFullAuto) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MinisProColors.dangerBg)
                                .border(0.9.dp, MinisProColors.dangerBorder, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("长按确认开启「完全权限」：所有审批与敏感暂停都将跳过（后台仍默默写日志与备份）", style = MaterialTheme.typography.labelSmall, color = MinisProColors.danger)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                HoldToConfirmButton(
                                    label = "长按 0.6s 开启",
                                    holdDurationMs = 600,
                                    onConfirmed = {
                                        pendingFullAuto = false
                                        hub.setPolicyTier(PolicyTier.FULL_AUTO)
                                        FileGuardWiring.refresh()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "取消",
                                    color = MinisProColors.textSecondary,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clickable { pendingFullAuto = false }.padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Pending skill drafts banner
            if (pendingDrafts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(MinisProColors.memoryBg)
                            .border(0.8.dp, MinisProColors.memory.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .springPress { haptics.tick(); onJumpToMemory() }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = MinisProColors.memory, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("有 ${pendingDrafts.size} 条经验草稿待入库", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
                            Text("前往记忆星图「体检」一键收进技能库", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MinisProColors.memory)
                    }
                }
            }

            // Section: 模型与用量
            item {
                ControlGroup(
                    title = "模型与计费",
                    rows = listOf(
                        ControlRowSpec(Icons.Rounded.Key, MinisProColors.accent, "模型服务商", "API 密钥、DeepSeek / OpenAI / 自定义", { onNavigateRoute(Routes.PROVIDER_LIST) }),
                        ControlRowSpec(Icons.Rounded.Dashboard, MinisProColors.brain, "模型分组与路由", "快慢模型组合与默认主力", { onNavigateRoute(Routes.MODEL_GROUPS) }),
                        ControlRowSpec(Icons.Rounded.BarChart, MinisProColors.success, "Token 用量统计", "每日消耗与缓存命中分析", { onNavigateRoute(Routes.USAGE_STATS) }),
                    ),
                )
            }

            // Section: 智能核心与能力
            item {
                ControlGroup(
                    title = "智能核心与记忆",
                    rows = listOf(
                        ControlRowSpec(Icons.Rounded.Hub, MinisProColors.memory, "记忆星图", "关系网、时间回溯、视觉相册与体检", onJumpToMemory),
                        ControlRowSpec(Icons.Rounded.Psychology, MinisProColors.brain, "传统记忆文件", "GLOBAL.md 与每日 Markdown 日志", { onNavigateRoute(Routes.MEMORY) }),
                        ControlRowSpec(Icons.Rounded.Handyman, MinisProColors.accent, "Agent 工具开关", "控制可用工具与能力范围", { onNavigateRoute(Routes.AGENT_TOOLS) }),
                        ControlRowSpec(Icons.Rounded.Groups, MinisProColors.warning, "子助手管理", "专职小助手与委派策略", { onNavigateRoute(Routes.AGENTS) }),
                        ControlRowSpec(Icons.Rounded.Extension, MinisProColors.accent, "技能库（Skills）", "可复用工作流与经验卡片", { onNavigateRoute(Routes.SKILLS) }),
                        ControlRowSpec(Icons.Rounded.AutoAwesome, MinisProColors.warning, "人设与风格（Soul）", "全局语气与行为偏好", { onNavigateRoute(Routes.SOUL) }),
                        ControlRowSpec(Icons.Rounded.Dns, MinisProColors.memory, "MCP 外部连接", "管理 MCP 服务器与工具桥接", { onNavigateRoute(Routes.MCP) }),
                        ControlRowSpec(Icons.Rounded.Terminal, MinisProColors.success, "环境变量", "全局 Shell 与容器环境变量", { onNavigateRoute(Routes.ENV_VARS) }),
                    ),
                )
            }

            // Section: 系统、外观与存储
            item {
                ControlGroup(
                    title = "外观、存储与网络",
                    rows = listOf(
                        ControlRowSpec(Icons.Rounded.Palette, MinisProColors.brain, "外观与液态玻璃", "深浅色主题、字号、玻璃强度", { onNavigateRoute(Routes.APPEARANCE) }),
                        ControlRowSpec(Icons.Rounded.Inventory2, MinisProColors.accent, "存储与沙箱", "Alpine 环境与缓存管理", { onNavigateRoute(Routes.STORAGE) }),
                        ControlRowSpec(Icons.Rounded.Folder, MinisProColors.success, "共享目录", "跨会话持久化目录", { onNavigateRoute(Routes.SHARED_FOLDERS) }),
                        ControlRowSpec(Icons.Rounded.FolderShared, MinisProColors.warning, "挂载外部文件夹", "把手机文件夹映射进沙箱", { onNavigateRoute(Routes.MOUNTED_FOLDERS) }),
                        ControlRowSpec(Icons.Rounded.Backup, MinisProColors.success, "备份与恢复", "本地与 rclone 云端备份", { onNavigateRoute(Routes.BACKUP) }),
                        ControlRowSpec(Icons.Rounded.Lan, MinisProColors.accent, "网络路由", "容器联网与分流规则", { onNavigateRoute(Routes.NETWORK) }),
                        ControlRowSpec(Icons.Rounded.VpnLock, MinisProColors.brain, "Tailscale 组网", "远程设备互联配置", { onNavigateRoute(Routes.NETWORK_TAILSCALE) }),
                        ControlRowSpec(Icons.Rounded.Router, MinisProColors.warning, "代理服务器", "HTTP / SOCKS5 代理设置", { onNavigateRoute(Routes.NETWORK_PROXIES) }),
                    ),
                )
            }

            // Section: 权限与日志
            item {
                ControlGroup(
                    title = "权限、诊断与关于",
                    rows = listOf(
                        ControlRowSpec(Icons.Rounded.Shield, MinisProColors.accent, "系统权限", "无障碍、悬浮窗、通知与设备控制", { onNavigateRoute(Routes.PERMISSIONS) }),
                        ControlRowSpec(Icons.Rounded.BatteryChargingFull, MinisProColors.warning, "后台保活", "电池优化与自启动指引", { onNavigateRoute(Routes.BACKGROUND) }),
                        ControlRowSpec(Icons.Rounded.Description, MinisProColors.textSecondary, "运行日志", "崩溃报告与配置变更审计", { onNavigateRoute(Routes.LOGS) }),
                        ControlRowSpec(Icons.Rounded.Info, MinisProColors.accent, "关于 MinisPro", "版本信息与开源声明（GPLv3）", { onNavigateRoute(Routes.ABOUT) }),
                    ),
                )
            }
        }
    }
}

private data class ControlRowSpec(
    val icon: ImageVector,
    val color: Color,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit,
)

@Composable
private fun ControlGroup(
    title: String,
    rows: List<ControlRowSpec>,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = rememberMinisHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MinisProColors.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MinisProColors.cardBg)
                .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(22.dp)),
        ) {
            rows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPress(pressedScale = 0.985f) {
                            haptics.tick()
                            row.onClick()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(row.color.copy(alpha = if (MinisProColors.isDark) 0.18f else 0.11f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(row.icon, null, tint = row.color, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(row.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MinisProColors.textPrimary)
                        Text(row.subtitle, style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MinisProColors.textSecondary.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
                }
                if (idx < rows.lastIndex) {
                    HorizontalDivider(color = MinisProColors.hairline.copy(alpha = 0.55f), modifier = Modifier.padding(start = 60.dp))
                }
            }
        }
    }
}
