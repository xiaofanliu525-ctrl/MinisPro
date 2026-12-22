package com.openminis.app.ui.pro

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minispro.core.policy.PolicyTier
import com.minispro.core.runtime.ExecutionMode
import com.minispro.core.workspace.ChecklistState
import com.openminis.app.ui.motion.GlassSegmentedControl
import com.openminis.app.ui.motion.HoldToConfirmButton
import com.openminis.app.ui.motion.MinisMotion
import com.openminis.app.ui.motion.MinisProColors
import com.openminis.app.ui.motion.minisLiquidGlass
import com.openminis.app.ui.motion.rememberBreathingAlpha
import com.openminis.app.ui.motion.rememberMinisHaptics
import com.openminis.app.ui.motion.springPress

/**
 * Fluid Status Island (inspired by ColorOS 16 Fluid Cloud & iOS 26 Liquid Glass):
 * - Collapsed: ONE quiet, centered floating glass capsule (`● 省心 · 对话`)
 *   with a breathing crimson hairline + dot when `FULL_AUTO / 完全权限` is active.
 * - Expanded (in-place spatial spring morph): Liquid Glass control card with:
 *   1. Sliding mode switcher (`对话 / 方案 / 动手 / 自动`)
 *   2. 4-tier safety selector with **press-and-hold 0.6s** confirmation for `完全权限`
 *   3. Live task checklist bar (only when steps exist)
 *   4. Quick launch tiles for `思考透视`, `记忆星图`, `命令面板`
 */
