package com.ghostkey.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Eye-friendly Telegram-inspired GhostKey design tokens:
 * calm mist/navy chat canvases, soft sky-blue / deep-night outgoing bubbles,
 * and clean neutral cards in both Light and Dark modes.
 */
@Immutable
data class GhostKeyPalette(
    val isDark: Boolean,
    val background: Color,
    val chatBackground: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val bubbleOutgoing: Color,
    val bubbleOutgoingText: Color,
    val bubbleOutgoingSubtext: Color,
    val bubbleIncoming: Color,
    val bubbleIncomingText: Color,
    val bubbleIncomingSubtext: Color,
    val accent: Color,
    val accentText: Color,
    val connected: Color,
    val connecting: Color,
    val error: Color,
    val navIsland: Color,
    val navIslandBorder: Color,
    val navActive: Color,
    val navInactive: Color,
    val selectionHighlight: Color
)

val LightGhostPalette = GhostKeyPalette(
    isDark = false,
    background = Color(0xFFFFFFFF),
    chatBackground = Color(0xFFEAF0F6),
    surface = Color(0xFFF6F8FA),
    surfaceVariant = Color(0xFFEBF0F5),
    divider = Color(0xFFE3E8EE),
    textPrimary = Color(0xFF17212B),
    textSecondary = Color(0xFF7D8B99),
    textTertiary = Color(0xFFA0ACB8),
    bubbleOutgoing = Color(0xFFD8EDFF),
    bubbleOutgoingText = Color(0xFF102233),
    bubbleOutgoingSubtext = Color(0xFF537594),
    bubbleIncoming = Color(0xFFFFFFFF),
    bubbleIncomingText = Color(0xFF17212B),
    bubbleIncomingSubtext = Color(0xFF7D8B99),
    accent = Color(0xFF2AABEE),
    accentText = Color(0xFFFFFFFF),
    connected = Color(0xFF34C759),
    connecting = Color(0xFFFF9500),
    error = Color(0xFFFF3B30),
    navIsland = Color(0xFFFFFFFF),
    navIslandBorder = Color(0xFFE3E8EE),
    navActive = Color(0xFF2AABEE),
    navInactive = Color(0xFF7D8B99),
    selectionHighlight = Color(0x182AABEE)
)

val DarkGhostPalette = GhostKeyPalette(
    isDark = true,
    background = Color(0xFF0E1621),
    chatBackground = Color(0xFF0A1017),
    surface = Color(0xFF17212B),
    surfaceVariant = Color(0xFF212E3B),
    divider = Color(0xFF212C38),
    textPrimary = Color(0xFFF5F8FA),
    textSecondary = Color(0xFF8393A3),
    textTertiary = Color(0xFF5B6B7C),
    bubbleOutgoing = Color(0xFF2B5278),
    bubbleOutgoingText = Color(0xFFF5F8FA),
    bubbleOutgoingSubtext = Color(0xFF8FB4D9),
    bubbleIncoming = Color(0xFF182533),
    bubbleIncomingText = Color(0xFFF5F8FA),
    bubbleIncomingSubtext = Color(0xFF7E8F9F),
    accent = Color(0xFF3FA9F5),
    accentText = Color(0xFFFFFFFF),
    connected = Color(0xFF30D158),
    connecting = Color(0xFFFF9F0A),
    error = Color(0xFFFF453A),
    navIsland = Color(0xFF17212B),
    navIslandBorder = Color(0xFF243240),
    navActive = Color(0xFF3FA9F5),
    navInactive = Color(0xFF7E8F9F),
    selectionHighlight = Color(0x283FA9F5)
)

/** Hash-seeded quiet Telegram-like avatar colors with pleasant muted saturation. */
val AvatarSwatchColors = listOf(
    Color(0xFF5B8DEF),
    Color(0xFF52A87E),
    Color(0xFFE08B4B),
    Color(0xFF8E74D6),
    Color(0xFFD66B84),
    Color(0xFF4BA3B5),
    Color(0xFF7D8B99),
    Color(0xFFB58D4C)
)

fun avatarColorFor(seed: String): Color {
    if (seed.isEmpty()) return AvatarSwatchColors[0]
    val idx = (seed.hashCode() and Int.MAX_VALUE) % AvatarSwatchColors.size
    return AvatarSwatchColors[idx]
}
