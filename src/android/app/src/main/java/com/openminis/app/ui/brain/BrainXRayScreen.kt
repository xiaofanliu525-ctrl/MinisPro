package com.openminis.app.ui.brain

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minispro.core.thinking.ThinkingTraceGraph
import com.minispro.core.thinking.ThinkingTraceNode
import com.minispro.core.thinking.TraceNodeKind
import com.openminis.app.ui.components.glassTopBarColors
import com.openminis.app.ui.components.rememberIosBounceOverscrollEffect
import com.openminis.app.ui.motion.GlassCategoryStrip
import com.openminis.app.ui.motion.MinisMotion
import com.openminis.app.ui.motion.MinisProColors
import com.openminis.app.ui.motion.minisLiquidGlass
import com.openminis.app.ui.motion.rememberBreathingAlpha
import com.openminis.app.ui.motion.rememberFlowPhase
import com.openminis.app.ui.motion.rememberMinisHaptics
import com.openminis.app.ui.motion.springPress
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Quiet progressive-disclosure thought accordion for chat bubbles (2026 AI UX standard):
 * - Collapsed: single calm pill showing duration & step summary with subtle breathing dot
 * - Tap once: expands mini vertical timeline right inline with spatial spring
 * - Tap "全景透视": launches full-screen Brain X-Ray
 */
