package com.openminis.app.ui.motion

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.openminis.app.ui.chat.LocalGlassPolicy
import com.openminis.app.ui.components.glassPanelLight
import com.openminis.app.ui.theme.ChatColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MinisPro unified physics-based motion tokens (Material 3 Expressive dual-spring system):
 * - Spatial springs: position / bounds / scale (slight natural overshoot, alive feel)
 * - Effects springs: opacity / color (critically damped = 1.0, ZERO overshoot / flicker)
 */
object MinisMotion {
    fun <T> spatialSnappy() = spring<T>(dampingRatio = 0.68f, stiffness = 780f)
    fun <T> spatialSmooth() = spring<T>(dampingRatio = 0.80f, stiffness = 380f)
    fun <T> spatialGentle() = spring<T>(dampingRatio = 0.86f, stiffness = 210f)
    fun <T> effectsCrisp() = spring<T>(dampingRatio = 1.0f, stiffness = 1600f)
    fun sizeSpring() = spring<IntSize>(dampingRatio = 0.80f, stiffness = 380f)
}

/**
 * Dark-mode safe semantic color tokens harmonized with OpenMinis's Liquid Glass theme.
 * Replaces every hardcoded light-only pastel hex (e.g. `#FEE2E2` glare on dark backgrounds).
 */
object MinisProColors {
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = ChatColors.isDark

    val pageBg: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFF09090B) else Color(0xFFF3F4F6)

    val cardBg: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFF18181B) else Color(0xFFFFFFFF)

    val cardBgElevated: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFF232329) else Color(0xFFF8F9FB)

    val textPrimary: Color
        @Composable @ReadOnlyComposable get() = ChatColors.primaryText

    val textSecondary: Color
        @Composable @ReadOnlyComposable get() = ChatColors.secondaryText

    val accent: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    val accentBg: Color
        @Composable @ReadOnlyComposable get() = accent.copy(alpha = if (ChatColors.isDark) 0.18f else 0.11f)

    val brain: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFFA78BFA) else Color(0xFF6D28D9)

    val brainBg: Color
        @Composable @ReadOnlyComposable get() = brain.copy(alpha = if (ChatColors.isDark) 0.18f else 0.10f)

    val memory: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFF2DD4BF) else Color(0xFF0F766E)

    val memoryBg: Color
        @Composable @ReadOnlyComposable get() = memory.copy(alpha = if (ChatColors.isDark) 0.18f else 0.10f)

    val success: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFF34D399) else Color(0xFF059669)

    val successBg: Color
        @Composable @ReadOnlyComposable get() = success.copy(alpha = if (ChatColors.isDark) 0.18f else 0.11f)

    val warning: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

    val warningBg: Color
        @Composable @ReadOnlyComposable get() = warning.copy(alpha = if (ChatColors.isDark) 0.18f else 0.12f)

    val danger: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    val dangerSolid: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFFEF4444) else Color(0xFFDC2626)

    val dangerBg: Color
        @Composable @ReadOnlyComposable get() = dangerSolid.copy(alpha = if (ChatColors.isDark) 0.18f else 0.10f)

    val dangerBorder: Color
        @Composable @ReadOnlyComposable get() = dangerSolid.copy(alpha = if (ChatColors.isDark) 0.55f else 0.40f)

    val hairline: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    val glassTint: Color
        @Composable @ReadOnlyComposable get() = if (ChatColors.isDark) Color(0xFF1C1C22).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.84f)
}

/**
 * Tactile haptic palette matching ColorOS 16 / iOS 26 interaction feedback.
 */
@Stable
class MinisHaptics(private val perform: (HapticFeedbackType) -> Unit, private val scope: kotlinx.coroutines.CoroutineScope) {
    fun tick() = perform(HapticFeedbackType.TextHandleMove)
    fun confirm() = perform(HapticFeedbackType.LongPress)
    fun warningDouble() {
        scope.launch {
            perform(HapticFeedbackType.LongPress)
            delay(90)
            perform(HapticFeedbackType.LongPress)
        }
    }
}

