package com.openminis.app.ui.workbench

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.minispro.core.policy.PolicyTier
import com.openminis.app.data.repository.ChatRepository
import com.openminis.app.pro.MinisProHistoryBackfill
import com.openminis.app.pro.ProHarnessHub
import com.openminis.app.root.RootShellManager
import com.openminis.app.ui.brain.BrainXRayScreen
import com.openminis.app.ui.chat.ProHarnessBridge
import com.openminis.app.ui.memory.MemoryHubScreen
import com.openminis.app.ui.motion.MinisMotion
import com.openminis.app.ui.motion.MinisProColors
import com.openminis.app.ui.motion.minisLiquidGlass
import com.openminis.app.ui.motion.rememberBreathingAlpha
import com.openminis.app.ui.motion.rememberMinisHaptics
import com.openminis.app.ui.motion.springPress
import com.openminis.app.ui.navigation.Routes
import com.openminis.app.ui.pro.ProAuditSheet
import com.openminis.app.ui.pro.ProSnapshotsSheet
import com.openminis.app.ui.pro.ProWorkspaceSheet
import com.openminis.app.ui.pro.RootToolboxSheet
import com.openminis.app.ui.pro.SkyDiveIssueDialog
import com.openminis.app.ui.slash.SlashCommandPickerSheet

private data class WorkbenchTab(
    val label: String,
    val icon: ImageVector,
    val accent: @Composable () -> Color,
)