@Composable
fun InlineThoughtFlowCard(
    nodes: List<ThinkingTraceNode>,
    onOpenFullXRay: () -> Unit,
    modifier: Modifier = Modifier,
    isLive: Boolean = false,
) {
    if (nodes.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val haptics = rememberMinisHaptics()
    val graph = remember(nodes) { ThinkingTraceGraph(nodes) }
    val summary = remember(nodes) { graph.compactSummaryZh() }
    val totalMs = remember(nodes) { nodes.sumOf { it.durationMs } }
    val breath = rememberBreathingAlpha(active = isLive, minAlpha = 0.35f, maxAlpha = 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MinisProColors.brainBg)
            .border(0.7.dp, MinisProColors.brain.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
            .animateContentSize(MinisMotion.sizeSpring())
            .clickable {
                haptics.tick()
                expanded = !expanded
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer { alpha = breath }
                    .background(MinisProColors.brain, CircleShape),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isLive) "思考中 · $summary" else "已思考 ${totalMs}ms · $summary",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MinisProColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "全景",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MinisProColors.brain,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        haptics.tick()
                        onOpenFullXRay()
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MinisProColors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                nodes.takeLast(5).forEach { n ->
                    val (_, col) = nodeVisual(n.kind)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).background(col, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = n.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MinisProColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${n.durationMs}ms",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MinisProColors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-screen Brain X-Ray visualizer ("Living Thought River" redesign):
 * - Proportional duration/cost heatmap strip (tap segment to jump straight to that node)
 * - Dark-mode safe subtle crimson halo on slowest / costliest hotspot steps
 * - Flowing luminous timeline beam with spatial spring verbatim `reasoning_content` expansion
 * - One-tap copy of full reasoning text
 * - Magnetic playback scrubber + auto-play (`1x / 2x`)
 * - Dual-branch side-by-side compare mode when `/branch` exists
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BrainXRayScreen(
    nodes: List<ThinkingTraceNode>,
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    availableSessions: List<Pair<String, Int>> = emptyList(),
    onSelectSession: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = rememberMinisHaptics()
    val bounce = rememberIosBounceOverscrollEffect()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val branches = remember(nodes) { nodes.map { it.branchId }.distinct().ifEmpty { listOf("main") } }
    var selectedBranchIdx by remember { mutableIntStateOf(0) }
    val selectedBranch = branches.getOrElse(selectedBranchIdx) { "main" }
    var compareMode by remember { mutableStateOf(false) }

    val graph = remember(nodes) { ThinkingTraceGraph(nodes) }
    val branchNodes = remember(nodes, selectedBranch) { graph.forBranch(selectedBranch) }
    val hotspots = remember(nodes, selectedBranch) { graph.hotspots(selectedBranch) }

    var replayFrac by remember { mutableFloatStateOf(1f) }
    var isPlaying by remember { mutableStateOf(false) }
    var playSpeed by remember { mutableIntStateOf(1) }
    var lastBucket by remember { mutableIntStateOf(-1) }
    var expandedNodeId by remember { mutableStateOf<String?>(null) }
    var flashedNodeId by remember { mutableStateOf<String?>(null) }
    val flowPhase = rememberFlowPhase(active = isPlaying || branchNodes.isNotEmpty(), periodMs = 2400)

    LaunchedEffect(isPlaying, playSpeed, branchNodes.size) {
        if (!isPlaying || branchNodes.isEmpty()) return@LaunchedEffect
        if (replayFrac >= 0.99f) replayFrac = 0f
        while (isPlaying && replayFrac < 1f) {
            delay((550L / playSpeed).coerceAtLeast(180L))
            val step = 1f / branchNodes.size.coerceAtLeast(1)
            replayFrac = (replayFrac + step).coerceAtMost(1f)
            haptics.tick()
            if (replayFrac >= 1f) isPlaying = false
        }
    }

    val visibleCount = (branchNodes.size * replayFrac).toInt().coerceAtLeast(if (branchNodes.isEmpty()) 0 else 1)
    val shown = branchNodes.take(visibleCount)

    Scaffold(
        containerColor = MinisProColors.pageBg,
        topBar = {
            TopAppBar(
                colors = glassTopBarColors(),
                title = {
                    Text(
                        text = "思考透视",
                        fontWeight = FontWeight.Bold,
                        color = MinisProColors.textPrimary,
                    )
                },
                navigationIcon = {
                    if (showBackButton) {
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (MinisProColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                .springPress { onBack() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                                tint = MinisProColors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
                actions = {
                    if (availableSessions.size > 1 && onSelectSession != null) {
                        var menuOpen by remember { mutableStateOf(false) }
                        Box {
                            Box(
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MinisProColors.brainBg)
                                    .springPress { menuOpen = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("切换会话 (${availableSessions.size})", style = MaterialTheme.typography.labelSmall, color = MinisProColors.brain, fontWeight = FontWeight.SemiBold)
                            }
                            androidx.compose.material3.DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                availableSessions.forEach { (sid, cnt) ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text("${sid.take(12)} · $cnt 节点") },
                                        onClick = { menuOpen = false; onSelectSession(sid) },
                                    )
                                }
                            }
                        }
                    }
                    if (branches.size > 1) {
                        Box(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (compareMode) MinisProColors.brainBg else Color.Transparent)
                                .border(0.75.dp, if (compareMode) MinisProColors.brain.copy(alpha = 0.45f) else MinisProColors.hairline, RoundedCornerShape(14.dp))
                                .springPress { haptics.tick(); compareMode = !compareMode }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.CompareArrows, null, tint = if (compareMode) MinisProColors.brain else MinisProColors.textSecondary, modifier = Modifier.size(16.dp))
                                Text("对比", style = MaterialTheme.typography.labelSmall, color = if (compareMode) MinisProColors.brain else MinisProColors.textSecondary)
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (branchNodes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(28.dp), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(MinisProColors.cardBg)
                        .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(26.dp))
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier.size(56.dp).background(MinisProColors.brainBg, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Psychology, null, tint = MinisProColors.brain, modifier = Modifier.size(28.dp))
                    }
                    Text("当前会话还没有思考轨迹", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
                    Text(
                        text = "发一条任务后，这里会实时串起输入观察、真实思考原文、工具调用、报错改道和复核自检。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MinisProColors.textSecondary,
                        lineHeight = 20.sp,
                    )
                }
            }
            return@Scaffold
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                // Top Proportional Heatmap & Metrics Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MinisProColors.cardBg)
                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(22.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MetricChip("总耗时", "${hotspots.totalDurationMs} ms", MinisProColors.accent)
                    MetricChip("Token", "${hotspots.totalTokens}", MinisProColors.brain)
                    MetricChip("改道", "${hotspots.recoveryCount} 次", if (hotspots.recoveryCount > 0) MinisProColors.warning else MinisProColors.success)
                }

                // Proportional duration heatmap bar (tap segment to jump straight to that step)
                val totalDur = hotspots.totalDurationMs.coerceAtLeast(1L)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MinisProColors.hairline),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    branchNodes.forEachIndexed { idx, node ->
                        val (_, col) = nodeVisual(node.kind)
                        val weight = (node.durationMs.toFloat() / totalDur.toFloat()).coerceAtLeast(0.06f)
                        Box(
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxHeight()
                                .background(col.copy(alpha = if (idx < visibleCount) 0.9f else 0.2f))
                                .clickable {
                                    haptics.tick()
                                    replayFrac = 1f
                                    expandedNodeId = node.id
                                    flashedNodeId = node.id
                                    scope.launch { listState.animateScrollToItem(idx) }
                                },
                        )
                    }
                }

                // Hotspot summary badges (only shown when real non-zero metrics exist)
                val showSlow = (hotspots.slowestNode?.durationMs ?: 0L) > 0L
                val showCost = (hotspots.costliestNode?.tokensUsed ?: 0) > 0
                if (showSlow || showCost) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showSlow) hotspots.slowestNode?.let { s ->
                            Text(
                                text = "最慢：${s.title.take(10)} (${s.durationMs}ms)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MinisProColors.danger,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MinisProColors.dangerBg)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        if (showCost) hotspots.costliestNode?.let { c ->
                            Text(
                                text = "最贵：${c.title.take(10)} (${c.tokensUsed}t)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MinisProColors.warning,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MinisProColors.warningBg)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            if (branches.size > 1 && !compareMode) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    GlassCategoryStrip(
                        labels = branches.map { "分支 $it" },
                        selectedIndex = selectedBranchIdx,
                        onSelect = { selectedBranchIdx = it },
                        accentColor = MinisProColors.brain,
                    )
                }
            }

            // Main content: either dual-branch comparison or luminous thought river
            if (compareMode && branches.size > 1) {
                val otherBranch = branches.firstOrNull { it != selectedBranch } ?: selectedBranch
                val listA = graph.forBranch(selectedBranch)
                val listB = graph.forBranch(otherBranch)
                Row(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BranchColumn("分支 $selectedBranch", listA, Modifier.weight(1f))
                    BranchColumn("分支 $otherBranch", listB, Modifier.weight(1f))
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).overscroll(bounce),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(shown, key = { _, n -> n.id }) { idx, node ->
                        val isSlowHot = node.id == hotspots.slowestNode?.id && hotspots.slowestNode?.durationMs ?: 0L > 0L
                        val isCostHot = node.id == hotspots.costliestNode?.id && hotspots.costliestNode?.tokensUsed ?: 0 > 0
                        val isHot = isSlowHot || isCostHot
                        val isFlashed = flashedNodeId == node.id
                        val (icon, nodeColor) = nodeVisual(node.kind)
                        val expanded = expandedNodeId == node.id
                        val cardBorder by animateColorAsState(
                            targetValue = when {
                                isFlashed -> nodeColor
                                isSlowHot -> MinisProColors.dangerBorder
                                isCostHot -> MinisProColors.warning.copy(alpha = 0.5f)
                                else -> MinisProColors.hairline
                            },
                            animationSpec = MinisMotion.effectsCrisp(),
                            label = "nodeBorder",
                        )

                        Row(modifier = Modifier.fillMaxWidth()) {
                            // Luminous flowing timeline rail
                            Box(
                                modifier = Modifier.width(26.dp).padding(top = 12.dp),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                if (idx < shown.lastIndex) {
                                    Canvas(modifier = Modifier.width(4.dp).height(64.dp).padding(top = 12.dp)) {
                                        drawLine(
                                            color = nodeColor.copy(alpha = 0.25f),
                                            start = Offset(size.width / 2f, 0f),
                                            end = Offset(size.width / 2f, size.height),
                                            strokeWidth = 3f,
                                        )
                                        val beamY = size.height * flowPhase
                                        drawLine(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, nodeColor, Color.Transparent),
                                                startY = (beamY - 18f).coerceAtLeast(0f),
                                                endY = (beamY + 18f).coerceAtMost(size.height),
                                            ),
                                            start = Offset(size.width / 2f, 0f),
                                            end = Offset(size.width / 2f, size.height),
                                            strokeWidth = 4f,
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .background(nodeColor.copy(alpha = 0.18f), CircleShape)
                                        .border(1.2.dp, nodeColor, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(icon, null, tint = nodeColor, modifier = Modifier.size(12.dp))
                                }
                            }
                            Spacer(Modifier.width(8.dp))

                            // Node card (dark-mode safe!)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isSlowHot) MinisProColors.dangerBg else MinisProColors.cardBg)
                                    .border(if (isHot || isFlashed) 1.dp else 0.75.dp, cardBorder, RoundedCornerShape(18.dp))
                                    .animateContentSize(MinisMotion.sizeSpring())
                                    .clickable {
                                        haptics.tick()
                                        flashedNodeId = null
                                        expandedNodeId = if (expanded) null else node.id
                                    }
                                    .padding(13.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = node.kind.labelZh,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = nodeColor,
                                    )
                                    if (isHot) {
                                        Spacer(Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(if (isSlowHot) MinisProColors.dangerBg else MinisProColors.warningBg, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        ) {
                                            Text(
                                                text = if (isSlowHot) "最慢" else "最贵",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSlowHot) MinisProColors.danger else MinisProColors.warning,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = "${node.durationMs}ms" + if (node.tokensUsed > 0) " · ${node.tokensUsed}t" else "",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MinisProColors.textSecondary,
                                    )
                                }
                                Text(
                                    text = node.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MinisProColors.textPrimary,
                                )
                                val showFull = expanded || node.content.length <= 120
                                if (node.content.isNotBlank()) {
                                    Text(
                                        text = if (showFull) node.content else node.content.take(120) + "…",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = if (node.kind == TraceNodeKind.TOOL_CALL) FontFamily.Monospace else FontFamily.Default,
                                            lineHeight = 19.sp,
                                        ),
                                        color = MinisProColors.textSecondary,
                                    )
                                }
                                if (expanded && node.content.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (MinisProColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                                .springPress {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("reasoning", node.content))
                                                    haptics.confirm()
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, null, tint = MinisProColors.textSecondary, modifier = Modifier.size(13.dp))
                                            Text("复制原文", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Floating Liquid Glass Playback Scrubber
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minisLiquidGlass(shape = RoundedCornerShape(24.dp), elevation = 14.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MinisProColors.brain)
                        .springPress {
                            haptics.tick()
                            isPlaying = !isPlaying
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "暂停回放" else "播放回放",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Slider(
                    value = replayFrac,
                    onValueChange = { v ->
                        isPlaying = false
                        replayFrac = v
                        val b = (v * branchNodes.size).toInt()
                        if (b != lastBucket) {
                            lastBucket = b
                            haptics.tick()
                        }
                    },
                    modifier = Modifier.weight(1f).height(28.dp),
                    thumb = {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .background(Color.White, CircleShape)
                                .border(2.5.dp, MinisProColors.brain, CircleShape),
                        )
                    },
                    track = { sliderState ->
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            modifier = Modifier.height(4.dp),
                            drawStopIndicator = null,
                            thumbTrackGapSize = 2.dp,
                            colors = SliderDefaults.colors(
                                thumbColor = MinisProColors.brain,
                                activeTrackColor = MinisProColors.brain,
                                inactiveTrackColor = MinisProColors.brainBg,
                            ),
                        )
                    },
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MinisProColors.brainBg)
                        .springPress {
                            haptics.tick()
                            playSpeed = if (playSpeed == 1) 2 else 1
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "${playSpeed}x · $visibleCount/${branchNodes.size}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.SemiBold,
                        color = MinisProColors.brain,
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun BranchColumn(title: String, nodes: List<ThinkingTraceNode>, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MinisProColors.brain)
        }
        itemsIndexed(nodes, key = { _, n -> n.id }) { _, n ->
            val (_, col) = nodeVisual(n.kind)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MinisProColors.cardBg)
                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(n.kind.labelZh, style = MaterialTheme.typography.labelSmall, color = col, fontWeight = FontWeight.Bold)
                Text(n.title, style = MaterialTheme.typography.labelMedium, color = MinisProColors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${n.durationMs}ms", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun nodeVisual(kind: TraceNodeKind): Pair<ImageVector, Color> = when (kind) {
    TraceNodeKind.OBSERVE -> Icons.Rounded.Visibility to MinisProColors.accent
    TraceNodeKind.THOUGHT -> Icons.Rounded.Psychology to MinisProColors.brain
    TraceNodeKind.DECISION -> Icons.Rounded.ForkRight to MinisProColors.memory
    TraceNodeKind.TOOL_CALL -> Icons.Rounded.Build to MinisProColors.accent
    TraceNodeKind.RECOVERY -> Icons.Rounded.WarningAmber to MinisProColors.warning
    TraceNodeKind.VERIFY -> Icons.Rounded.CheckCircle to MinisProColors.success
}