@Composable
fun ProTopStatusBar(
    mode: ExecutionMode,
    policyTier: PolicyTier,
    checklist: ChecklistState,
    onCycleMode: () -> Unit,
    onSelectPolicyTier: (PolicyTier) -> Unit,
    onOpenBrainXRay: () -> Unit,
    onOpenMemoryHub: () -> Unit,
    onOpenSlashSheet: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectMode: ((ExecutionMode) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    var pendingFullAutoConfirm by remember { mutableStateOf(false) }
    val haptics = rememberMinisHaptics()
    val isFullAuto = policyTier == PolicyTier.FULL_AUTO
    val breathAlpha = rememberBreathingAlpha(active = isFullAuto, minAlpha = 0.35f, maxAlpha = 1f, periodMs = 1300)

    val dotColor by animateColorAsState(
        targetValue = when (policyTier) {
            PolicyTier.FULL_AUTO -> MinisProColors.dangerSolid
            PolicyTier.STRICT -> MinisProColors.success
            PolicyTier.CAUTIOUS -> MinisProColors.warning
            PolicyTier.SMART -> MinisProColors.accent
        },
        animationSpec = MinisMotion.effectsCrisp(),
        label = "islandDotColor",
    )
    val islandBorderColor by animateColorAsState(
        targetValue = if (isFullAuto) MinisProColors.dangerBorder else MinisProColors.hairline,
        animationSpec = MinisMotion.effectsCrisp(),
        label = "islandBorderColor",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Ultra-slim breathing crimson top hairline when FULL_AUTO is live
        AnimatedVisibility(
            visible = isFullAuto,
            enter = fadeIn(MinisMotion.effectsCrisp()),
            exit = fadeOut(MinisMotion.effectsCrisp()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .graphicsLayer { alpha = breathAlpha }
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                MinisProColors.dangerSolid,
                                MinisProColors.dangerSolid,
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }

        // Morphing Fluid Glass Island
        val shape = RoundedCornerShape(if (expanded) 24.dp else 20.dp)
        Box(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .then(if (expanded) Modifier.fillMaxWidth() else Modifier)
                .minisLiquidGlass(
                    shape = shape,
                    borderColor = islandBorderColor.copy(alpha = if (isFullAuto) breathAlpha else 1f),
                    borderWidth = if (isFullAuto) 1.1.dp else 0.75.dp,
                    elevation = if (expanded) 16.dp else 6.dp,
                )
                .animateContentSize(animationSpec = MinisMotion.sizeSpring()),
        ) {
            AnimatedContent(
                targetState = expanded,
                transitionSpec = {
                    fadeIn(MinisMotion.effectsCrisp()) togetherWith fadeOut(MinisMotion.effectsCrisp())
                },
                label = "islandContent",
            ) { isOpen ->
                if (!isOpen) {
                    CollapsedIslandPill(
                        mode = mode,
                        policyTier = policyTier,
                        checklist = checklist,
                        dotColor = dotColor,
                        isFullAuto = isFullAuto,
                        breathAlpha = breathAlpha,
                        onClick = {
                            haptics.tick()
                            pendingFullAutoConfirm = false
                            expanded = true
                        },
                    )
                } else {
                    ExpandedIslandCard(
                        mode = mode,
                        policyTier = policyTier,
                        checklist = checklist,
                        pendingFullAutoConfirm = pendingFullAutoConfirm,
                        onClose = {
                            haptics.tick()
                            pendingFullAutoConfirm = false
                            expanded = false
                        },
                        onPickMode = { picked ->
                            if (onSelectMode != null) {
                                onSelectMode(picked)
                            } else if (picked != mode) {
                                onCycleMode()
                            }
                        },
                        onPickTier = { tier ->
                            if (tier == PolicyTier.FULL_AUTO && !isFullAuto) {
                                haptics.tick()
                                pendingFullAutoConfirm = true
                            } else {
                                haptics.confirm()
                                pendingFullAutoConfirm = false
                                onSelectPolicyTier(tier)
                            }
                        },
                        onConfirmFullAuto = {
                            pendingFullAutoConfirm = false
                            onSelectPolicyTier(PolicyTier.FULL_AUTO)
                        },
                        onCancelFullAuto = { pendingFullAutoConfirm = false },
                        onOpenBrainXRay = { expanded = false; onOpenBrainXRay() },
                        onOpenMemoryHub = { expanded = false; onOpenMemoryHub() },
                        onOpenSlashSheet = { expanded = false; onOpenSlashSheet() },
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsedIslandPill(
    mode: ExecutionMode,
    policyTier: PolicyTier,
    checklist: ChecklistState,
    dotColor: Color,
    isFullAuto: Boolean,
    breathAlpha: Float,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .springPress(pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isFullAuto) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .graphicsLayer { alpha = breathAlpha * 0.4f }
                        .background(dotColor, CircleShape),
                )
            }
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape),
            )
        }
        Text(
            text = if (isFullAuto) "完全权限" else policyTier.labelZh,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isFullAuto) MinisProColors.danger else MinisProColors.textPrimary,
            maxLines = 1,
        )
        Text(
            text = "·",
            style = MaterialTheme.typography.labelMedium,
            color = MinisProColors.textSecondary,
        )
        Text(
            text = mode.labelZh,
            style = MaterialTheme.typography.labelMedium,
            color = MinisProColors.textSecondary,
            maxLines = 1,
        )
        if (checklist.totalCount > 0) {
            Text(
                text = "· ${checklist.completedCount}/${checklist.totalCount}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MinisProColors.accent,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ExpandMore,
            contentDescription = "展开控制岛",
            tint = MinisProColors.textSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun ExpandedIslandCard(
    mode: ExecutionMode,
    policyTier: PolicyTier,
    checklist: ChecklistState,
    pendingFullAutoConfirm: Boolean,
    onClose: () -> Unit,
    onPickMode: (ExecutionMode) -> Unit,
    onPickTier: (PolicyTier) -> Unit,
    onConfirmFullAuto: () -> Unit,
    onCancelFullAuto: () -> Unit,
    onOpenBrainXRay: () -> Unit,
    onOpenMemoryHub: () -> Unit,
    onOpenSlashSheet: () -> Unit,
) {
    val haptics = rememberMinisHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MinisProColors.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "MinisPro 控制台",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MinisProColors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (MinisProColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                    .springPress { onClose() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "收起",
                    tint = MinisProColors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Mode segmented pill
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "执行模式",
                style = MaterialTheme.typography.labelSmall,
                color = MinisProColors.textSecondary,
            )
            val modes = ExecutionMode.entries
            GlassSegmentedControl(
                labels = modes.map { it.labelZh },
                selectedIndex = modes.indexOf(mode).coerceAtLeast(0),
                onSelect = { idx -> onPickMode(modes[idx]) },
            )
        }

        // Safety tier selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "安全审批档位",
                style = MaterialTheme.typography.labelSmall,
                color = MinisProColors.textSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PolicyTier.entries.forEach { tier ->
                    val selected = tier == policyTier
                    val isFull = tier == PolicyTier.FULL_AUTO
                    val activeColor = if (isFull) MinisProColors.dangerSolid else MinisProColors.accent
                    val bg by animateColorAsState(
                        targetValue = when {
                            selected && isFull -> MinisProColors.dangerBg
                            selected -> activeColor.copy(alpha = if (MinisProColors.isDark) 0.22f else 0.13f)
                            else -> if (MinisProColors.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f)
                        },
                        animationSpec = MinisMotion.effectsCrisp(),
                        label = "tierBg",
                    )
                    val borderCol by animateColorAsState(
                        targetValue = if (selected) activeColor.copy(alpha = 0.6f) else Color.Transparent,
                        animationSpec = MinisMotion.effectsCrisp(),
                        label = "tierBorder",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg, RoundedCornerShape(12.dp))
                            .border(0.9.dp, borderCol, RoundedCornerShape(12.dp))
                            .springPress(pressedScale = 0.94f) { onPickTier(tier) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            if (isFull) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (selected) MinisProColors.danger else MinisProColors.textSecondary,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = tier.labelZh,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    selected && isFull -> MinisProColors.danger
                                    selected -> activeColor
                                    else -> MinisProColors.textSecondary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Text(
                text = policyTier.descriptionZh,
                style = MaterialTheme.typography.labelSmall,
                color = MinisProColors.textSecondary,
            )

            // Press-and-hold confirmation drawer for FULL_AUTO
            AnimatedVisibility(visible = pendingFullAutoConfirm) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MinisProColors.dangerBg, RoundedCornerShape(14.dp))
                        .border(0.9.dp, MinisProColors.dangerBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MinisProColors.danger,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "切入「完全权限」将跳过所有弹窗审批",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MinisProColors.danger,
                        )
                    }
                    Text(
                        text = "文件删除、Root/Shizuku、联网、脚本及付款/发送/删除页均直接放行；后台仍默默留存操作日志与隐藏备份。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MinisProColors.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HoldToConfirmButton(
                            label = "长按 0.6s 确认全放行",
                            holdDurationMs = 600,
                            onConfirmed = onConfirmFullAuto,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "取消",
                            style = MaterialTheme.typography.labelMedium,
                            color = MinisProColors.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    haptics.tick()
                                    onCancelFullAuto()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        // Live checklist progress
        if (checklist.totalCount > 0) {
            val frac = checklist.completedCount.toFloat() / checklist.totalCount.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "当前任务进度",
                        style = MaterialTheme.typography.labelSmall,
                        color = MinisProColors.textSecondary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MinisProColors.success,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${checklist.completedCount} / ${checklist.totalCount}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MinisProColors.textPrimary,
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { frac.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = MinisProColors.accent,
                    trackColor = MinisProColors.accentBg,
                )
            }
        }

        // Quick jump tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IslandShortcutTile(
                icon = Icons.Rounded.Psychology,
                label = "思考透视",
                tint = MinisProColors.brain,
                bg = MinisProColors.brainBg,
                modifier = Modifier.weight(1f),
                onClick = { haptics.tick(); onOpenBrainXRay() },
            )
            IslandShortcutTile(
                icon = Icons.Rounded.Hub,
                label = "记忆星图",
                tint = MinisProColors.memory,
                bg = MinisProColors.memoryBg,
                modifier = Modifier.weight(1f),
                onClick = { haptics.tick(); onOpenMemoryHub() },
            )
            IslandShortcutTile(
                icon = Icons.Rounded.Terminal,
                label = "命令面板",
                tint = MinisProColors.accent,
                bg = MinisProColors.accentBg,
                modifier = Modifier.weight(1f),
                onClick = { haptics.tick(); onOpenSlashSheet() },
            )
        }
    }
}

@Composable
private fun IslandShortcutTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg, RoundedCornerShape(14.dp))
            .border(0.6.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .springPress(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
        )
    }
}
