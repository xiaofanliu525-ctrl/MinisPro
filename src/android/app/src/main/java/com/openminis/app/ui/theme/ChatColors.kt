package com.openminis.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

// Semantic chat colors mirroring iOS ChatColors (AIChatView.swift).
// Resolved from LocalChatPalette, which is provided by MinisTheme.
//
// iOS reference:
//   systemBackground        -> background
//   secondarySystemBackground -> secondaryBg
//   tertiarySystemFill      -> userBubble
//   tertiarySystemGroupedBackground -> toolBg
//   label                   -> primaryText
//   secondaryLabel          -> secondaryText
//   tertiaryLabel           -> tertiaryText
//   quaternaryLabel         -> sendButtonDisabled
//   separator               -> border
//   systemGray6             -> inlineCodeBg / toolCapsuleBg
@Immutable
data class ChatPalette(
    val isDark: Boolean,
    val background: Color,
    val secondaryBg: Color,
    val inputBg: Color,
    val inputIconBg: Color,
    val inputIconBorder: Color,
    val inputBorder: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val tertiaryText: Color,
    val disabledText: Color,
    val userBubble: Color,
    val toolBg: Color,
    val toolBorder: Color,
    val toolCapsuleBg: Color,
    val separator: Color,
    val sendButton: Color,
    val sendButtonDisabled: Color,
    val codeBlockBg: Color,
    val codeBlockText: Color,
    val inlineCodeBg: Color,
    val inlineCodeText: Color,
    val link: Color,
    val blockquoteBar: Color,
    val thinking: Color,
    val warningBg: Color,
    val warningText: Color,
    val tableBorder: Color,
    val inputShadow: Color,
    val toastBg: Color,
    val thumbnailBorder: Color,
    val sheetHeaderBg: Color,
    val sheetHeaderBorder: Color,
    val fabAccent: Color,
)

val LightChatPalette = ChatPalette(
    isDark = false,
    background = Color(0xFFF4F6FA),
    secondaryBg = Color(0xFFE9EDF5),
    inputBg = Color(0xFFFFFFFF),
    inputIconBg = Color(0xFFEEF2F9),
    inputIconBorder = Color(0x140F172A),
    inputBorder = Color(0x1F0F172A),
    primaryText = Color(0xFF0F172A),
    secondaryText = Color(0xFF526075),
    tertiaryText = Color(0x80526075),
    disabledText = Color(0x47526075),
    userBubble = Color(0xFFE3ECFF),
    toolBg = Color(0xFFFFFFFF),
    toolBorder = Color(0x140F172A),
    toolCapsuleBg = Color(0xFFEEF2F9),
    separator = Color(0x1A0F172A),
    sendButton = Color(0xFF2F6BFF),
    sendButtonDisabled = Color(0x280F172A),
    codeBlockBg = Color(0xFF0F172A),
    codeBlockText = Color(0xFF6EE7B7),
    inlineCodeBg = Color(0xFFEAF0FA),
    inlineCodeText = Color(0xFF2F6BFF),
    link = Color(0xFF2F6BFF),
    blockquoteBar = Color(0xFF5B8EFF),
    thinking = Color(0xFF6D28D9),
    warningBg = Color(0x18F59E0B),
    warningText = Color(0xFFB45309),
    tableBorder = Color(0x1F0F172A),
    inputShadow = Color(0x120F172A),
    toastBg = Color(0x222F6BFF),
    thumbnailBorder = Color(0x220F172A),
    sheetHeaderBg = Color(0xFFFFFFFF),
    sheetHeaderBorder = Color(0x140F172A),
    fabAccent = Color(0xFF2F6BFF),
)

// T153: Android-specific dark palette tweaks. iOS borrows the system
// palette (#1C1C1E / #2C2C2E etc.) which reads as "layered dark grey"
// on a 1000+ nit display, but on a typical Android phone (Pixel 6 ≈
// 500 nits, mid-range OEMs even less) those layers crush together
// into a single near-black wash and the user can't tell tool capsules
// from background or input from message list. Lift the non-background
// layers ~6-10% so the contrast survives the brightness gap; the pure
// `background` itself stays #000 because every other color is keyed
// to "darker than this".
val DarkChatPalette = ChatPalette(
    isDark = true,
    background = Color(0xFF05070B),
    secondaryBg = Color(0xFF12151C),
    inputBg = Color(0xFF161A24),
    inputIconBg = Color(0xFF1C212E),
    inputIconBorder = Color(0xFF2B3242),
    inputBorder = Color(0x29FFFFFF),
    primaryText = Color(0xFFF1F5F9),
    secondaryText = Color(0xFF94A3B8),
    tertiaryText = Color(0x7594A3B8),
    disabledText = Color(0x4094A3B8),
    userBubble = Color(0xFF1D2E54),
    toolBg = Color(0xFF171B26),
    toolBorder = Color(0x1FFFFFFF),
    toolCapsuleBg = Color(0xFF191D28),
    separator = Color(0x1FFFFFFF),
    sendButton = Color(0xFF5B8EFF),
    sendButtonDisabled = Color(0x2E94A3B8),
    codeBlockBg = Color(0xFF0D111A),
    codeBlockText = Color(0xFF6EE7B7),
    inlineCodeBg = Color(0xFF1F2738),
    inlineCodeText = Color(0xFF93C5FD),
    link = Color(0xFF60A5FA),
    blockquoteBar = Color(0xFF5B8EFF),
    thinking = Color(0xFFA78BFA),
    warningBg = Color(0x1CF59E0B),
    warningText = Color(0xFFFCD34D),
    tableBorder = Color(0x24FFFFFF),
    inputShadow = Color(0x99000000),
    toastBg = Color(0x2A5B8EFF),
    thumbnailBorder = Color(0x24FFFFFF),
    sheetHeaderBg = Color(0xFF12151C),
    sheetHeaderBorder = Color(0x1FFFFFFF),
    fabAccent = Color(0xFF4D7CFE),
)

val LocalChatPalette = compositionLocalOf { LightChatPalette }

// Short accessor: ChatColors.primaryText instead of LocalChatPalette.current.primaryText
val ChatColors: ChatPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalChatPalette.current