/**
 * MinisPro 2.2 Top-Level Four-Space Floating Glass Workbench:
 *   0: 对话 (Sessions home + sleek floating quick-action strip for Skydive / Root / Slash / Terminal)
 *   1: 星图 (Live force-directed Memory Star Graph + auto history backfill + Time Travel + Gallery + Health)
 *   2: 大脑 (Live Brain X-Ray thinking river + session trace picker + Heatmap + Playback + Branch Compare)
 *   3: 控制台 (Auto-refreshing Root/SukiSU status + 4-tier safety + Experience drafts + All Settings)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProWorkbenchShell(
    navController: NavController,
    chatHomeContent: @Composable () -> Unit,
    onNavigateRoute: (String) -> Unit,
    chatRepository: ChatRepository? = null,
) {
    val context = LocalContext.current
    val hub = remember(context) { ProHarnessHub.get(context) }
    val policyTier by hub.policyTier.collectAsState()
    val liveTraceNodes by hub.traceStore.liveNodes.collectAsState()
    val showSlashSheet by ProHarnessBridge.showSlashSheet.collectAsState()
    val activeUtilitySheet by ProHarnessBridge.activeUtilitySheet.collectAsState()
    val skydiveIssue by ProHarnessBridge.skydiveIssue.collectAsState()
    val isFullAuto = policyTier == PolicyTier.FULL_AUTO
    val breathAlpha = rememberBreathingAlpha(active = isFullAuto, minAlpha = 0.35f, maxAlpha = 1f)
    val imeOpen = WindowInsets.isImeVisible
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var rootAvailable by remember { mutableStateOf(false) }
    var pinnedTick by remember { mutableIntStateOf(0) }
    var memoryRefreshKey by remember { mutableIntStateOf(0) }

    // Silent one-time backfill from existing Room history so Star Graph & Brain X-Ray come alive automatically.
    LaunchedEffect(chatRepository) {
        if (chatRepository != null) {
            val stats = hub.memoryV2.stats()
            if ((stats["transcripts"] ?: 0) == 0 || !hub.traceStore.hasAnyTraces()) {
                MinisProHistoryBackfill.run(chatRepository, hub)
                memoryRefreshKey++
            } else if (hub.traceStore.liveNodes.value.isEmpty()) {
                hub.traceStore.listSessionsWithTraces().firstOrNull()?.let { (sid, _) ->
                    hub.traceStore.bindSession(sid)
                }
            }
        }
    }

    LaunchedEffect(activeTab) {
        if (activeTab == 2 && hub.traceStore.liveNodes.value.isEmpty()) {
            hub.traceStore.listSessionsWithTraces().firstOrNull()?.let { (sid, _) ->
                hub.traceStore.bindSession(sid)
            }
        }
    }

    LaunchedEffect(showSlashSheet) {
        if (showSlashSheet) {
            rootAvailable = RootShellManager.detect(forceRefresh = true).available
        }
    }

    LaunchedEffect(Unit) {
        ProHarnessBridge.navEvents.collect { route ->
            onNavigateRoute(route)
        }
    }

    val tabs = remember {
        listOf(
            WorkbenchTab("对话", Icons.Rounded.Forum, { MinisProColors.accent }),
            WorkbenchTab("星图", Icons.Rounded.Hub, { MinisProColors.memory }),
            WorkbenchTab("大脑", Icons.Rounded.Psychology, { MinisProColors.brain }),
            WorkbenchTab("控制台", Icons.Rounded.Tune, { if (isFullAuto) MinisProColors.danger else MinisProColors.accent }),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MinisProColors.pageBg),
    ) {
        val dockClearance = if (imeOpen) Modifier else Modifier.navigationBarsPadding().padding(bottom = 128.dp)
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                val forward = targetState > initialState
                (fadeIn(MinisMotion.effectsCrisp()) + slideInHorizontally(MinisMotion.spatialSmooth()) { if (forward) it / 10 else -it / 10 }) togetherWith
                    (fadeOut(MinisMotion.effectsCrisp()) + slideOutHorizontally(MinisMotion.spatialSmooth()) { if (forward) -it / 10 else it / 10 })
            },
            modifier = Modifier.fillMaxSize(),
            label = "workbenchTabs",
        ) { tab ->
            when (tab) {
                0 -> Box(Modifier.fillMaxSize().then(dockClearance)) {
                    chatHomeContent()
                }
                1 -> Box(Modifier.fillMaxSize().padding(bottom = 78.dp)) {
                    val backfillAction: (suspend () -> String)? = if (chatRepository != null) {
                        {
                            val s = MinisProHistoryBackfill.run(chatRepository, hub)
                            memoryRefreshKey++
                            "已同步 ${s.sessionsScanned} 个会话 · ${s.transcriptsIndexed} 条原话 · ${s.factsCreated} 条事实 · ${s.traceNodesImported} 个思考节点"
                        }
                    } else null
                    MemoryHubScreen(
                        hub = hub,
                        onBack = { activeTab = 0 },
                        showBackButton = false,
                        externalRefreshKey = memoryRefreshKey,
                        onBackfillHistory = backfillAction,
                    )
                }
                2 -> Box(Modifier.fillMaxSize().padding(bottom = 78.dp)) {
                    val sessionChoices = remember(liveTraceNodes) { hub.traceStore.listSessionsWithTraces() }
                    BrainXRayScreen(
                        nodes = liveTraceNodes,
                        onBack = { activeTab = 0 },
                        showBackButton = false,
                        availableSessions = sessionChoices,
                        onSelectSession = { sid -> hub.traceStore.bindSession(sid) },
                    )
                }
                else -> Box(Modifier.fillMaxSize().padding(bottom = 78.dp)) {
                    ProControlCenterScreen(
                        hub = hub,
                        onNavigateRoute = onNavigateRoute,
                        onJumpToMemory = { activeTab = 1 },
                        onJumpToBrain = { activeTab = 2 },
                    )
                }
            }
        }

        // Sleek floating quick-action strip right above the dock on Tab 0 (`对话`)
        AnimatedVisibility(
            visible = !imeOpen && activeTab == 0,
            enter = slideInVertically(MinisMotion.spatialSmooth()) { it / 2 } + fadeIn(MinisMotion.effectsCrisp()),
            exit = slideOutVertically(MinisMotion.spatialSmooth()) { it / 2 } + fadeOut(MinisMotion.effectsCrisp()),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 82.dp),
        ) {
            val haptics = rememberMinisHaptics()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minisLiquidGlass(shape = RoundedCornerShape(22.dp), elevation = 10.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) {
                    WorkbenchQuickChip(Icons.Rounded.Smartphone, "Skydive", MinisProColors.accent, Modifier.weight(1f)) {
                        haptics.tick()
                        ProHarnessBridge.handleSlashCommand("skydive", context, "workbench")
                    }
                }
                WorkbenchQuickChip(Icons.Rounded.Security, "Root箱", MinisProColors.success, Modifier.weight(1f)) {
                    haptics.tick()
                    ProHarnessBridge.handleSlashCommand("root", context, "workbench")
                }
                WorkbenchQuickChip(Icons.Rounded.Tune, "命令", MinisProColors.brain, Modifier.weight(1f)) {
                    haptics.tick()
                    ProHarnessBridge.openSlashSheet()
                }
                WorkbenchQuickChip(Icons.Rounded.Terminal, "终端", MinisProColors.warning, Modifier.weight(1f)) {
                    haptics.tick()
                    onNavigateRoute(Routes.terminal())
                }
            }
        }

        // Floating Liquid Glass 4-Tab Pill Dock
        AnimatedVisibility(
            visible = !imeOpen,
            enter = slideInVertically(MinisMotion.spatialSmooth()) { it } + fadeIn(MinisMotion.effectsCrisp()),
            exit = slideOutVertically(MinisMotion.spatialSmooth()) { it } + fadeOut(MinisMotion.effectsCrisp()),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            val haptics = rememberMinisHaptics()
            val dockShape = RoundedCornerShape(30.dp)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .minisLiquidGlass(
                        shape = dockShape,
                        borderColor = if (isFullAuto) MinisProColors.dangerBorder.copy(alpha = breathAlpha) else MinisProColors.hairline,
                        borderWidth = if (isFullAuto) 1.dp else 0.8.dp,
                        elevation = 16.dp,
                    )
                    .padding(5.dp),
            ) {
                val segW = maxWidth / tabs.size
                val thumbX by animateDpAsState(
                    targetValue = segW * activeTab,
                    animationSpec = MinisMotion.spatialSnappy(),
                    label = "dockThumbX",
                )
                val activeAccent = tabs[activeTab].accent()
                Box(
                    modifier = Modifier
                        .offset(x = thumbX)
                        .width(segW)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(activeAccent.copy(alpha = if (MinisProColors.isDark) 0.22f else 0.13f))
                        .border(0.6.dp, activeAccent.copy(alpha = 0.25f), RoundedCornerShape(24.dp)),
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { idx, tab ->
                        val selected = idx == activeTab
                        val tabColor = tab.accent()
                        val tint by animateColorAsState(
                            targetValue = if (selected) tabColor else MinisProColors.textSecondary,
                            animationSpec = MinisMotion.effectsCrisp(),
                            label = "dockTint",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (idx != activeTab) {
                                        haptics.tick()
                                        activeTab = idx
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp),
                                )
                                if (idx == 3 && isFullAuto) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .align(Alignment.TopEnd)
                                            .offset(x = 3.dp, y = (-2).dp)
                                            .graphicsLayer { alpha = breathAlpha }
                                            .background(MinisProColors.dangerSolid, CircleShape),
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    // Workbench-level overlays so quick strip & control center actions work immediately!
    if (showSlashSheet) {
        val pinnedIds = remember(pinnedTick) { hub.pinnedSlashIds() }
        SlashCommandPickerSheet(
            pinnedIds = pinnedIds,
            rootAvailable = rootAvailable,
            onDismiss = { ProHarnessBridge.closeSlashSheet() },
            onSelect = { spec ->
                ProHarnessBridge.closeSlashSheet()
                when (spec.id) {
                    "memory", "recall" -> activeTab = 1
                    "brain" -> activeTab = 2
                    else -> if (!ProHarnessBridge.handleSlashCommand(spec.id, context, "workbench")) {
                        Toast.makeText(context, "请在对话内使用 /${spec.command}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onTogglePin = { id ->
                hub.togglePinnedSlash(id)
                pinnedTick++
            },
        )
    }

    when (activeUtilitySheet) {
        ProHarnessBridge.UtilitySheet.ROOT_TOOLBOX, ProHarnessBridge.UtilitySheet.FREEZE_APP -> {
            RootToolboxSheet(
                hub = hub,
                sessionId = "workbench",
                focusFreeze = activeUtilitySheet == ProHarnessBridge.UtilitySheet.FREEZE_APP,
                onOpenTerminal = { onNavigateRoute(Routes.terminal()) },
                onDismiss = { ProHarnessBridge.closeUtilitySheet() },
            )
        }
        ProHarnessBridge.UtilitySheet.AUDIT_HOOKS -> ProAuditSheet(hub = hub, onDismiss = { ProHarnessBridge.closeUtilitySheet() })
        ProHarnessBridge.UtilitySheet.STEPS, ProHarnessBridge.UtilitySheet.ARTIFACTS -> ProWorkspaceSheet(
            hub = hub,
            sessionId = "workbench",
            focusArtifacts = activeUtilitySheet == ProHarnessBridge.UtilitySheet.ARTIFACTS,
            onDismiss = { ProHarnessBridge.closeUtilitySheet() },
        )
        ProHarnessBridge.UtilitySheet.DIFF, ProHarnessBridge.UtilitySheet.REWIND -> ProSnapshotsSheet(
            sessionId = "workbench",
            focusRewind = activeUtilitySheet == ProHarnessBridge.UtilitySheet.REWIND,
            onDismiss = { ProHarnessBridge.closeUtilitySheet() },
        )
        ProHarnessBridge.UtilitySheet.NONE -> Unit
    }

    if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) {
        skydiveIssue?.let { issue ->
            SkyDiveIssueDialog(issue = issue, onDismiss = { ProHarnessBridge.dismissSkydiveIssue() })
        }
    }
}

@Composable
private fun WorkbenchQuickChip(
    icon: ImageVector,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = if (MinisProColors.isDark) 0.16f else 0.10f))
            .springPress(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MinisProColors.textPrimary,
            maxLines = 1,
        )
    }
}
