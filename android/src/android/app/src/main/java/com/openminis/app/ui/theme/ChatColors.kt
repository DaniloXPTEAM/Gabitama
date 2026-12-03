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
    // nanoMuse: the text ink on the user bubble, and the assistant's own pill
    // (a touch off the background, both themes).
    val onUserBubble: Color,
    val assistantBubble: Color,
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

// nanoMuse: the TAMA chat canvas and bubbles use the same warm palette as the home shell.
// scripts/tama_delta.py reapplies the named properties after rebrand.py.
val LightChatPalette = ChatPalette(
    isDark = false,
    background = Color(0xFFFBF5F4),
    secondaryBg = Color(0xFFF6E9E8),
    inputBg = Color(0xFFFFFDFC),
    inputIconBg = Color(0xFFF3E1E2),
    inputIconBorder = Color.Transparent,
    inputBorder = Color(0xFFDCC3C6),
    primaryText = Color(0xFF2E2224),
    secondaryText = Color(0xFF6F5A5E),
    tertiaryText = Color(0xFF8C777B),
    disabledText = Color(0xFFAD9A9D),
    // nanoMuse: an amber-brown user bubble with white ink.
    userBubble = Color(0xFF9C4A5A),
    onUserBubble = Color(0xFFFFFFFF),
    assistantBubble = Color(0xFFF4E2E4),
    toolBg = Color(0xFFF6E9E8),
    toolBorder = Color(0x14000000),
    toolCapsuleBg = Color(0xFFF3E1E2),
    separator = Color(0xFFE7D3D2),
    sendButton = Color(0xFF9C4A5A),
    sendButtonDisabled = Color(0x2E3C3C43),
    codeBlockBg = Color(0xFF1B1618),
    codeBlockText = Color(0xFFE5E5EA),
    inlineCodeBg = Color(0xFFF4E2E4),
    inlineCodeText = Color(0xFF9C4A5A),
    link = Color(0xFF9C4A5A),
    blockquoteBar = Color(0xFFB5667A),
    thinking = Color(0xFF9C4A5A),
    warningBg = Color(0x14FF9500),
    warningText = Color(0x73000000),
    tableBorder = Color(0x1F000000),
    inputShadow = Color.Transparent,
    toastBg = Color(0xFFF2D5DA),
    thumbnailBorder = Color(0x33808080),
    sheetHeaderBg = Color(0xFFFFFDFC),
    sheetHeaderBorder = Color(0x1A000000),
    fabAccent = Color(0xFF9C4A5A),
)

// nanoMuse: warm dark surfaces are layered so the composer and messages stay distinct.
val DarkChatPalette = ChatPalette(
    isDark = true,
    background = Color(0xFF120F11),
    secondaryBg = Color(0xFF1B1618),
    inputBg = Color(0xFF221B1D),
    inputIconBg = Color(0xFF2E2425),
    inputIconBorder = Color(0xFF3E302E),
    inputBorder = Color(0xFF3E302E),
    primaryText = Color(0xFFF5F1ED),
    secondaryText = Color(0xFFB5A9A5),
    tertiaryText = Color(0xFF8F8480),
    disabledText = Color(0xFF8D7D6D),
    // nanoMuse: honey with dark ink keeps the user bubble legible in dark mode.
    userBubble = Color(0xFFFFCF8C),
    onUserBubble = Color(0xFF4B2500),
    assistantBubble = Color(0xFF261F20),
    toolBg = Color(0xFF2E2425),
    toolBorder = Color(0xFF3E302E),
    toolCapsuleBg = Color(0xFF221B1D),
    separator = Color(0xFF3E302E),
    sendButton = Color(0xFFFFCF8C),
    sendButtonDisabled = Color(0x2EEBEBF5),
    codeBlockBg = Color(0xFF1B1618),
    codeBlockText = Color(0xFFE5E5EA),
    // nanoMuse: inline code remains a separate layer against both the canvas and code blocks.
    inlineCodeBg = Color(0xFF2E2425),
    inlineCodeText = Color(0xFFFFCF8C),
    link = Color(0xFFFFCF8C),
    blockquoteBar = Color(0xFFC99040),
    thinking = Color(0xFFFFCF8C),
    warningBg = Color(0x14FF9F0A),
    warningText = Color(0x73FFFFFF),
    tableBorder = Color(0xFF38383A),
    inputShadow = Color(0x80000000),
    toastBg = Color(0xFF3A2D22),
    thumbnailBorder = Color(0x20545458),
    sheetHeaderBg = Color(0xFF221B1D),
    sheetHeaderBorder = Color(0x33FFFFFF),
    fabAccent = Color(0xFFFFCF8C),
)

val LocalChatPalette = compositionLocalOf { DarkChatPalette }

// Short accessor: ChatColors.primaryText instead of LocalChatPalette.current.primaryText
val ChatColors: ChatPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalChatPalette.current
