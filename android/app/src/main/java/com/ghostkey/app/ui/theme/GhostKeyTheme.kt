package com.ghostkey.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.ghostkey.app.AppLanguage
import com.ghostkey.app.AppThemeMode
import com.ghostkey.app.data.AppFontScale
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.strings.AppStrings
import com.ghostkey.app.ui.strings.ArStrings
import com.ghostkey.app.ui.strings.EnStrings

val LocalGhostPalette = staticCompositionLocalOf { LightGhostPalette }
val LocalGhostStrings = staticCompositionLocalOf { EnStrings }

object GhostTheme {
    val colors: GhostKeyPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalGhostPalette.current

    val strings: AppStrings
        @Composable
        @ReadOnlyComposable
        get() = LocalGhostStrings.current

    val isRtl: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalLayoutDirection.current == LayoutDirection.Rtl
}

fun RelayStatus.statusColor(palette: GhostKeyPalette): Color = when (this) {
    RelayStatus.CONNECTED -> palette.connected
    RelayStatus.BUILDING_CIRCUIT -> palette.connecting
    RelayStatus.ORBOT_NOT_RUNNING,
    RelayStatus.TIMED_OUT,
    RelayStatus.AUTH_FAILED,
    RelayStatus.DISCONNECTED -> palette.error
}

fun RelayStatus.statusLabel(strings: AppStrings): String = when (this) {
    RelayStatus.CONNECTED -> strings.statusConnected
    RelayStatus.BUILDING_CIRCUIT -> strings.statusConnecting
    RelayStatus.ORBOT_NOT_RUNNING -> strings.statusTorNotRunning
    RelayStatus.TIMED_OUT -> strings.statusTimedOut
    RelayStatus.AUTH_FAILED -> strings.statusAuthFailed
    RelayStatus.DISCONNECTED -> strings.statusDisconnected
}

@Composable
fun GhostKeyTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    language: AppLanguage = AppLanguage.EN,
    fontScale: AppFontScale = AppFontScale.DEFAULT,
    useSystemFont: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) DarkGhostPalette else LightGhostPalette
    val strings = if (language == AppLanguage.AR) ArStrings else EnStrings
    val layoutDir = if (language == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr
    val baseDensity = LocalDensity.current
    val effectiveDensity = remember(baseDensity, fontScale) {
        Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * fontScale.multiplier).coerceIn(0.75f, 1.8f)
        )
    }
    val typography = remember(useSystemFont) { buildGhostTypography(useSystemFont) }
    val fontFamily = if (useSystemFont) FontFamily.Default else FontFamily.SansSerif
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    val materialScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            secondary = palette.navActive,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceVariant,
            error = palette.error,
            onPrimary = palette.accentText,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            secondary = palette.navActive,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceVariant,
            error = palette.error,
            onPrimary = palette.accentText,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider
        )
    }

    CompositionLocalProvider(
        LocalGhostPalette provides palette,
        LocalGhostStrings provides strings,
        LocalLayoutDirection provides layoutDir,
        LocalDensity provides effectiveDensity
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = typography
        ) {
            CompositionLocalProvider(
                LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = fontFamily),
                content = content
            )
        }
    }
}
