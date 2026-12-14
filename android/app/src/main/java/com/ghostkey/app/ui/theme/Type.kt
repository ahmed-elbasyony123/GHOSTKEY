package com.ghostkey.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Canonical corner-radius scale across cards, bubbles, sheets, and pills. */
object GhostRadii {
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val sheet = 26.dp
    val pill = 32.dp
}

/**
 * Builds the Material 3 typography scale tuned for crisp bilingual (EN + AR) legibility
 * with generous line-heights that prevent Arabic ascender/descender clipping.
 */
fun buildGhostTypography(useSystemFont: Boolean = false): Typography {
    val family = if (useSystemFont) FontFamily.Default else FontFamily.SansSerif
    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 52.sp
        ),
        displayMedium = TextStyle(
            fontFamily = family,
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 44.sp
        ),
        displaySmall = TextStyle(
            fontFamily = family,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 36.sp
        ),
        headlineLarge = TextStyle(
            fontFamily = family,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 34.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 32.sp
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 30.sp
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 28.sp
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 24.sp
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 21.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 23.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 21.sp
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 18.sp
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 20.sp
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 16.sp
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 14.sp
        )
    )
}

val GhostTypography = buildGhostTypography(useSystemFont = false)

val TabularMonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    fontSize = 12.sp,
    fontWeight = FontWeight.Medium,
    lineHeight = 16.sp
)
