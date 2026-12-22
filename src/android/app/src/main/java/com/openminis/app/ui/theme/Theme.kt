package com.openminis.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Accent: iOS blue, desaturated. [T-android-accent-blue-parity]
//
// Was a teal (#2E8B8B / #4DD9D9) that predated iOS settling on blue. The hue
// now comes from iOS Assets.xcassets/AccentColor.colorset (sRGB components
// r0.212 g0.525 b0.933 -> #3686EE light, r0.329 g0.565 b0.894 -> #5490E4 dark),
// but iOS's saturation (84% / 73%) read as glaring on Android's darker
// surfaces, so SATURATION is dialled back ~30% with hue and lightness kept:
//   light  #3686EE  S84% L57%  ->  #528AD2  S59% L57%
//   dark   #5490E4  S73% L61%  ->  #6A94CE  S51% L61%
//
// Lightness is deliberately NOT raised, which is the other way to "lighten".
// It would have softened dark mode further but pushed light-mode contrast on
// white from 3.62 to 2.62 — below WCAG AA's 4.5 for text. Desaturating keeps
// dark mode at 5.93 (passing) and leaves light mode where it was.
//
// Names keep the `Teal` prefix only to avoid churning 90+ call sites; the
// value is the contract, not the name.
// MinisPro 2.1 — Glacial Glass × Obsidian/Frost Brand DNA
// Completely replaces OpenMinis's legacy teal/beige palette across all 58 screens.
private val TealPrimary = Color(0xFF2F6BFF)
private val TealOnPrimary = Color(0xFFFFFFFF)
private val TealPrimaryContainer = Color(0xFFDCE7FF)
private val TealOnPrimaryContainer = Color(0xFF0A2463)
private val TealSecondary = Color(0xFF475569)
private val TealOnSecondary = Color(0xFFFFFFFF)
private val TealSecondaryContainer = Color(0xFFE2E8F0)
private val TealOnSecondaryContainer = Color(0xFF0F172A)
private val TealTertiary = Color(0xFF0F766E)
private val TealOnTertiary = Color(0xFFFFFFFF)
private val TealTertiaryContainer = Color(0xFFCCFBF1)
private val TealOnTertiaryContainer = Color(0xFF042F2E)
private val TealBackground = Color(0xFFF4F6FA)
private val TealOnBackground = Color(0xFF0F172A)
private val TealSurface = Color(0xFFF4F6FA)
private val TealOnSurface = Color(0xFF0F172A)
private val TealSurfaceVariant = Color(0xFFE6EAF2)
private val TealOnSurfaceVariant = Color(0xFF475569)
private val TealOutline = Color(0xFFCBD5E1)

private val TealDarkPrimary = Color(0xFF5B8EFF)
private val TealDarkOnPrimary = Color(0xFF041436)
private val TealDarkPrimaryContainer = Color(0xFF1A3266)
private val TealDarkOnPrimaryContainer = Color(0xFFDCE7FF)
private val TealDarkSecondary = Color(0xFFAAB4C8)
private val TealDarkOnSecondary = Color(0xFF0F172A)
private val TealDarkSecondaryContainer = Color(0xFF1E2433)
private val TealDarkOnSecondaryContainer = Color(0xFFE2E8F0)
private val TealDarkBackground = Color(0xFF05070B)
private val TealDarkOnBackground = Color(0xFFF1F5F9)
private val TealDarkSurface = Color(0xFF05070B)
private val TealDarkOnSurface = Color(0xFFF1F5F9)
private val TealDarkSurfaceVariant = Color(0xFF1E2433)
private val TealDarkOnSurfaceVariant = Color(0xFF94A3B8)
private val TealDarkOutline = Color(0xFF334155)

// MinisPro modern frosted grouped surfaces
private val NeutralGroupedBg = Color(0xFFF4F6FA)
private val NeutralGroupedCard = Color(0xFFFFFFFF)
private val NeutralGroupedCardElevated = Color(0xFFF8FAFC)
private val NeutralOutline = Color(0xFFE2E8F0)

