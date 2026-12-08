package com.ghostkey.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * GhostKey Signature design tokens:
 * - Dark mode: Midnight Indigo / Guardian Nocturne with Electric Cyan & Owly Amber accents.
 * - Light mode: Crisp Porcelain / Ice Mist with WCAG AA (4.5:1+) Guardian Cyan & Deep Emerald.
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
    val onConnected: Color,
    val connecting: Color,
    val connectingSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val owlyAmber: Color,
    val navIsland: Color,
    val navIslandBorder: Color,
    val navActive: Color,
    val navInactive: Color,
    val selectionHighlight: Color
)

val LightGhostPalette = GhostKeyPalette(
    isDark = false,
    background = Color(0xFFF6F9FC),
    chatBackground = Color(0xFFE6EEF6),
    chatPatternTint = Color(0x121B3752),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEDF3F9),
    surfaceElevated = Color(0xFFFFFFFF),
    frostedBar = Color(0xF7F6F9FC),
    scrim = Color(0x52091322),
    divider = Color(0xFFDDE6F0),
    bubbleIncomingBorder = Color(0x140F172A),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textTertiary = Color(0xFF64748B),
    bubbleOutgoing = Color(0xFFD6EEFF),
    bubbleOutgoingText = Color(0xFF082032),
    bubbleOutgoingSubtext = Color(0xFF285575),
    bubbleIncoming = Color(0xFFFFFFFF),
    bubbleIncomingText = Color(0xFF0F172A),
    bubbleIncomingSubtext = Color(0xFF64748B),
    accent = Color(0xFF0284C7),
    accentSoft = Color(0x1A0284C7),
    accentText = Color(0xFFFFFFFF),
    connected = Color(0xFF15803D),
    connectedSoft = Color(0x1A15803D),
    onConnected = Color(0xFFFFFFFF),
    connecting = Color(0xFFB45309),
    connectingSoft = Color(0x1AB45309),
    error = Color(0xFFDC2626),
    errorSoft = Color(0x1ADC2626),
    owlyAmber = Color(0xFFD97706),
    navIsland = Color(0xFAFFFFFF),
    navIslandBorder = Color(0xFFD8E2EE),
    navActive = Color(0xFF0284C7),
    navInactive = Color(0xFF64748B),
    selectionHighlight = Color(0x1A0284C7)
)

val DarkGhostPalette = GhostKeyPalette(
    isDark = true,
    background = Color(0xFF0F1724),
    chatBackground = Color(0xFF0C1420),
    chatPatternTint = Color(0x14DCEEFF),
    surface = Color(0xFF172231),
    surfaceVariant = Color(0xFF202F42),
    surfaceElevated = Color(0xFF25364C),
    frostedBar = Color(0xF5141E2C),
    scrim = Color(0x78060B12),
    divider = Color(0xFF243347),
    bubbleIncomingBorder = Color(0x1AFFFFFF),
    textPrimary = Color(0xFFF3F7FB),
    textSecondary = Color(0xFF9AAABB),
    textTertiary = Color(0xFF7B8FA3),
    bubbleOutgoing = Color(0xFF1E4C75),
    bubbleOutgoingText = Color(0xFFF3F8FD),
    bubbleOutgoingSubtext = Color(0xFF8CC4F0),
    bubbleIncoming = Color(0xFF182536),
    bubbleIncomingText = Color(0xFFF3F7FB),
    bubbleIncomingSubtext = Color(0xFF889BB0),
    accent = Color(0xFF38BDF8),
    accentSoft = Color(0x2638BDF8),
    accentText = Color(0xFF04131E),
    connected = Color(0xFF34D399),
    connectedSoft = Color(0x2434D399),
    onConnected = Color(0xFF041E12),
    connecting = Color(0xFFFBBF24),
    connectingSoft = Color(0x24FBBF24),
    error = Color(0xFFF87171),
    errorSoft = Color(0x24F87171),
    owlyAmber = Color(0xFFFBBF24),
    navIsland = Color(0xF5172231),
    navIslandBorder = Color(0xFF2A3B52),
    navActive = Color(0xFF38BDF8),
    navInactive = Color(0xFF8598AD),
    selectionHighlight = Color(0x2838BDF8)
)

/** Hash-seeded curated avatar palette with balanced vibrancy across dark & light surfaces. */
val AvatarSwatchColors = listOf(
    Color(0xFF3B82F6),
    Color(0xFF10B981),
    Color(0xFFF59E0B),
    Color(0xFF8B5CF6),
    Color(0xFFEC4899),
    Color(0xFF06B6D4),
    Color(0xFF6366F1),
    Color(0xFF14B8A6)
)

fun avatarColorFor(seed: String): Color {
    if (seed.isEmpty()) return AvatarSwatchColors[0]
    val idx = (seed.hashCode() and Int.MAX_VALUE) % AvatarSwatchColors.size
    return AvatarSwatchColors[idx]
}
