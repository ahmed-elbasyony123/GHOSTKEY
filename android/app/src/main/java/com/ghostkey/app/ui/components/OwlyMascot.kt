package com.ghostkey.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.ghostkey.app.R
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberReducedMotion
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.delay

enum class OwlyMood {
    WAVING,
    CURIOUS,
    SHY_PIN,
    KEYGEN,
    VERIFIED,
    LOCKED
}

private object OwlyEmblemPaths {
    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

    val miniBody = parse("M 17 14 L 25 22 C 28 20 36 20 39 22 L 47 14 C 48 21 46 27 44 31 C 45 38 41 48 32 52 C 23 48 19 38 20 31 C 18 27 16 21 17 14 Z")
    val miniFace = parse("M 21 25 C 19 30 22 37 32 40 C 42 37 45 30 43 25 C 39 22 35 25 32 28 C 29 25 25 22 21 25 Z")
    val miniBeak = parse("M 32 31 L 34.2 34 L 32 37.5 L 29.8 34 Z")

    val ink = Color(0xFF020E1C)
    val faceWhite = Color(0xFFF1F7FD)
    val irisGold = Color(0xFFFDBD1B)
    val beakAmber = Color(0xFFFDA619)
}

/**
 * GhostKey's expressive Lottie-powered Owly Mascot, sharing the exact same vector
 * JSON character animations (`res/raw/owly_*.json`) as the GhostKey website.
 */
@Composable
fun OwlyMascot(
    mood: OwlyMood = OwlyMood.WAVING,
    hideEyes: Boolean = false,
    isStealth: Boolean = false,
    hopTrigger: Any? = mood,
    errorTrigger: Any? = null,
    isError: Boolean = false,
    size: Dp = 112.dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val effectiveMood = when {
        hideEyes -> OwlyMood.SHY_PIN
        isError -> OwlyMood.LOCKED
        else -> mood
    }

    val rawRes = remember(effectiveMood) {
        when (effectiveMood) {
            OwlyMood.WAVING -> R.raw.owly_waving
            OwlyMood.CURIOUS -> R.raw.owly_curious
            OwlyMood.SHY_PIN -> R.raw.owly_shy_pin
            OwlyMood.KEYGEN -> R.raw.owly_keygen
            OwlyMood.VERIFIED -> R.raw.owly_verified
            OwlyMood.LOCKED -> R.raw.owly_locked
        }
    }

    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(rawRes))
    val progress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = !reducedMotion,
        iterations = LottieConstants.IterateForever,
        restartOnPlay = false
    )

    // Subtle spring hop on mood / trigger changes
    val hopOffsetY = remember { Animatable(0f) }
    LaunchedEffect(hopTrigger, reducedMotion) {
        if (reducedMotion || hopTrigger == null) return@LaunchedEffect
        hopOffsetY.animateTo(-10f, animationSpec = tween(110))
        hopOffsetY.animateTo(0f, animationSpec = GhostSprings.Snappy)
    }

    // Firm horizontal shake on PIN / unlock error
    val shakeX = remember { Animatable(0f) }
    LaunchedEffect(errorTrigger, reducedMotion) {
        if (reducedMotion || errorTrigger == null) return@LaunchedEffect
        val pattern = listOf(-12f, 12f, -9f, 9f, -5f, 5f, 0f)
        for (target in pattern) {
            shakeX.animateTo(target, animationSpec = tween(42))
        }
    }

    val stealthAlpha by animateFloatAsState(
        targetValue = if (isStealth) 0.88f else 1f,
        animationSpec = tween(220),
        label = "OwlyStealthAlpha"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationX = shakeX.value
                translationY = hopOffsetY.value
                alpha = stealthAlpha
            }
    ) {
        LottieAnimation(
            composition = composition,
            progress = { if (reducedMotion) 0f else progress },
            modifier = Modifier.size(size)
        )
    }
}

/**
 * Compact living Guardian Owly emblem for the Home screen top bar, reacting calmly to
 * live Tor/Relay status with a color-coded halo and subtle blink.
 */
@Composable
fun OwlyStatusEmblem(
    relayStatus: RelayStatus,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val reducedMotion = rememberReducedMotion()
    val haloTarget = when (relayStatus) {
        RelayStatus.CONNECTED -> palette.connected
        RelayStatus.BUILDING_CIRCUIT -> palette.connecting
        else -> palette.error
    }
    val haloColor by animateColorAsState(
        targetValue = haloTarget,
        animationSpec = tween(320),
        label = "OwlyEmblemHalo"
    )
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        while (true) {
            delay(4600L)
            isBlinking = true
            delay(110L)
            isBlinking = false
        }
    }
    val eyeScaleY by animateFloatAsState(
        targetValue = if (isBlinking) 0.15f else 1f,
        animationSpec = tween(75),
        label = "OwlyEmblemBlink"
    )

    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 64f
        scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
            drawCircle(color = haloColor, radius = 29f, center = Offset(32f, 32f))
            drawPath(OwlyEmblemPaths.miniBody, OwlyEmblemPaths.ink)
            drawPath(OwlyEmblemPaths.miniFace, OwlyEmblemPaths.faceWhite)
            scale(scaleX = 1f, scaleY = eyeScaleY, pivot = Offset(32f, 30f)) {
                drawCircle(OwlyEmblemPaths.irisGold, radius = 3.5f, center = Offset(26.5f, 30f))
                drawCircle(OwlyEmblemPaths.irisGold, radius = 3.5f, center = Offset(37.5f, 30f))
                drawCircle(OwlyEmblemPaths.ink, radius = 1.6f, center = Offset(26.5f, 30f))
                drawCircle(OwlyEmblemPaths.ink, radius = 1.6f, center = Offset(37.5f, 30f))
            }
            drawPath(OwlyEmblemPaths.miniBeak, OwlyEmblemPaths.beakAmber)
        }
    }
}
