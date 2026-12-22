package com.openminis.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.openminis.app.ui.motion.MinisProColors
import com.openminis.app.ui.motion.rememberMinisHaptics
import com.openminis.app.ui.motion.springPress

private data class LaunchCardSpec(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val prompt: String,
    val accent: @Composable () -> Color,
)

/**
 * MinisPro 2.1 Empty-Chat Smart Launchpad:
 * Replaces the blank OpenMinis empty screen with a modern brand hero, live policy chip,
 * and a 2×3 one-tap scenario grid designed for thumb-first launch.
 * Scrollable & IME-aware so nothing ever clips when the keyboard is open.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatSmartLaunchpad(
    policyTier: PolicyTier,
    onFillPrompt: (String) -> Unit,
    onOpenSlashLauncher: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberMinisHaptics()
    val imeOpen = WindowInsets.isImeVisible
    val cards = listOf(
        LaunchCardSpec(
            Icons.Rounded.Smartphone,
            if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) "实时操控手机" else "操作手机应用",
            if (com.minispro.core.runtime.FeatureFlags.SKYDIVE_ENABLED) "打开 App、点按、滑屏" else "无障碍看屏、点按、滑屏",
            "帮我看看当前手机屏幕并完成任务：",
            { MinisProColors.accent },
        ),
        LaunchCardSpec(Icons.Rounded.Code, "改代码 / 脚本", "补丁编辑、终端验证", "/build 帮我排查并修改工作区里的代码：", { MinisProColors.brain }),
        LaunchCardSpec(Icons.Rounded.Hub, "查历史记忆", "跨会话秒搜 + 星图", "/recall 帮我回忆之前关于：", { MinisProColors.memory }),
        LaunchCardSpec(Icons.Rounded.Terminal, "Root 体检", "KernelSU 诊断与保活", "使用 root_tool 做一次手机系统与后台保活体检", { MinisProColors.warning }),
        LaunchCardSpec(Icons.Rounded.AutoAwesome, "先出方案再动", "Plan 模式零误改", "/plan 先帮我制定详细实施步骤：", { MinisProColors.success }),
        LaunchCardSpec(Icons.Rounded.Memory, "沉淀为技能", "经验复用卡片", "/learn 总结刚刚的做法生成可复用技能", { MinisProColors.accent }),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = if (imeOpen) 10.dp else 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (imeOpen) 8.dp else 12.dp),
    ) {
        // Brand emblem hero
        if (!imeOpen) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(MinisProColors.accent, MinisProColors.brain),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "MinisPro 能帮你做什么？",
                style = if (imeOpen) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MinisProColors.textPrimary,
            )
            Text(
                text = "当前权限：${policyTier.labelZh} · 底部随时点「命令」直达 ${com.minispro.core.slash.SlashCommandCatalog.all.size} 个功能",
                style = MaterialTheme.typography.labelSmall,
                color = if (policyTier == PolicyTier.FULL_AUTO) MinisProColors.danger else MinisProColors.textSecondary,
            )
        }

        // 2×3 Scenario cards (compact single-line when IME keyboard is open)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            cards.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { card ->
                        val color = card.accent()
                        if (imeOpen) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MinisProColors.cardBg)
                                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(14.dp))
                                    .springPress(pressedScale = 0.96f) {
                                        haptics.tick()
                                        onFillPrompt(card.prompt)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(color.copy(alpha = if (MinisProColors.isDark) 0.20f else 0.11f), RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(card.icon, null, tint = color, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    text = card.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MinisProColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MinisProColors.cardBg)
                                    .border(0.75.dp, MinisProColors.hairline, RoundedCornerShape(18.dp))
                                    .springPress(pressedScale = 0.96f) {
                                        haptics.tick()
                                        onFillPrompt(card.prompt)
                                    }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .background(color.copy(alpha = if (MinisProColors.isDark) 0.20f else 0.11f), RoundedCornerShape(9.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(card.icon, null, tint = color, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = card.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MinisProColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = card.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MinisProColors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Subtle pill button for full command launcher
        if (!imeOpen) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(MinisProColors.accentBg)
                    .border(0.7.dp, MinisProColors.accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                    .springPress { haptics.tick(); onOpenSlashLauncher() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Tune, null, tint = MinisProColors.accent, modifier = Modifier.size(15.dp))
                Text(
                    text = "浏览全部 29 条快捷命令",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MinisProColors.accent,
                )
            }
        }
    }
}