@Composable
fun rememberMinisHaptics(): MinisHaptics {
    val h = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    return remember(h, scope) { MinisHaptics(h::performHapticFeedback, scope) }
}

/**
 * Liquid glass floating chrome modifier reusing OpenMinis's `glassPanelLight` rim shader
 * and respecting the user's Glass Effect preference + dark/light contrast fallback.
 */
@Composable
fun Modifier.minisLiquidGlass(
    shape: Shape = RoundedCornerShape(22.dp),
    tintColor: Color = MinisProColors.glassTint,
    borderColor: Color = MinisProColors.hairline,
    borderWidth: Dp = 0.75.dp,
    elevation: Dp = 10.dp,
): Modifier {
    val policy = LocalGlassPolicy.current
    val dark = ChatColors.isDark
    val effectiveTint = if (policy.glassy) tintColor else if (dark) Color(0xFF1C1C22) else Color.White
    val shadowColor = if (dark) Color.Black.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.08f)
    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = shadowColor,
            spotColor = shadowColor,
        )
        .clip(shape)
        .background(effectiveTint, shape)
        .glassPanelLight(shape)
        .border(borderWidth, borderColor, shape)
}

/**
 * Spring-driven press-down scale feedback (`0.96f` by default) for cards & pills.
 */
fun Modifier.springPress(
    pressedScale: Float = 0.955f,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val src = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = MinisMotion.spatialSnappy(),
        label = "springPressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = src,
            indication = null,
            onClick = onClick,
        )
}

/**
 * Subtle breathing float in `[minAlpha, maxAlpha]` for active AI indicators and FULL_AUTO alerts.
 */
@Composable
fun rememberBreathingAlpha(
    active: Boolean,
    minAlpha: Float = 0.35f,
    maxAlpha: Float = 1f,
    periodMs: Int = 1400,
): Float {
    if (!active) return 1f
    val transition = rememberInfiniteTransition(label = "breathing")
    val alpha by transition.animateFloat(
        initialValue = minAlpha,
        targetValue = maxAlpha,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathAlpha",
    )
    return alpha
}

/**
 * Linear shimmer progress `[0f, 1f]` for active thinking headers and flowing timeline beams.
 */
@Composable
fun rememberFlowPhase(active: Boolean, periodMs: Int = 1800): Float {
    if (!active) return 0f
    val transition = rememberInfiniteTransition(label = "flowPhase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "flow",
    )
    return phase
}

/**
 * Equal-width sliding glass segmented control (iOS 26 / ColorOS 16 pill switcher).
 * Moving indicator rides `MinisMotion.spatialSnappy()` with haptic tick on change.
 */
