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
    val chatPatternTint: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val frostedBar: Color,
    val scrim: Color,
    val divider: Color,
    val bubbleIncomingBorder: Color,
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
    val accentSoft: Color,
    val accentText: Color,
    val connected: Color,
    val connectedSoft: Color,
    val connecting: Color,
    val connectingSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val navIsland: Color,
    val navIslandBorder: Color,
    val navActive: Color,
    val navInactive: Color,
    val selectionHighlight: Color
)

val LightGhostPalette = GhostKeyPalette(
    isDark = false,
    background = Color(0xFFFFFFFF),
    chatBackground = Color(0xFFE6EEF6),
    chatPatternTint = Color(0x0A1B3752),
    surface = Color(0xFFF5F7FA),
    surfaceVariant = Color(0xFFEBF0F5),
    surfaceElevated = Color(0xFFFFFFFF),
    frostedBar = Color(0xFCFFFFFF),
    scrim = Color(0x4D0B141E),
    divider = Color(0xFFE3E8EE),
    bubbleIncomingBorder = Color(0x120E2235),
    textPrimary = Color(0xFF17212B),
    textSecondary = Color(0xFF5D6B78),
    textTertiary = Color(0xFF72808E),
    bubbleOutgoing = Color(0xFFD8EDFF),
    bubbleOutgoingText = Color(0xFF102233),
    bubbleOutgoingSubtext = Color(0xFF537594),
    bubbleIncoming = Color(0xFFFFFFFF),
    bubbleIncomingText = Color(0xFF17212B),
    bubbleIncomingSubtext = Color(0xFF7D8B99),
    accent = Color(0xFF2AABEE),
    accentSoft = Color(0x1F2AABEE),
    accentText = Color(0xFFFFFFFF),
    connected = Color(0xFF34C759),
    connectedSoft = Color(0x1F34C759),
    connecting = Color(0xFFFF9500),
    connectingSoft = Color(0x1FFF9500),
    error = Color(0xFFD92D20),
    errorSoft = Color(0x1AD92D20),
    navIsland = Color(0xFCFFFFFF),
    navIslandBorder = Color(0xFFDCE3EB),
    navActive = Color(0xFF2AABEE),
    navInactive = Color(0xFF748290),
    selectionHighlight = Color(0x1A2AABEE)
)

val DarkGhostPalette = GhostKeyPalette(
    isDark = true,
    background = Color(0xFF0E1621),
    chatBackground = Color(0xFF0B121A),
    chatPatternTint = Color(0x0AE6F0FA),
    surface = Color(0xFF17212B),
    surfaceVariant = Color(0xFF1F2D3B),
    surfaceElevated = Color(0xFF243445),
    frostedBar = Color(0xFC141E29),
    scrim = Color(0x7005090E),
    divider = Color(0xFF212C38),
    bubbleIncomingBorder = Color(0x14FFFFFF),
    textPrimary = Color(0xFFF5F8FA),
    textSecondary = Color(0xFF93A3B3),
    textTertiary = Color(0xFF7B8D9E),
    bubbleOutgoing = Color(0xFF2B5278),
    bubbleOutgoingText = Color(0xFFF5F8FA),
    bubbleOutgoingSubtext = Color(0xFF8FB4D9),
    bubbleIncoming = Color(0xFF182533),
    bubbleIncomingText = Color(0xFFF5F8FA),
    bubbleIncomingSubtext = Color(0xFF7E8F9F),
    accent = Color(0xFF3FA9F5),
    accentSoft = Color(0x263FA9F5),
    accentText = Color(0xFFFFFFFF),
    connected = Color(0xFF30D158),
    connectedSoft = Color(0x2430D158),
    connecting = Color(0xFFFF9F0A),
    connectingSoft = Color(0x24FF9F0A),
    error = Color(0xFFFF453A),
    errorSoft = Color(0x24FF453A),
    navIsland = Color(0xFC17212B),
    navIslandBorder = Color(0xFF253444),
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