private val NeutralDarkGroupedBg = Color(0xFF05070B)
private val NeutralDarkGroupedCard = Color(0xFF12151C)
private val NeutralDarkGroupedCardElevated = Color(0xFF1B1F29)
private val NeutralDarkOutline = Color(0xFF262C3A)

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = TealOnPrimary,
    primaryContainer = TealPrimaryContainer,
    onPrimaryContainer = TealOnPrimaryContainer,
    secondary = TealSecondary,
    onSecondary = TealOnSecondary,
    secondaryContainer = TealSecondaryContainer,
    onSecondaryContainer = TealOnSecondaryContainer,
    tertiary = TealTertiary,
    onTertiary = TealOnTertiary,
    tertiaryContainer = TealTertiaryContainer,
    onTertiaryContainer = TealOnTertiaryContainer,
    background = NeutralGroupedBg,
    onBackground = TealOnBackground,
    surface = NeutralGroupedBg,
    onSurface = TealOnSurface,
    surfaceVariant = NeutralGroupedCard,
    onSurfaceVariant = TealOnSurfaceVariant,
    surfaceContainerLowest = NeutralGroupedBg,
    surfaceContainerLow = NeutralGroupedCard,
    surfaceContainer = NeutralGroupedCard,
    surfaceContainerHigh = NeutralGroupedCardElevated,
    surfaceContainerHighest = NeutralGroupedCardElevated,
    outline = NeutralOutline,
    outlineVariant = NeutralOutline,
)

private val DarkColorScheme = darkColorScheme(
    primary = TealDarkPrimary,
    onPrimary = TealDarkOnPrimary,
    primaryContainer = TealDarkPrimaryContainer,
    onPrimaryContainer = TealDarkOnPrimaryContainer,
    secondary = TealDarkSecondary,
    onSecondary = TealDarkOnSecondary,
    secondaryContainer = TealDarkSecondaryContainer,
    onSecondaryContainer = TealDarkOnSecondaryContainer,
    background = NeutralDarkGroupedBg,
    onBackground = TealDarkOnBackground,
    surface = NeutralDarkGroupedBg,
    onSurface = TealDarkOnSurface,
    surfaceVariant = NeutralDarkGroupedCard,
    onSurfaceVariant = TealDarkOnSurfaceVariant,
    surfaceContainerLowest = NeutralDarkGroupedBg,
    surfaceContainerLow = NeutralDarkGroupedCard,
    surfaceContainer = NeutralDarkGroupedCard,
    surfaceContainerHigh = NeutralDarkGroupedCardElevated,
    surfaceContainerHighest = NeutralDarkGroupedCardElevated,
    outline = NeutralDarkOutline,
    outlineVariant = NeutralDarkOutline,
)

// App-wide FAB accent color (warm beige, matching iOS New Chat button).
// Reads from ChatPalette so it follows the in-app theme override (theme_mode pref),
// not android.isSystemInDarkTheme(), which only tracks the system setting.
@Composable
fun minisFabColor(): Color = LocalChatPalette.current.fabAccent

// App-wide shape system — larger corners for a modern, friendly feel
// DropdownMenu uses extraSmall, Dialog uses extraLarge, BottomSheet uses extraLarge
private val MinisShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),   // DropdownMenu, Tooltip, OutlinedTextField default
    small = RoundedCornerShape(14.dp),        // Chip, TextField
    medium = RoundedCornerShape(22.dp),       // Card, Snackbar
    large = RoundedCornerShape(28.dp),        // NavigationDrawer
    extraLarge = RoundedCornerShape(32.dp),   // Dialog, BottomSheet
)

@Composable
fun MinisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val typography = scaledTypography(fontScale)
    val chatPalette = if (darkTheme) DarkChatPalette else LightChatPalette
    val configuration = appThemeConfiguration(LocalConfiguration.current, darkTheme)

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = MinisShapes,
        typography = typography,
    ) {
        CompositionLocalProvider(
            LocalConfiguration provides configuration,
            LocalChatPalette provides chatPalette,
            com.openminis.app.ui.chat.LocalGlassPolicy provides com.openminis.app.ui.chat.rememberGlassPolicy(),
            content = content,
        )
    }
}