@Composable
fun GlassSegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MinisProColors.accent,
) {
    val haptics = rememberMinisHaptics()
    val trackShape = RoundedCornerShape(18.dp)
    val thumbShape = RoundedCornerShape(14.dp)
    val trackBg = if (ChatColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
    val thumbBg = if (ChatColors.isDark) Color(0xFF2C2C34) else Color.White

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(trackShape)
            .background(trackBg, trackShape)
            .border(0.5.dp, MinisProColors.hairline, trackShape)
            .padding(3.dp),
    ) {
        val count = labels.size.coerceAtLeast(1)
        val segWidth = maxWidth / count
        val targetOffset = segWidth * selectedIndex.coerceIn(0, count - 1)
        val animatedOffset by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = MinisMotion.spatialSnappy(),
            label = "segThumbOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = animatedOffset)
                .width(segWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 4.dp,
                    shape = thumbShape,
                    ambientColor = Color.Black.copy(alpha = if (ChatColors.isDark) 0.4f else 0.08f),
                    spotColor = Color.Black.copy(alpha = if (ChatColors.isDark) 0.4f else 0.08f),
                )
                .background(thumbBg, thumbShape)
                .border(0.5.dp, MinisProColors.hairline, thumbShape),
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            labels.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) accentColor else MinisProColors.textSecondary,
                    animationSpec = MinisMotion.effectsCrisp(),
                    label = "segTextColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(thumbShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (idx != selectedIndex) {
                                haptics.tick()
                                onSelect(idx)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Scrollable pill strip with animated color transitions for variable-width categories.
 */
@Composable
fun GlassCategoryStrip(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MinisProColors.accent,
) {
    val haptics = rememberMinisHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) accentColor.copy(alpha = if (ChatColors.isDark) 0.24f else 0.14f)
                else if (ChatColors.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.045f),
                animationSpec = MinisMotion.effectsCrisp(),
                label = "catBg",
            )
            val fg by animateColorAsState(
                targetValue = if (selected) accentColor else MinisProColors.textSecondary,
                animationSpec = MinisMotion.effectsCrisp(),
                label = "catFg",
            )
            val borderCol by animateColorAsState(
                targetValue = if (selected) accentColor.copy(alpha = 0.45f) else Color.Transparent,
                animationSpec = MinisMotion.effectsCrisp(),
                label = "catBorder",
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg, RoundedCornerShape(16.dp))
                    .border(0.75.dp, borderCol, RoundedCornerShape(16.dp))
                    .springPress(pressedScale = 0.94f) {
                        if (idx != selectedIndex) {
                            haptics.tick()
                            onSelect(idx)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Reusable press-and-hold progress button for irreversible / high-risk confirmations
 * (such as switching into `完全权限 / FULL_AUTO`).
 */
@Composable
fun HoldToConfirmButton(
    label: String,
    holdDurationMs: Int = 600,
    color: Color = MinisProColors.dangerSolid,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberMinisHaptics()
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .background(color.copy(alpha = 0.16f), shape)
            .border(1.dp, color.copy(alpha = 0.55f), shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        haptics.tick()
                        val job = scope.launch {
                            progress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = holdDurationMs, easing = LinearEasing),
                            )
                            if (progress.value >= 0.99f) {
                                haptics.warningDouble()
                                onConfirmed()
                                progress.snapTo(0f)
                            }
                        }
                        tryAwaitRelease()
                        job.cancel()
                        scope.launch {
                            progress.animateTo(0f, animationSpec = MinisMotion.spatialSnappy())
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                .align(Alignment.CenterStart)
                .background(
                    Brush.horizontalGradient(
                        listOf(color.copy(alpha = 0.85f), color),
                    ),
                ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (progress.value > 0.5f) Color.White else color,
            modifier = Modifier.padding(horizontal = 16.dp),
            maxLines = 1,
        )
    }
}

/**
 * Full-screen dialog entrance wrapper with subtle spatial scale-up, `EffectsCrisp` opacity fade,
 * and finger-following Android 14–16 Predictive Back shrink gesture.
 */
@Composable
fun MinisFullScreenEntrance(
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scale = remember { Animatable(0.94f) }
    val alpha = remember { Animatable(0f) }
    val backProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, animationSpec = MinisMotion.spatialSmooth()) }
        launch { alpha.animateTo(1f, animationSpec = MinisMotion.effectsCrisp()) }
    }
    if (onBack != null) {
        PredictiveBackHandler { progressFlow ->
            try {
                progressFlow.collect { event ->
                    backProgress.snapTo(event.progress.coerceIn(0f, 1f))
                }
                backProgress.animateTo(1f, animationSpec = MinisMotion.effectsCrisp())
                onBack()
            } catch (_: CancellationException) {
                backProgress.animateTo(0f, animationSpec = MinisMotion.spatialSnappy())
            }
        }
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val backScale = 1f - backProgress.value * 0.12f
            scaleX = scale.value * backScale
            scaleY = scale.value * backScale
            this.alpha = alpha.value * (1f - backProgress.value * 0.35f)
            translationX = backProgress.value * 48f
        },
    ) {
        content()
    }
}
