package com.ghostkey.relay.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Cohesive GhostKey Guardian Nocturne (dark) & Crisp Porcelain (light) palette tokens
 * matching `com.ghostkey.app.ui.theme.Color.kt`.
 */
@Immutable
data class RelayPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentText: Color,
    val connected: Color,
    val connectedSoft: Color,
    val onConnected: Color,
    val warning: Color,
    val warningSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val owlyAmber: Color
)

val DarkRelayPalette = RelayPalette(
    isDark = true,
    background = Color(0xFF0F1724),
    surface = Color(0xFF172231),
    surfaceVariant = Color(0xFF202F42),
    divider = Color(0xFF243347),
    textPrimary = Color(0xFFF3F7FB),
    textSecondary = Color(0xFF9AAABB),
    textTertiary = Color(0xFF7B8FA3),
    accent = Color(0xFF38BDF8),
    accentSoft = Color(0x2638BDF8),
    accentText = Color(0xFF04131E),
    connected = Color(0xFF34D399),
    connectedSoft = Color(0x2434D399),
    onConnected = Color(0xFF041E12),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0x24FBBF24),
    error = Color(0xFFF87171),
    errorSoft = Color(0x24F87171),
    owlyAmber = Color(0xFFFBBF24)
)

val LightRelayPalette = RelayPalette(
    isDark = false,
    background = Color(0xFFF6F9FC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEDF3F9),
    divider = Color(0xFFDDE6F0),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textTertiary = Color(0xFF64748B),
    accent = Color(0xFF0284C7),
    accentSoft = Color(0x1A0284C7),
    accentText = Color(0xFFFFFFFF),
    connected = Color(0xFF15803D),
    connectedSoft = Color(0x1A15803D),
    onConnected = Color(0xFFFFFFFF),
    warning = Color(0xFFB45309),
    warningSoft = Color(0x1AB45309),
    error = Color(0xFFDC2626),
    errorSoft = Color(0x1ADC2626),
    owlyAmber = Color(0xFFD97706)
)