/**
 * [UI-261108-01] The composition's Configuration with the night mode of the
 * theme Minis actually uses. Compose's isSystemInDarkTheme() reads
 * LocalConfiguration's uiMode, and Material3's ModalBottomSheet uses it to set
 * its own dialog window's status and navigation bar icons. With the phone in
 * dark mode and Minis set to Light, every sheet turned the status bar icons
 * white over a light page (and the reverse with Minis set to Dark), although
 * the sheet does not cover the status bar. Resources (stringResource,
 * colorResource) read the Context, not this, so only theme decisions follow.
 */
@Composable
private fun appThemeConfiguration(base: android.content.res.Configuration, darkTheme: Boolean): android.content.res.Configuration {
    val mask = android.content.res.Configuration.UI_MODE_NIGHT_MASK
    val night = if (darkTheme) android.content.res.Configuration.UI_MODE_NIGHT_YES else android.content.res.Configuration.UI_MODE_NIGHT_NO
    return remember(base, darkTheme) {
        if (base.uiMode and mask == night) base
        else android.content.res.Configuration(base).apply { uiMode = (uiMode and mask.inv()) or night }
    }
}

/**
 * [T-multi-select-share] Re-themes a subtree light or dark regardless of the app's
 * own appearance, keeping the app's typography (font scale) and shapes. The chat
 * export uses it so a dark app can share a light page and the other way round:
 * every chat row reads its colours from MaterialTheme / LocalChatPalette.
 */
@Composable
fun MinisAppearance(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
    ) {
        CompositionLocalProvider(
            LocalChatPalette provides if (darkTheme) DarkChatPalette else LightChatPalette,
            content = content,
        )
    }
}

private fun TextStyle.scale(factor: Float): TextStyle =
    if (factor == 1f) this else copy(fontSize = fontSize * factor)

/**
 * [T-fa-locale] Each paragraph takes its direction from its own text, but
 * stays left-aligned.
 *
 * The app keeps a left-to-right layout in every language (LocaleWrap.forceLtr),
 * and under an LTR layout Compose otherwise lays every paragraph out LTR too.
 * Persian or Arabic text that mixes in Latin words ("کلیدهای API و ورود با OAuth") then
 * comes out in left-to-right word order, which a Persian reader reads
 * scrambled. Content direction fixes the word order; Left (not Start, which
 * would follow an RTL paragraph to the right edge) keeps every label where it
 * sits today. For left-to-right text both are what it already had.
 * Mirrored settings screens swap Left for Right (SettingsRtl.mirroredTypography).
 */
private fun TextStyle.bidi(): TextStyle =
    copy(textDirection = TextDirection.Content, textAlign = TextAlign.Left)

private fun scaledTypography(factor: Float): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.scale(factor).bidi(),
        displayMedium = base.displayMedium.scale(factor).bidi(),
        displaySmall = base.displaySmall.scale(factor).bidi(),
        headlineLarge = base.headlineLarge.scale(factor).bidi(),
        headlineMedium = base.headlineMedium.scale(factor).bidi(),
        headlineSmall = base.headlineSmall.scale(factor).bidi(),
        titleLarge = base.titleLarge.scale(factor).bidi(),
        titleMedium = base.titleMedium.scale(factor).bidi(),
        titleSmall = base.titleSmall.scale(factor).bidi(),
        bodyLarge = base.bodyLarge.scale(factor).bidi(),
        bodyMedium = base.bodyMedium.scale(factor).bidi(),
        bodySmall = base.bodySmall.scale(factor).bidi(),
        labelLarge = base.labelLarge.scale(factor).bidi(),
        labelMedium = base.labelMedium.scale(factor).bidi(),
        labelSmall = base.labelSmall.scale(factor).bidi(),
    )
}
