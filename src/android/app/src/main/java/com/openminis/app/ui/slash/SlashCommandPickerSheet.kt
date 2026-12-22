package com.openminis.app.ui.slash

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.minispro.core.slash.SlashCategory
import com.minispro.core.slash.SlashCommandCatalog
import com.minispro.core.slash.SlashCommandSpec
import com.openminis.app.ui.components.rememberIosBounceOverscrollEffect
import com.openminis.app.ui.motion.GlassCategoryStrip
import com.openminis.app.ui.motion.MinisMotion
import com.openminis.app.ui.motion.MinisProColors
import com.openminis.app.ui.motion.rememberMinisHaptics
import com.openminis.app.ui.motion.springPress

/**
 * Raycast / Spotlight-inspired Liquid Glass Slash Command Launcher:
 * - Pinned 4-column rounded icon grid at the top for zero-reading instant taps
 * - Sliding spring-tinted category pill strip (`全部 / 会话 / 模式 / 思考 / 记忆 / 手机 / 系统`)
 * - Compact search capsule with live keyword highlighting
 * - Spring-animated pin toggle + iOS rubber-band overscroll
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SlashCommandPickerSheet(
    pinnedIds: Set<String>,
    rootAvailable: Boolean,
    onDismiss: () -> Unit,
    onSelect: (SlashCommandSpec) -> Unit,
    onTogglePin: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedCategoryIdx by remember { mutableStateOf(0) }
    val haptics = rememberMinisHaptics()
    val bounce = rememberIosBounceOverscrollEffect()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val categories = remember { SlashCategory.entries }
    val selectedCategory = if (selectedCategoryIdx == 0) null else categories.getOrNull(selectedCategoryIdx - 1)
    val pinned = remember(pinnedIds) { SlashCommandCatalog.pinned(pinnedIds) }
    val filtered = remember(query, selectedCategory) {
        val base = SlashCommandCatalog.search(query)
        if (selectedCategory == null || query.isNotBlank()) base
        else base.filter { it.category == selectedCategory }
    }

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
                .padding(bottom = 22.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "快捷命令",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MinisProColors.textPrimary,
                    )
                    Text(
                        text = "点图标直达，或直接输中文模糊搜索",
                        style = MaterialTheme.typography.labelSmall,
                        color = MinisProColors.textSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (MinisProColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                        .springPress { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = MinisProColors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            // Sleek Raycast search pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (MinisProColors.isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.045f))
                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MinisProColors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) {
                                "搜命令或中文，如：后悔药 / 副屏 / 完全权限"
                            } else {
                                "搜命令或中文，如：后悔药 / 思考 / 完全权限"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MinisProColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MinisProColors.textPrimary),
                        cursorBrush = SolidColor(MinisProColors.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = MinisProColors.textSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .springPress { query = "" },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            // Pinned 4-column shortcut icon grid
            if (query.isBlank() && pinned.isNotEmpty()) {
                Text(
                    text = "常用直达",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MinisProColors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pinned.take(6).chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { spec ->
                                val (icon, color) = commandVisual(spec)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(color.copy(alpha = if (MinisProColors.isDark) 0.14f else 0.08f))
                                        .border(0.6.dp, color.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                                        .springPress(pressedScale = 0.93f) {
                                            haptics.tick()
                                            onSelect(spec)
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .background(color.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(icon, null, tint = color, modifier = Modifier.size(17.dp))
                                    }
                                    Text(
                                        text = spec.titleZh,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MinisProColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // Sliding pill category strip
            if (query.isBlank()) {
                GlassCategoryStrip(
                    labels = listOf("全部") + categories.map { it.labelZh },
                    selectedIndex = selectedCategoryIdx,
                    onSelect = { selectedCategoryIdx = it },
                )
                Spacer(Modifier.height(10.dp))
            }

            // Command list with rubber-band bounce overscroll
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 380.dp)
                    .overscroll(bounce),
                contentPadding = PaddingValues(bottom = 14.dp),
            ) {
                items(filtered, key = { it.id }) { spec ->
                    val isPinned = spec.id in pinnedIds || (pinnedIds.isEmpty() && spec.defaultPinned)
                    val (icon, color) = commandVisual(spec)
                    val rootBlocked = spec.requiresRoot && !rootAvailable
                    val pinScale by animateFloatAsState(
                        targetValue = if (isPinned) 1.08f else 1f,
                        animationSpec = MinisMotion.spatialSnappy(),
                        label = "pinScale",
                    )
                    val pinTint by animateColorAsState(
                        targetValue = if (isPinned) MinisProColors.accent else MinisProColors.textSecondary.copy(alpha = 0.55f),
                        animationSpec = MinisMotion.effectsCrisp(),
                        label = "pinTint",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .springPress(pressedScale = 0.98f) {
                                haptics.tick()
                                onSelect(spec)
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    color.copy(alpha = if (rootBlocked) 0.08f else if (MinisProColors.isDark) 0.20f else 0.12f),
                                    RoundedCornerShape(11.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (rootBlocked) MinisProColors.textSecondary else color,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = highlightMatch(spec.titleZh, query, MinisProColors.accent),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (rootBlocked) MinisProColors.textSecondary else MinisProColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = highlightMatch("/${spec.command}", query, MinisProColors.accent),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MinisProColors.textSecondary,
                                    maxLines = 1,
                                )
                                if (spec.requiresRoot) {
                                    Spacer(Modifier.width(6.dp))
                                    val badgeColor = if (rootAvailable) MinisProColors.success else MinisProColors.warning
                                    Box(
                                        modifier = Modifier
                                            .background(badgeColor.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = if (rootAvailable) "ROOT" else "需授权",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = badgeColor,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = spec.subtitleZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = MinisProColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .springPress(pressedScale = 0.85f) {
                                    haptics.tick()
                                    onTogglePin(spec.id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = "置顶",
                                tint = pinTint,
                                modifier = Modifier
                                    .size(17.dp)
                                    .graphicsLayer {
                                        scaleX = pinScale
                                        scaleY = pinScale
                                    },
                            )
                        }
                    }
                    HorizontalDivider(
                        color = MinisProColors.hairline.copy(alpha = 0.55f),
                        modifier = Modifier.padding(start = 54.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun commandVisual(spec: SlashCommandSpec): Pair<ImageVector, Color> = when (spec.id) {
    "new" -> Icons.Rounded.AutoAwesome to MinisProColors.accent
    "rewind" -> Icons.Rounded.History to MinisProColors.accent
    "branch" -> Icons.Rounded.Hub to MinisProColors.brain
    "diff" -> Icons.Rounded.Search to MinisProColors.warning
    "compact" -> Icons.Rounded.Build to MinisProColors.memory
    "export" -> Icons.Rounded.Terminal to MinisProColors.success
    "clear" -> Icons.Rounded.Close to MinisProColors.danger
    else -> categoryVisual(spec.category)
}

@Composable
private fun categoryVisual(cat: SlashCategory): Pair<ImageVector, Color> = when (cat) {
    SlashCategory.SESSION -> Icons.Rounded.History to MinisProColors.accent
    SlashCategory.MODE -> Icons.Rounded.AutoAwesome to MinisProColors.success
    SlashCategory.THINKING -> Icons.Rounded.Psychology to MinisProColors.brain
    SlashCategory.MEMORY -> Icons.Rounded.Hub to MinisProColors.memory
    SlashCategory.DEVICE_ROOT -> Icons.Rounded.Smartphone to MinisProColors.warning
    SlashCategory.SYSTEM -> Icons.Rounded.Security to MinisProColors.accent
}

private fun highlightMatch(text: String, query: String, color: Color) = buildAnnotatedString {
    val q = query.trim().removePrefix("/")
    if (q.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    val idx = text.indexOf(q, ignoreCase = true)
    if (idx < 0) {
        append(text)
        return@buildAnnotatedString
    }
    append(text.substring(0, idx))
    withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) {
        append(text.substring(idx, idx + q.length))
    }
    append(text.substring(idx + q.length))
}
