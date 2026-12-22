package com.openminis.app.ui.memory

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.minispro.core.memory.BiTemporalFact
import com.minispro.core.memory.BiTemporalMemoryCore
import com.minispro.core.memory.MemoryEdge
import com.minispro.core.memory.MemoryEntityNode
import com.minispro.core.memory.MemoryFactStatus
import com.openminis.app.experience.ExperienceDraft
import com.openminis.app.memory.v2.HybridRecallResult
import com.openminis.app.memory.v2.MemoryV2Store
import com.openminis.app.memory.v2.VisualMemoryItem
import com.openminis.app.pro.ProHarnessHub
import com.openminis.app.ui.components.glassTopBarColors
import com.openminis.app.ui.components.rememberIosBounceOverscrollEffect
import com.openminis.app.ui.motion.GlassSegmentedControl
import com.openminis.app.ui.motion.MinisMotion
import com.openminis.app.ui.motion.MinisProColors
import com.openminis.app.ui.motion.minisLiquidGlass
import com.openminis.app.ui.motion.rememberMinisHaptics
import com.openminis.app.ui.motion.springPress
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * MinisPro Memory Hub — Liquid Glass × 3D Cosmic Star Sphere redesign:
 * 1. 星图 (True 3D spherical force-directed graph, cached TextLayouts, 0-alloc orbs,
 *         1-finger 3D orbit with inertia, 2-finger pinch up to 10x + pan, double-tap zoom,
 *         depth-sorted Painter's rendering, floating glass time-travel slider & inspector)
 * 2. 时间轴 (Chronological bi-temporal fact timeline with haptic slider ticks & pin/delete)
 * 3. 相册 (2-column visual memory gallery with Coil thumbnails & tap-to-zoom preview)
 * 4. 体检 (Animated circular health ring gauge, recall score explainer & swipe-to-promote drafts)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryHubScreen(
    hub: ProHarnessHub,
    onBack: () -> Unit,
    onJumpToSession: (String) -> Unit = {},
    showBackButton: Boolean = true,
    externalRefreshKey: Int = 0,
    onBackfillHistory: (suspend () -> String)? = null,
) {
    var tab by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var syncing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val store: MemoryV2Store = hub.memoryV2

    val allFacts = remember(refreshTick, externalRefreshKey) { store.listFacts(includeSuperseded = true) }
    val entities = remember(refreshTick, externalRefreshKey) { store.listEntities() }
    val edges = remember(refreshTick, externalRefreshKey) { store.listEdges() }
    val visuals = remember(refreshTick, externalRefreshKey) { store.listVisualItems() }
    val stats = remember(refreshTick, externalRefreshKey) { store.stats() }
    val drafts = remember(refreshTick, externalRefreshKey) { hub.experienceDistiller.listPendingDrafts() }

    val triggerBackfill: (() -> Unit)? = onBackfillHistory?.let { runner ->
        {
            if (!syncing) {
                syncing = true
                scope.launch {
                    val msg = runCatching { runner() }.getOrElse { "导入失败：${it.message}" }
                    refreshTick++
                    syncing = false
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        containerColor = MinisProColors.pageBg,
        topBar = {
            TopAppBar(
                colors = glassTopBarColors(),
                title = {
                    Text(
                        text = "记忆星图",
                        fontWeight = FontWeight.Bold,
                        color = MinisProColors.textPrimary,
                    )
                },
                actions = {
                    if (triggerBackfill != null) {
                        Box(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MinisProColors.memoryBg)
                                .border(0.7.dp, MinisProColors.memory.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .springPress { triggerBackfill() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (syncing) "同步中…" else "导入历史",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MinisProColors.memory,
                            )
                        }
                    }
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
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                GlassSegmentedControl(
                    labels = listOf("星图", "时间轴", "相册", "体检"),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                    accentColor = MinisProColors.memory,
                )
            }
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    fadeIn(MinisMotion.effectsCrisp()) togetherWith fadeOut(MinisMotion.effectsCrisp())
                },
                modifier = Modifier.weight(1f),
                label = "memoryTabContent",
            ) { activeTab ->
                when (activeTab) {
                    0 -> StarGraphTab(entities, edges, allFacts, onJumpToSession, onAction = triggerBackfill, actionLabel = "导入历史对话生成星图")
                    1 -> TimeTravelTab(
                        facts = allFacts,
                        onPin = { f -> store.togglePinFact(f.id, !f.pinned); refreshTick++ },
                        onDelete = { f -> store.deleteFact(f.id); refreshTick++ },
                        onJumpToSession = onJumpToSession,
                        onAction = triggerBackfill,
                    )
                    2 -> VisualGalleryTab(visuals)
                    3 -> HealthAndDebugTab(
                        stats = stats,
                        drafts = drafts,
                        onTestRecall = { q -> store.hybridRecall(q) },
                        onPromoteDraft = { id -> hub.experienceDistiller.promoteToSkill(id); refreshTick++ },
                        onDismissDraft = { id -> hub.experienceDistiller.dismissDraft(id); refreshTick++ },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StarGraphTab(
    entities: List<MemoryEntityNode>,
    edges: List<MemoryEdge>,
    facts: List<BiTemporalFact>,
    onJumpToSession: (String) -> Unit,
    onAction: (() -> Unit)? = null,
    actionLabel: String = "立即导入历史",
) {
    if (entities.isEmpty()) {
        EmptyGlassState(
            icon = Icons.Rounded.Hub,
            accent = MinisProColors.memory,
            title = "星图还是空的",
            subtitle = "平时对话不乱烧钱抽取关系网。\n执行 /consolidate 或点下方按钮即可从历史对话立即聚成可旋转的 3D 星图。",
            onAction = onAction,
            actionLabel = actionLabel,
        )
        return
    }

    val haptics = rememberMinisHaptics()
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    val isDark = MinisProColors.isDark
    val memoryAccent = MinisProColors.memory
    val primaryTextCol = MinisProColors.textPrimary
    val secondaryTextCol = MinisProColors.textSecondary
    val nodeColors = remember(isDark) {
        mapOf(
            "person" to if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
            "project" to if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5),
            "app" to if (isDark) Color(0xFF34D399) else Color(0xFF059669),
            "tool" to if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
            "place" to if (isDark) Color(0xFFF472B6) else Color(0xFFDB2777),
        )
    }

    val n = entities.size
    val indexById = remember(entities) {
        entities.mapIndexed { idx, e -> e.id to idx }.toMap()
    }
    val degreeArr = remember(entities, edges) {
        IntArray(entities.size).also { arr ->
            edges.forEach { e ->
                indexById[e.subjectId]?.let { arr[it]++ }
                indexById[e.objectId]?.let { arr[it]++ }
            }
        }
    }
    val edgeSubIdx = remember(entities, edges) {
        IntArray(edges.size) { indexById[edges[it].subjectId] ?: -1 }
    }
    val edgeObjIdx = remember(entities, edges) {
        IntArray(edges.size) { indexById[edges[it].objectId] ?: -1 }
    }
    val topHubRank = remember(entities, degreeArr) {
        val sorted = entities.indices.sortedByDescending { degreeArr[it] }
        BooleanArray(entities.size).also { hubs ->
            sorted.take(18).forEach { hubs[it] = true }
        }
    }

    // Pre-compute static 3D spherical force-directed coordinates once in pure FloatArrays (zero frame lag!)
    val sphereRadius = remember(n) {
        when {
            n >= 40 -> 390f
            n >= 18 -> 330f
            else -> 260f
        }
    }
    val coords3D = remember(entities, edges) {
        val px = FloatArray(n)
        val py = FloatArray(n)
        val pz = FloatArray(n)
        val vx = FloatArray(n)
        val vy = FloatArray(n)
        val vz = FloatArray(n)
        val fx = FloatArray(n)
        val fy = FloatArray(n)
        val fz = FloatArray(n)

        // Fibonacci sphere initialization with highest-degree hubs pulled slightly inward
        val golden = PI * (3.0 - sqrt(5.0))
        val orderByDeg = (0 until n).sortedByDescending { degreeArr[it] }
        orderByDeg.forEachIndexed { rank, idx ->
            if (rank == 0 && n > 4) {
                px[idx] = 0f; py[idx] = 0f; pz[idx] = 0f
            } else {
                val t = if (n > 1) rank.toDouble() / (n - 1) else 0.5
                val y = 1.0 - 2.0 * t
                val rRing = sqrt((1.0 - y * y).coerceAtLeast(0.0))
                val theta = golden * rank
                val shellScale = if (rank < (n * 0.22f).toInt().coerceAtLeast(3)) 0.62f else 1.0f
                px[idx] = (cos(theta) * rRing * sphereRadius * shellScale).toFloat()
                py[idx] = (y * sphereRadius * shellScale).toFloat()
                pz[idx] = (sin(theta) * rRing * sphereRadius * shellScale).toFloat()
            }
        }

        val rep = when {
            n >= 40 -> 58000f
            n >= 18 -> 40000f
            else -> 24000f
        }
        val targetLen = sphereRadius * 0.56f
        repeat(92) {
            fx.fill(0f); fy.fill(0f); fz.fill(0f)
            // 3D Coulomb repulsion
            for (i in 0 until n) {
                val ax = px[i]; val ay = py[i]; val az = pz[i]
                for (j in i + 1 until n) {
                    val dx = ax - px[j]
                    val dy = ay - py[j]
                    val dz = az - pz[j]
                    val d2 = dx * dx + dy * dy + dz * dz + 900f
                    val invD = 1f / sqrt(d2)
                    val force = rep / d2
                    val rx = dx * invD * force
                    val ry = dy * invD * force
                    val rz = dz * invD * force
                    fx[i] += rx; fy[i] += ry; fz[i] += rz
                    fx[j] -= rx; fy[j] -= ry; fz[j] -= rz
                }
            }
            // 3D Hooke spring attraction along edges
            for (ei in edges.indices) {
                val a = edgeSubIdx[ei]; val b = edgeObjIdx[ei]
                if (a < 0 || b < 0 || a == b) continue
                val dx = px[b] - px[a]
                val dy = py[b] - py[a]
                val dz = pz[b] - pz[a]
                val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1f)
                val pull = (d - targetLen) * 0.036f
                val ux = (dx / d) * pull
                val uy = (dy / d) * pull
                val uz = (dz / d) * pull
                fx[a] += ux; fy[a] += uy; fz[a] += uz
                fx[b] -= ux; fy[b] -= uy; fz[b] -= uz
            }
            // Gentle spherical centering so outer clusters form a crisp luminous globe
            for (i in 0 until n) {
                val isCore = n > 4 && i == orderByDeg[0]
                val r = sqrt(px[i] * px[i] + py[i] * py[i] + pz[i] * pz[i]).coerceAtLeast(1f)
                val pullK = if (isCore) 0.09f else 0.012f
                fx[i] -= px[i] * pullK
                fy[i] -= py[i] * pullK
                fz[i] -= pz[i] * pullK
                if (!isCore && r > sphereRadius * 0.96f) {
                    val shell = (r - sphereRadius * 0.96f) * 0.06f
                    fx[i] -= (px[i] / r) * shell
                    fy[i] -= (py[i] / r) * shell
                    fz[i] -= (pz[i] / r) * shell
                }
                vx[i] = ((vx[i] + fx[i]) * 0.72f).coerceIn(-28f, 28f)
                vy[i] = ((vy[i] + fy[i]) * 0.72f).coerceIn(-28f, 28f)
                vz[i] = ((vz[i] + fz[i]) * 0.72f).coerceIn(-28f, 28f)
                px[i] += vx[i]; py[i] += vy[i]; pz[i] += vz[i]
            }
        }
        Triple(px, py, pz)
    }
    val worldX = coords3D.first
    val worldY = coords3D.second
    val worldZ = coords3D.third

    // Pre-cache all Chinese TextLayoutResults ONCE so Canvas draw never calls textMeasurer per frame!
    val labelStyle = remember(primaryTextCol) {
        TextStyle(color = primaryTextCol, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
    val edgeLabelStyle = remember(secondaryTextCol) {
        TextStyle(color = secondaryTextCol, fontSize = 9.5.sp)
    }
    val nodeLabelCache = remember(entities, labelStyle) {
        Array(entities.size) { i ->
            textMeasurer.measure(entities[i].name.take(10), style = labelStyle)
        }
    }
    val edgeLabelCache = remember(edges, edgeLabelStyle) {
        val cache = HashMap<String, androidx.compose.ui.text.TextLayoutResult>()
        edges.forEach { e ->
            if (e.predicate.isNotBlank() && e.predicate !in cache) {
                cache[e.predicate] = textMeasurer.measure(e.predicate, style = edgeLabelStyle)
            }
        }
        cache
    }

    // Pre-generate static ambient deep-field dust stars (x, y, z on huge sphere)
    val bgStars = remember {
        val count = 72
        val sx = FloatArray(count)
        val sy = FloatArray(count)
        val sz = FloatArray(count)
        val sr = FloatArray(count)
        val g = PI * (3.0 - sqrt(5.0))
        for (i in 0 until count) {
            val y = 1.0 - 2.0 * (i.toDouble() / (count - 1))
            val rRing = sqrt((1.0 - y * y).coerceAtLeast(0.0))
            val th = g * i * 1.7
            val rad = 520f + (i % 5) * 95f
            sx[i] = (cos(th) * rRing * rad).toFloat()
            sy[i] = (y * rad).toFloat()
            sz[i] = (sin(th) * rRing * rad).toFloat()
            sr[i] = 1.3f + (i % 3) * 0.8f
        }
        listOf(sx, sy, sz, sr)
    }

    // 3D Camera state (stable keys — pointerInput NEVER restarts mid-gesture!)
    val initialZoom = remember(n) {
        when {
            n >= 40 -> 0.92f
            n >= 18 -> 1.05f
            else -> 1.25f
        }
    }
    var zoom by remember(entities.size) { mutableFloatStateOf(initialZoom) }
    var yaw by remember { mutableFloatStateOf(0.45f) }
    var pitch by remember { mutableFloatStateOf(0.28f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var velYaw by remember { mutableFloatStateOf(0f) }
    var velPitch by remember { mutableFloatStateOf(0f) }
    var isTouching by remember { mutableStateOf(false) }

    // Camera animation targets (used when tapping a node, double-tapping, or hitting Reset)
    var animTargetYaw by remember { mutableStateOf<Float?>(null) }
    var animTargetPitch by remember { mutableStateOf<Float?>(null) }
    var animTargetZoom by remember { mutableStateOf<Float?>(null) }
    var animTargetPanX by remember { mutableStateOf<Float?>(null) }
    var animTargetPanY by remember { mutableStateOf<Float?>(null) }

    var selectedEntity by remember { mutableStateOf<MemoryEntityNode?>(null) }
    var timeSlider by remember { mutableFloatStateOf(1f) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val minT = remember(facts, edges) {
        val ft = facts.minOfOrNull { it.validFromMs } ?: System.currentTimeMillis()
        val et = edges.minOfOrNull { it.validFromMs } ?: ft
        minOf(ft, et)
    }
    val maxT = remember(facts, edges) {
        maxOf(System.currentTimeMillis(), (facts.maxOfOrNull { it.validFromMs } ?: 0L) + 1000L)
    }
    val asOfMs = (minT + ((maxT - minT) * timeSlider)).toLong()
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    // 1-hop & 1-2 hop neighborhoods for focused spotlight dimming
    val hop1Neighbors = remember(selectedEntity, edges) {
        val seed = selectedEntity?.id ?: return@remember emptySet<String>()
        val h1 = mutableSetOf(seed)
        edges.forEach { e ->
            if (e.subjectId == seed) h1.add(e.objectId)
            if (e.objectId == seed) h1.add(e.subjectId)
        }
        h1
    }
    val focusedNeighbors = remember(selectedEntity, hop1Neighbors, edges) {
        val seed = selectedEntity?.id ?: return@remember emptySet<String>()
        val hop2 = hop1Neighbors.toMutableSet()
        edges.forEach { e ->
            if (e.subjectId in hop1Neighbors) hop2.add(e.objectId)
            if (e.objectId in hop1Neighbors) hop2.add(e.subjectId)
        }
        hop2
    }

    // Reusable projection scratch buffers (zero allocations per frame!)
    val projX = remember(n) { FloatArray(n) }
    val projY = remember(n) { FloatArray(n) }
    val projZ = remember(n) { FloatArray(n) }
    val projP = remember(n) { FloatArray(n) }
    val nodeRadiusArr = remember(n) { FloatArray(n) }
    val drawOrder = remember(n) { Array(n) { it } }
    val lastCanvasSize = remember { mutableStateOf(Size(1080f, 1800f)) }

    // Event-driven 120Hz camera loop: only runs during focus/zoom/reset transitions or flick inertia (0% CPU when idle!)
    val hasCameraAnimation = animTargetYaw != null || animTargetPitch != null ||
        animTargetZoom != null || animTargetPanX != null || animTargetPanY != null ||
        (!isTouching && (abs(velYaw) > 0.00025f || abs(velPitch) > 0.00025f))
    LaunchedEffect(entities, hasCameraAnimation) {
        if (!hasCameraAnimation) return@LaunchedEffect
        while (true) {
            var keepRunning = false
            withFrameNanos {
                val ty = animTargetYaw
                val tp = animTargetPitch
                val tz = animTargetZoom
                val tpx = animTargetPanX
                val tpy = animTargetPanY
                if (ty != null || tp != null || tz != null || tpx != null || tpy != null) {
                    val k = 0.16f
                    var done = true
                    if (ty != null) {
                        val d = ty - yaw
                        if (abs(d) > 0.002f) { yaw += d * k; done = false } else { yaw = ty; animTargetYaw = null }
                    }
                    if (tp != null) {
                        val d = tp - pitch
                        if (abs(d) > 0.002f) { pitch += d * k; done = false } else { pitch = tp; animTargetPitch = null }
                    }
                    if (tz != null) {
                        val d = tz - zoom
                        if (abs(d) > 0.004f) { zoom += d * k; done = false } else { zoom = tz; animTargetZoom = null }
                    }
                    if (tpx != null) {
                        val d = tpx - panX
                        if (abs(d) > 0.5f) { panX += d * k; done = false } else { panX = tpx; animTargetPanX = null }
                    }
                    if (tpy != null) {
                        val d = tpy - panY
                        if (abs(d) > 0.5f) { panY += d * k; done = false } else { panY = tpy; animTargetPanY = null }
                    }
                    if (done) {
                        animTargetYaw = null; animTargetPitch = null
                        animTargetZoom = null; animTargetPanX = null; animTargetPanY = null
                    } else {
                        keepRunning = true
                    }
                } else if (!isTouching && (abs(velYaw) > 0.00025f || abs(velPitch) > 0.00025f)) {
                    yaw += velYaw
                    pitch = (pitch + velPitch).coerceIn(-1.35f, 1.35f)
                    velYaw *= 0.90f
                    velPitch *= 0.90f
                    if (abs(velYaw) > 0.00025f || abs(velPitch) > 0.00025f) {
                        keepRunning = true
                    } else {
                        velYaw = 0f
                        velPitch = 0f
                    }
                }
            }
            if (!keepRunning) break
        }
    }

    val fov = 1400f
    fun projectAll(cw: Float, ch: Float) {
        val cx = cw / 2f + panX
        val cy = ch / 2f + panY
        val cosY = cos(yaw); val sinY = sin(yaw)
        val cosP = cos(pitch); val sinP = sin(pitch)
        for (i in 0 until n) {
            val x = worldX[i]; val y = worldY[i]; val z = worldZ[i]
            val rx = x * cosY + z * sinY
            val rz1 = -x * sinY + z * cosY
            val ry = y * cosP - rz1 * sinP
            val rz = y * sinP + rz1 * cosP
            val p = fov / (fov - rz).coerceAtLeast(320f)
            projX[i] = cx + rx * p * zoom
            projY[i] = cy + ry * p * zoom
            projZ[i] = rz
            projP[i] = p
        }
    }

    fun focusOnEntity(idx: Int) {
        val x = worldX[idx]; val y = worldY[idx]; val z = worldZ[idx]
        // Orient camera so selected node rotates toward the front (+Z) hemisphere
        val targetY = atan2(-x, z)
        val horiz = hypot(x, z)
        val targetP = atan2(y, horiz.coerceAtLeast(1f)).coerceIn(-1.15f, 1.15f)
        // Shortest angular delta for yaw
        var dy = targetY - yaw
        while (dy > PI) dy -= (2.0 * PI).toFloat()
        while (dy < -PI) dy += (2.0 * PI).toFloat()
        animTargetYaw = yaw + dy
        animTargetPitch = targetP
        animTargetPanX = 0f
        animTargetPanY = -lastCanvasSize.value.height * 0.08f
        if (zoom < 1.55f) animTargetZoom = 1.75f
        velYaw = 0f; velPitch = 0f
    }

    fun resetCamera() {
        animTargetYaw = 0.45f
        animTargetPitch = 0.28f
        animTargetZoom = initialZoom
        animTargetPanX = 0f
        animTargetPanY = 0f
        selectedEntity = null
        velYaw = 0f; velPitch = 0f
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 3D Star Sphere Canvas (clipToBounds keeps zoomed orbs & lines cleanly inside the viewport)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .background(
                    Brush.radialGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF141E2B), Color(0xFF07090F))
                        } else {
                            listOf(Color(0xFFEFF8FF), Color(0xFFE5EDF5))
                        },
                    ),
                ),
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    // Unified multi-touch handler on Canvas itself so sibling glass pills never leak taps into the globe!
                    .pointerInput(entities, edges) {
                    var lastTapMs = 0L
                    var lastTapPos = Offset.Zero
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isTouching = true
                        animTargetYaw = null; animTargetPitch = null
                        animTargetZoom = null; animTargetPanX = null; animTargetPanY = null
                        velYaw = 0f; velPitch = 0f

                        var moved = 0f
                        var wasMultiTouch = false
                        val startMs = System.currentTimeMillis()
                        var prevPos = down.position
                        var lastDx = 0f
                        var lastDy = 0f

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
                                wasMultiTouch = true
                                val zChange = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (zChange != 1f || pan != Offset.Zero) {
                                    val prevZoom = zoom
                                    val nextZoom = (zoom * zChange).coerceIn(0.32f, 10.0f)
                                    val ratio = nextZoom / prevZoom
                                    val cx0 = size.width / 2f
                                    val cy0 = size.height / 2f
                                    // Zoom smoothly toward pinch centroid
                                    panX = (panX + (cx0 - centroid.x)) * ratio - (cx0 - centroid.x) + pan.x
                                    panY = (panY + (cy0 - centroid.y)) * ratio - (cy0 - centroid.y) + pan.y
                                    zoom = nextZoom
                                }
                                event.changes.forEach { it.consume() }
                            } else {
                                val p = pressed.first()
                                val d = p.position - prevPos
                                prevPos = p.position
                                moved += hypot(d.x, d.y)
                                if (moved > 8f && !wasMultiTouch) {
                                    val sensitivity = 0.0052f / zoom.coerceIn(0.7f, 2.5f)
                                    val dyaw = d.x * sensitivity
                                    val dpitch = -d.y * sensitivity
                                    yaw += dyaw
                                    pitch = (pitch + dpitch).coerceIn(-1.35f, 1.35f)
                                    lastDx = dyaw
                                    lastDy = dpitch
                                    p.consume()
                                }
                            }
                        }

                        isTouching = false
                        val elapsed = System.currentTimeMillis() - startMs
                        if (!wasMultiTouch && moved <= 18f && elapsed < 320L) {
                            val now = System.currentTimeMillis()
                            val isDoubleTap = (now - lastTapMs) < 280L &&
                                hypot(down.position.x - lastTapPos.x, down.position.y - lastTapPos.y) < 90f
                            lastTapMs = now
                            lastTapPos = down.position

                            if (isDoubleTap) {
                                haptics.tick()
                                if (zoom > 2.2f) {
                                    resetCamera()
                                } else {
                                    val nextZ = (zoom * 2.4f).coerceIn(1.8f, 10.0f)
                                    val ratio = nextZ / zoom
                                    val cx0 = size.width / 2f
                                    val cy0 = size.height / 2f
                                    animTargetZoom = nextZ
                                    animTargetPanX = (panX + (cx0 - down.position.x)) * ratio - (cx0 - down.position.x)
                                    animTargetPanY = (panY + (cy0 - down.position.y)) * ratio - (cy0 - down.position.y)
                                }
                            } else {
                                projectAll(size.width.toFloat(), size.height.toFloat())
                                // Hit test front-most stars first (descending projected Z)
                                val frontToBack = drawOrder.sortedByDescending { projZ[it] }
                                val hitIdx = frontToBack.firstOrNull { i ->
                                    val hitR = max(44f, nodeRadiusArr[i] + 18f)
                                    hypot(down.position.x - projX[i], down.position.y - projY[i]) <= hitR
                                }
                                if (hitIdx != null) {
                                    haptics.tick()
                                    selectedEntity = entities[hitIdx]
                                    focusOnEntity(hitIdx)
                                } else {
                                    selectedEntity = null
                                }
                            }
                        } else if (!wasMultiTouch && moved > 12f) {
                            // Apply smooth inertial spin momentum
                            velYaw = lastDx.coerceIn(-0.14f, 0.14f)
                            velPitch = lastDy.coerceIn(-0.10f, 0.10f)
                        }
                    }
                },
            ) {
                lastCanvasSize.value = size
                val cw = size.width
                val ch = size.height
                val cx = cw / 2f + panX
                val cy = ch / 2f + panY

                // Subtle deep-field ambient dust stars (0.2x parallax rotation for genuine 3D depth)
                val bgCosY = cos(yaw * 0.22f); val bgSinY = sin(yaw * 0.22f)
                val bgCosP = cos(pitch * 0.22f); val bgSinP = sin(pitch * 0.22f)
                val dustColor = if (isDark) Color.White else Color(0xFF0F766E)
                val bx = bgStars[0]; val by = bgStars[1]; val bz = bgStars[2]; val br = bgStars[3]
                for (i in bx.indices) {
                    val rx = bx[i] * bgCosY + bz[i] * bgSinY
                    val rz1 = -bx[i] * bgSinY + bz[i] * bgCosY
                    val ry = by[i] * bgCosP - rz1 * bgSinP
                    val rz = by[i] * bgSinP + rz1 * bgCosP
                    val p = fov / (fov - rz).coerceAtLeast(320f)
                    val sx = cw / 2f + rx * p * zoom.coerceIn(0.6f, 2.2f)
                    val sy = ch / 2f + ry * p * zoom.coerceIn(0.6f, 2.2f)
                    if (sx < -20f || sx > cw + 20f || sy < -20f || sy > ch + 20f) continue
                    val alpha = (if (isDark) 0.24f else 0.13f) * ((rz + 900f) / 1800f).coerceIn(0.25f, 1f)
                    drawCircle(dustColor.copy(alpha = alpha), radius = br[i], center = Offset(sx, sy))
                }

                // Draw subtle 3D equator + meridian crystal guide rings (rotates with the globe!)
                val cosY = cos(yaw); val sinY = sin(yaw)
                val cosP = cos(pitch); val sinP = sin(pitch)
                val ringColor = if (isDark) Color.White.copy(alpha = 0.065f) else memoryAccent.copy(alpha = 0.11f)
                val segs = 48
                val ringR = sphereRadius * 1.02f
                fun drawGuideRing(axisMode: Int) {
                    var prevX = 0f; var prevY = 0f; var prevZ = 0f
                    for (s in 0..segs) {
                        val a = (2.0 * PI * s / segs).toFloat()
                        val lx: Float; val ly: Float; val lz: Float
                        when (axisMode) {
                            0 -> { lx = cos(a) * ringR; ly = 0f; lz = sin(a) * ringR } // equator
                            else -> { lx = cos(a) * ringR; ly = sin(a) * ringR; lz = 0f } // meridian
                        }
                        val rx = lx * cosY + lz * sinY
                        val rz1 = -lx * sinY + lz * cosY
                        val ry = ly * cosP - rz1 * sinP
                        val rz = ly * sinP + rz1 * cosP
                        val p = fov / (fov - rz).coerceAtLeast(320f)
                        val sx = cx + rx * p * zoom
                        val sy = cy + ry * p * zoom
                        if (s > 0) {
                            val depthFade = ((rz + ringR) / (2f * ringR)).coerceIn(0.2f, 1f)
                            drawLine(
                                color = ringColor.copy(alpha = ringColor.alpha * (0.4f + 0.8f * depthFade)),
                                start = Offset(prevX, prevY),
                                end = Offset(sx, sy),
                                strokeWidth = 1.4f,
                            )
                        }
                        prevX = sx; prevY = sy; prevZ = rz
                    }
                }
                drawGuideRing(0)
                drawGuideRing(1)

                // Project all 3D entities into screen space
                projectAll(cw, ch)
                val zoomNodeScale = zoom.pow(0.45f).coerceIn(0.65f, 2.75f)
                for (i in 0 until n) {
                    val isSel = selectedEntity?.id == entities[i].id
                    val baseR = (if (isSel) 24f else 12.5f) + degreeArr[i].coerceAtMost(8) * 2.1f
                    nodeRadiusArr[i] = baseR * projP[i] * zoomNodeScale
                }

                // Draw 3D edges with depth-based alpha/thickness & time-travel dashed history
                val showEdgeLabels = zoom >= 1.85f || selectedEntity != null
                val dashEff = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                for (ei in edges.indices) {
                    val edge = edges[ei]
                    if (edge.validFromMs > asOfMs && timeSlider < 0.99f) continue
                    val a = edgeSubIdx[ei]; val b = edgeObjIdx[ei]
                    if (a < 0 || b < 0) continue
                    val isExpired = edge.validToMs != null && edge.validToMs!! <= asOfMs
                    val inFocus = selectedEntity == null ||
                        (entities[a].id in focusedNeighbors && entities[b].id in focusedNeighbors)
                    val avgZ = (projZ[a] + projZ[b]) * 0.5f
                    val depthFactor = ((avgZ + sphereRadius) / (2f * sphereRadius)).coerceIn(0.18f, 1f)
                    val baseAlpha = when {
                        !inFocus -> 0.06f
                        isExpired -> 0.34f * depthFactor
                        selectedEntity != null -> 0.72f * (0.45f + 0.55f * depthFactor)
                        else -> (0.14f + 0.36f * depthFactor)
                    }
                    val edgeColor = if (isExpired) {
                        if (isDark) Color(0xFF94A3B8).copy(alpha = baseAlpha) else Color(0xFF64748B).copy(alpha = baseAlpha)
                    } else {
                        memoryAccent.copy(alpha = baseAlpha)
                    }
                    val ax = projX[a]; val ay = projY[a]
                    val bxPt = projX[b]; val byPt = projY[b]
                    if ((ax < -200f && bxPt < -200f) || (ax > cw + 200f && bxPt > cw + 200f)) continue
                    drawLine(
                        color = edgeColor,
                        start = Offset(ax, ay),
                        end = Offset(bxPt, byPt),
                        strokeWidth = (if (inFocus && !isExpired) (1.2f + 1.8f * depthFactor) else 1.1f) * zoom.coerceIn(0.8f, 1.8f),
                        pathEffect = if (isExpired) dashEff else null,
                    )
                    val isDirectFocusEdge = selectedEntity != null &&
                        (entities[a].id == selectedEntity?.id || entities[b].id == selectedEntity?.id)
                    if ((isDirectFocusEdge || (showEdgeLabels && inFocus && depthFactor > 0.55f)) && edge.predicate.isNotBlank()) {
                        val cached = edgeLabelCache[edge.predicate] ?: continue
                        val mx = (ax + bxPt) * 0.5f
                        val my = (ay + byPt) * 0.5f
                        if (mx > -40f && mx < cw + 40f && my > -40f && my < ch + 40f) {
                            drawText(
                                textLayoutResult = cached,
                                topLeft = Offset(mx - cached.size.width / 2f, my - cached.size.height / 2f - 4f),
                                alpha = (0.35f + 0.65f * depthFactor).coerceIn(0.25f, 0.95f),
                            )
                        }
                    }
                }

                // Painter's Algorithm: sort indices back-to-front by projected Z so near stars occlude far stars
                drawOrder.sortBy { projZ[it] }
                for (k in 0 until n) {
                    val i = drawOrder[k]
                    val e = entities[i]
                    val sx = projX[i]; val sy = projY[i]
                    val r = nodeRadiusArr[i]
                    if (sx < -r * 3f || sx > cw + r * 3f || sy < -r * 3f || sy > ch + r * 3f) continue

                    val depthFactor = ((projZ[i] + sphereRadius) / (2f * sphereRadius)).coerceIn(0.2f, 1f)
                    val baseColor = nodeColors[e.type.lowercase()] ?: memoryAccent
                    val isSelected = selectedEntity?.id == e.id
                    val inFocus = selectedEntity == null || e.id in focusedNeighbors
                    val alpha = when {
                        isSelected -> 1f
                        !inFocus -> 0.14f
                        else -> 0.34f + 0.66f * depthFactor
                    }
                    val center = Offset(sx, sy)
                    // Zero-allocation 3-layer glowing 3D orb (outer aura + mid bloom + solid core + specular dot)
                    drawCircle(baseColor.copy(alpha = 0.11f * alpha), radius = r * 2.15f, center = center)
                    drawCircle(baseColor.copy(alpha = 0.24f * alpha), radius = r * 1.42f, center = center)
                    drawCircle(baseColor.copy(alpha = alpha), radius = r, center = center)
                    drawCircle(
                        Color.White.copy(alpha = 0.48f * alpha),
                        radius = (r * 0.28f).coerceAtLeast(1.8f),
                        center = Offset(sx - r * 0.28f, sy - r * 0.28f),
                    )
                    if (isSelected) {
                        drawCircle(
                            color = (if (isDark) Color.White else memoryAccent).copy(alpha = 0.92f),
                            radius = r + 7f,
                            center = center,
                            style = Stroke(width = 3.2f),
                        )
                    }
                }

                // Priority-sorted anti-overlap LOD labels using pre-cached TextLayouts (zero frame allocs!)
                val placedRects = ArrayList<androidx.compose.ui.geometry.Rect>(24)
                val labelOrder = (0 until n).sortedWith(
                    compareByDescending<Int> { selectedEntity?.id == entities[it].id }
                        .thenByDescending { entities[it].id in hop1Neighbors }
                        .thenByDescending { projZ[it] + degreeArr[it] * 35f },
                )
                val pillBg = if (isDark) Color(0xFF141822) else Color.White
                for (i in labelOrder) {
                    val e = entities[i]
                    val sx = projX[i]; val sy = projY[i]
                    val r = nodeRadiusArr[i]
                    if (sx < -60f || sx > cw + 60f || sy < -60f || sy > ch + 60f) continue

                    val isSelected = selectedEntity?.id == e.id
                    val isHop1 = e.id in hop1Neighbors
                    val inFocus = selectedEntity == null || e.id in focusedNeighbors
                    val depthFactor = ((projZ[i] + sphereRadius) / (2f * sphereRadius)).coerceIn(0.2f, 1f)
                    val eligible = when {
                        isSelected -> true
                        selectedEntity != null -> isHop1 || (inFocus && zoom >= 1.4f)
                        n <= 18 -> true
                        zoom >= 2.2f -> true
                        zoom >= 1.35f -> degreeArr[i] >= 2 || topHubRank[i] || depthFactor > 0.58f
                        else -> topHubRank[i] || (depthFactor > 0.68f && degreeArr[i] >= 2)
                    }
                    if (!eligible) continue

                    val textRes = nodeLabelCache[i]
                    val padH = 11f
                    val padV = 4f
                    val labelW = textRes.size.width + padH * 2
                    val labelH = textRes.size.height + padV * 2
                    val lx = sx - labelW / 2f
                    val ly = sy + r + 7f
                    val rect = androidx.compose.ui.geometry.Rect(lx - 4f, ly - 3f, lx + labelW + 4f, ly + labelH + 3f)
                    if (!isSelected && placedRects.any { it.overlaps(rect) }) continue
                    placedRects.add(rect)
                    val labelAlpha = if (isSelected) 1f else (if (inFocus) (0.45f + 0.55f * depthFactor) else 0.16f)
                    drawRoundRect(
                        color = pillBg.copy(alpha = (if (isDark) 0.80f else 0.90f) * labelAlpha),
                        topLeft = Offset(lx, ly),
                        size = Size(labelW, labelH),
                        cornerRadius = CornerRadius(14f, 14f),
                    )
                    drawText(
                        textLayoutResult = textRes,
                        topLeft = Offset(lx + padH, ly + padV),
                        alpha = labelAlpha,
                    )
                }
            }

            // Subtle gesture hint pill at top
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .minisLiquidGlass(shape = RoundedCornerShape(16.dp), elevation = 4.dp)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "单指转 3D 星球 · 双指缩放至 10× · 双击聚焦",
                    style = MaterialTheme.typography.labelSmall,
                    color = MinisProColors.textSecondary,
                )
            }

            // Right-edge compact glass zoom & reset controls (1-hand reach up to 10×!)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp)
                    .minisLiquidGlass(shape = RoundedCornerShape(18.dp), elevation = 8.dp)
                    .padding(vertical = 4.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .springPress {
                            haptics.tick()
                            animTargetZoom = (zoom * 1.45f).coerceIn(0.32f, 10.0f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
                }
                Text(
                    text = "${"%.1f".format(zoom)}×",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MinisProColors.memory,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .springPress {
                            haptics.tick()
                            animTargetZoom = (zoom / 1.45f).coerceIn(0.32f, 10.0f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("−", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                        .springPress {
                            haptics.tick()
                            resetCamera()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("复位", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = MinisProColors.textSecondary)
                }
            }
        }

        // Bottom floating glass Time-Travel Slider (slides up when no node inspector is blocking)
        AnimatedVisibility(
            visible = selectedEntity == null,
            enter = slideInVertically(MinisMotion.spatialSmooth()) { it / 2 } + fadeIn(MinisMotion.effectsCrisp()),
            exit = slideOutVertically(MinisMotion.spatialSmooth()) { it / 2 } + fadeOut(MinisMotion.effectsCrisp()),
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .minisLiquidGlass(shape = RoundedCornerShape(22.dp), elevation = 12.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, null, tint = MinisProColors.memory, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (timeSlider >= 0.99f) "当前记忆状态" else "回溯至 ${fmt.format(Date(asOfMs))}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MinisProColors.textPrimary,
                        )
                    }
                    Text(
                        text = "${entities.size} 星 · ${edges.count { it.validFromMs <= asOfMs || timeSlider >= 0.99f }} 线",
                        style = MaterialTheme.typography.labelSmall,
                        color = MinisProColors.textSecondary,
                    )
                }
                Slider(
                    value = timeSlider,
                    onValueChange = { v ->
                        timeSlider = v
                        val bucket = (v * 12).toInt()
                        if (bucket != lastHapticBucket) {
                            lastHapticBucket = bucket
                            haptics.tick()
                        }
                    },
                    modifier = Modifier.height(28.dp),
                    thumb = {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .background(Color.White, CircleShape)
                                .border(2.5.dp, MinisProColors.memory, CircleShape),
                        )
                    },
                    track = { sliderState ->
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            modifier = Modifier.height(4.dp),
                            drawStopIndicator = null,
                            thumbTrackGapSize = 2.dp,
                            colors = SliderDefaults.colors(
                                thumbColor = MinisProColors.memory,
                                activeTrackColor = MinisProColors.memory,
                                inactiveTrackColor = MinisProColors.memoryBg,
                            ),
                        )
                    },
                )
            }
        }

        // Bottom Liquid Glass Entity Inspector Drawer on node tap
        AnimatedVisibility(
            visible = selectedEntity != null,
            enter = slideInVertically(MinisMotion.spatialSmooth()) { it } + fadeIn(MinisMotion.effectsCrisp()),
            exit = slideOutVertically(MinisMotion.spatialSmooth()) { it } + fadeOut(MinisMotion.effectsCrisp()),
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        ) {
            selectedEntity?.let { ent ->
                val relEdges = edges.filter { it.subjectId == ent.id || it.objectId == ent.id }
                val relFacts = facts.filter { it.content.contains(ent.name, ignoreCase = true) }
                val badgeCol = nodeColors[ent.type.lowercase()] ?: MinisProColors.memory
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minisLiquidGlass(shape = RoundedCornerShape(24.dp), elevation = 18.dp)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(badgeCol, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = ent.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MinisProColors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .background(badgeCol.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(ent.type, style = MaterialTheme.typography.labelSmall, color = badgeCol, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                .springPress { selectedEntity = null },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, "关闭", tint = MinisProColors.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (ent.summary.isNotBlank()) {
                        Text(ent.summary, style = MaterialTheme.typography.bodySmall, color = MinisProColors.textSecondary)
                    }
                    Text(
                        text = "关联 ${relEdges.size} 条关系 · 提及 ${relFacts.size} 条记忆",
                        style = MaterialTheme.typography.labelSmall,
                        color = MinisProColors.memory,
                        fontWeight = FontWeight.Medium,
                    )
                    relFacts.firstOrNull()?.let { f ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f))
                                .padding(10.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(f.content, style = MaterialTheme.typography.bodySmall, color = MinisProColors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                f.sourceSessionId?.let { sid ->
                                    Text(
                                        text = "跳回原对话 →",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MinisProColors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { onJumpToSession(sid) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TimeTravelTab(
    facts: List<BiTemporalFact>,
    onPin: (BiTemporalFact) -> Unit,
    onDelete: (BiTemporalFact) -> Unit,
    onJumpToSession: (String) -> Unit,
    onAction: (() -> Unit)? = null,
) {
    if (facts.isEmpty()) {
        EmptyGlassState(
            icon = Icons.Rounded.History,
            accent = MinisProColors.memory,
            title = "还没有可回溯的记忆",
            subtitle = "执行 /consolidate 整理对话后，所有偏好变化和新旧事实都会按时间轴排好，随时拖动回看。",
            onAction = onAction,
            actionLabel = "立即导入历史",
        )
        return
    }
    val haptics = rememberMinisHaptics()
    val bounce = rememberIosBounceOverscrollEffect()
    val minT = facts.minOf { it.validFromMs }
    val maxT = maxOf(System.currentTimeMillis(), facts.maxOf { it.validFromMs } + 1000L)
    var slider by remember { mutableFloatStateOf(1f) }
    var lastBucket by remember { mutableIntStateOf(-1) }
    val asOf = (minT + ((maxT - minT) * slider)).toLong()
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val visible = remember(facts, asOf) { facts.filter { BiTemporalMemoryCore.isValidAt(it, asOf) } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MinisProColors.cardBg)
                .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (slider >= 0.99f) "今天（当前有效）" else fmt.format(Date(asOf)),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MinisProColors.textPrimary,
                )
                Text(
                    text = "${visible.size} 条",
                    style = MaterialTheme.typography.labelMedium,
                    color = MinisProColors.memory,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Slider(
                value = slider,
                onValueChange = { v ->
                    slider = v
                    val b = (v * 10).toInt()
                    if (b != lastBucket) {
                        lastBucket = b
                        haptics.tick()
                    }
                },
                modifier = Modifier.height(28.dp),
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(Color.White, CircleShape)
                            .border(2.5.dp, MinisProColors.memory, CircleShape),
                    )
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        modifier = Modifier.height(4.dp),
                        drawStopIndicator = null,
                        thumbTrackGapSize = 2.dp,
                        colors = SliderDefaults.colors(
                            thumbColor = MinisProColors.memory,
                            activeTrackColor = MinisProColors.memory,
                            inactiveTrackColor = MinisProColors.memoryBg,
                        ),
                    )
                },
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().overscroll(bounce),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(visible, key = { it.id }) { f ->
                val retired = f.status == MemoryFactStatus.SUPERSEDED
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (retired) MinisProColors.cardBgElevated.copy(alpha = 0.7f) else MinisProColors.cardBg)
                        .border(0.75.dp, if (f.pinned) MinisProColors.memory.copy(alpha = 0.5f) else MinisProColors.hairline, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = f.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (retired) MinisProColors.textSecondary else MinisProColors.textPrimary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(
                                    if (retired) MinisProColors.warningBg else MinisProColors.memoryBg,
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = if (retired) "已被替代" else "当前有效",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (retired) MinisProColors.warning else MinisProColors.memory,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = f.subjectKey,
                            style = MaterialTheme.typography.labelSmall,
                            color = MinisProColors.textSecondary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        f.sourceSessionId?.let { sid ->
                            Text(
                                text = "出处",
                                color = MinisProColors.accent,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { onJumpToSession(sid) }.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "置顶",
                            tint = if (f.pinned) MinisProColors.memory else MinisProColors.textSecondary,
                            modifier = Modifier.size(18.dp).springPress { haptics.tick(); onPin(f) },
                        )
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "删除",
                            tint = MinisProColors.textSecondary,
                            modifier = Modifier.size(18.dp).springPress { haptics.tick(); onDelete(f) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VisualGalleryTab(visuals: List<VisualMemoryItem>) {
    if (visuals.isEmpty()) {
        EmptyGlassState(
            icon = Icons.Rounded.Image,
            accent = MinisProColors.accent,
            title = "还没有视觉记忆",
            subtitle = if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) {
                "开启 Skydive 操控或发送重要截图后，画面会自动去重归档成缩略图墙。"
            } else {
                "发送重要截图或归档关键画面后，画面会自动去重整理成缩略图墙。"
            },
        )
        return
    }
    var preview by remember { mutableStateOf<VisualMemoryItem?>(null) }
    val bounce = rememberIosBounceOverscrollEffect()
    val haptics = rememberMinisHaptics()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().overscroll(bounce),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(visuals, key = { it.id }) { v ->
            val fileExists = remember(v.filePath) { File(v.filePath).isFile }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(MinisProColors.cardBg)
                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(18.dp))
                    .springPress(pressedScale = 0.96f) {
                        haptics.tick()
                        preview = v
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.1f)
                        .background(MinisProColors.cardBgElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    if (fileExists) {
                        AsyncImage(
                            model = File(v.filePath),
                            contentDescription = v.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.Image, null, tint = MinisProColors.textSecondary, modifier = Modifier.size(28.dp))
                    }
                }
                Column(Modifier.padding(10.dp)) {
                    Text(
                        text = v.caption.ifBlank { "屏幕快照" },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MinisProColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = v.appPackage ?: "未知应用",
                        style = MaterialTheme.typography.labelSmall,
                        color = MinisProColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    preview?.let { item ->
        Dialog(
            onDismissRequest = { preview = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { preview = null }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (File(item.filePath).isFile) {
                        AsyncImage(
                            model = File(item.filePath),
                            contentDescription = item.caption,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(18.dp)),
                        )
                    }
                    Text(item.caption.ifBlank { "屏幕快照" }, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (item.ocrText.isNotBlank()) {
                        Text(item.ocrText.take(260), color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun HealthAndDebugTab(
    stats: Map<String, Int>,
    drafts: List<ExperienceDraft>,
    onTestRecall: (String) -> List<HybridRecallResult>,
    onPromoteDraft: (String) -> Unit,
    onDismissDraft: (String) -> Unit,
) {
    val haptics = rememberMinisHaptics()
    val bounce = rememberIosBounceOverscrollEffect()
    var testQuery by remember { mutableStateOf("") }
    var recallHits by remember { mutableStateOf<List<HybridRecallResult>>(emptyList()) }

    val factsCount = stats["facts"] ?: 0
    val entitiesCount = stats["entities"] ?: 0
    val edgesCount = stats["edges"] ?: 0
    val visualsCount = stats["visuals"] ?: 0
    val transcriptsCount = stats["transcripts"] ?: 0
    val contested = stats["contested"] ?: 0

    // Health score (100 minus conflict penalty)
    val healthScore = (100 - contested * 12).coerceIn(20, 100)
    val animatedSweep by animateFloatAsState(
        targetValue = (healthScore / 100f) * 360f,
        animationSpec = MinisMotion.spatialSmooth(),
        label = "healthRingSweep",
    )
    val ringColor = when {
        healthScore >= 85 -> MinisProColors.success
        healthScore >= 60 -> MinisProColors.warning
        else -> MinisProColors.danger
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().overscroll(bounce),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Animated Health Gauge Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MinisProColors.cardBg)
                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(modifier = Modifier.size(78.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(
                            color = ringColor.copy(alpha = 0.16f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke,
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = animatedSweep,
                            useCenter = false,
                            style = stroke,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$healthScore", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ringColor)
                        Text("健康度", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("记忆库总览", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
                    Text(
                        text = "事实 $factsCount · 星点 $entitiesCount · 关系 $edgesCount\n截图 $visualsCount · 原话索引 $transcriptsCount · 待核对 $contested",
                        style = MaterialTheme.typography.bodySmall,
                        color = MinisProColors.textSecondary,
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        // Recall Explainer Debugger
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MinisProColors.cardBg)
                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("召回调试器", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
                Text("输一句话，看看 AI 会想起什么、凭什么想起。", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (MinisProColors.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = MinisProColors.textSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.weight(1f)) {
                            if (testQuery.isEmpty()) Text("比如：上次配的模型", style = MaterialTheme.typography.bodySmall, color = MinisProColors.textSecondary)
                            BasicTextField(
                                value = testQuery,
                                onValueChange = { testQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = MinisProColors.textPrimary),
                                cursorBrush = SolidColor(MinisProColors.memory),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MinisProColors.memory)
                            .springPress {
                                haptics.tick()
                                recallHits = onTestRecall(testQuery)
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("测试", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
                recallHits.forEach { r ->
                    val scoreNorm = (r.hit.rrfScore.toFloat() * 14f).coerceIn(0.08f, 1f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MinisProColors.memoryBg)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(r.snippet.take(100), style = MaterialTheme.typography.bodySmall, color = MinisProColors.textPrimary)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MinisProColors.hairline),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(scoreNorm)
                                    .height(4.dp)
                                    .background(MinisProColors.memory),
                            )
                        }
                        Text(
                            text = "${r.hit.explanationZh}（得分 ${"%.4f".format(r.hit.rrfScore)}）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MinisProColors.memory,
                        )
                    }
                }
            }
        }

        // Swipeable Experience Drafts
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = MinisProColors.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "待入库经验草稿（${drafts.size}）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MinisProColors.textPrimary,
                )
            }
            if (drafts.isNotEmpty()) {
                Text("右滑一键收进技能库，左滑忽略", style = MaterialTheme.typography.labelSmall, color = MinisProColors.textSecondary)
            }
        }
        items(drafts, key = { it.id }) { d ->
            val swipeState = rememberSwipeToDismissBoxState(
                confirmValueChange = { v ->
                    when (v) {
                        SwipeToDismissBoxValue.StartToEnd -> {
                            haptics.confirm(); onPromoteDraft(d.id); true
                        }
                        SwipeToDismissBoxValue.EndToStart -> {
                            haptics.tick(); onDismissDraft(d.id); true
                        }
                        SwipeToDismissBoxValue.Settled -> false
                    }
                },
            )
            SwipeToDismissBox(
                state = swipeState,
                backgroundContent = {
                    val isPromote = swipeState.targetValue == SwipeToDismissBoxValue.StartToEnd
                    val bg by animateColorAsState(
                        targetValue = when (swipeState.targetValue) {
                            SwipeToDismissBoxValue.StartToEnd -> MinisProColors.successBg
                            SwipeToDismissBoxValue.EndToStart -> MinisProColors.dangerBg
                            SwipeToDismissBoxValue.Settled -> Color.Transparent
                        },
                        animationSpec = MinisMotion.effectsCrisp(),
                        label = "draftSwipeBg",
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                            .background(bg)
                            .padding(horizontal = 18.dp),
                        contentAlignment = if (isPromote) Alignment.CenterStart else Alignment.CenterEnd,
                    ) {
                        if (swipeState.targetValue != SwipeToDismissBoxValue.Settled) {
                            Text(
                                text = if (isPromote) "收进技能库" else "忽略",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isPromote) MinisProColors.success else MinisProColors.danger,
                            )
                        }
                    }
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MinisProColors.cardBg)
                        .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(d.titleZh, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MinisProColors.textPrimary)
                    Text(d.descriptionZh, style = MaterialTheme.typography.bodySmall, color = MinisProColors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MinisProColors.accent)
                                .springPress { haptics.confirm(); onPromoteDraft(d.id) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text("收进技能库", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MinisProColors.cardBgElevated)
                                .springPress { haptics.tick(); onDismissDraft(d.id) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text("忽略", color = MinisProColors.textSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyGlassState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onAction: (() -> Unit)? = null,
    actionLabel: String = "立即开始",
) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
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
                modifier = Modifier
                    .size(56.dp)
                    .background(accent.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(28.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MinisProColors.textPrimary)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MinisProColors.textSecondary,
                lineHeight = 20.sp,
            )
            if (onAction != null) {
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent)
                        .springPress(onClick = onAction)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(actionLabel, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
