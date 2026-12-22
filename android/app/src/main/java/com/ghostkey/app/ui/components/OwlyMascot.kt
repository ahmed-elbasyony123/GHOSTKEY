package com.ghostkey.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ghostkey.app.R
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberReducedMotion
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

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

    // Stylized storybook tree branch for Owly's flight-to-perch entrance (320x76 viewBox)
    val branchBody = parse("M 14 48 C 68 38 134 33 202 36 C 244 38 280 30 306 18 C 309 22 308 27 304 31 C 276 44 238 51 198 50 C 132 48 72 53 20 62 C 12 60 10 53 14 48 Z")
    val branchHighlight = parse("M 32 47 C 86 39 146 36 206 39 C 240 40 270 34 294 24")
    val leafGreen = parse("M 268 14 C 276 4 294 4 298 12 C 292 22 276 23 268 14 Z")
    val leafCyan = parse("M 254 20 C 248 8 260 1 269 6 C 269 14 262 20 254 20 Z")

    val ink = Color(0xFF0D2238)
    val branchFill = Color(0xFF5B3D2E)
    val branchLight = Color(0xFF865E48)
    val emerald = Color(0xFF22C55E)
    val skyCyan = Color(0xFF38BDF8)
    val faceWhite = Color(0xFFF1F7FD)
    val irisGold = Color(0xFFFDBD1B)
    val beakAmber = Color(0xFFFDA619)
}

/**
 * GhostKey's studio-illustrated Concept-A Owly Mascot using native transparent WebP
 * stickers (`drawable-nodpi/owly_*.webp`) with expressive motion:
 * - On WAVING at hero/onboarding sizes (>= 96.dp), Owly flies in from afar on a curved arc
 *   and lands with squash & stretch onto a flexing tree branch.
 * - Across all other moods, Owly responds with gentle breathing, spring hops, and error shakes.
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

    val showBranchLanding = effectiveMood == OwlyMood.WAVING && size >= 96.dp

    val drawableRes = remember(effectiveMood) {
        when (effectiveMood) {
            OwlyMood.WAVING -> R.drawable.owly_waving
            OwlyMood.CURIOUS -> R.drawable.owly_curious
            OwlyMood.SHY_PIN -> R.drawable.owly_shy_pin
            OwlyMood.KEYGEN -> R.drawable.owly_keygen
            OwlyMood.VERIFIED -> R.drawable.owly_verified
            OwlyMood.LOCKED -> R.drawable.owly_locked
        }
    }

    // Calm ambient breathing float
    val infinite = rememberInfiniteTransition(label = "OwlyBreathing")
    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyBreathPhase"
    )

    // Flight-from-afar entrance onto tree branch
    val flyX = remember { Animatable(if (showBranchLanding && !reducedMotion) 140f else 0f) }
    val flyY = remember { Animatable(if (showBranchLanding && !reducedMotion) -120f else 0f) }
    val flyScaleX = remember { Animatable(if (showBranchLanding && !reducedMotion) 0.25f else 1f) }
    val flyScaleY = remember { Animatable(if (showBranchLanding && !reducedMotion) 0.25f else 1f) }
    val flyRot = remember { Animatable(if (showBranchLanding && !reducedMotion) -18f else 0f) }
    val branchDipY = remember { Animatable(0f) }

    LaunchedEffect(showBranchLanding, reducedMotion) {
        if (!showBranchLanding || reducedMotion) {
            flyX.snapTo(0f)
            flyY.snapTo(0f)
            flyScaleX.snapTo(1f)
            flyScaleY.snapTo(1f)
            flyRot.snapTo(0f)
            branchDipY.snapTo(0f)
            return@LaunchedEffect
        }
        // Swoop in from afar along curved arc
        launch { flyX.animateTo(0f, tween(760, easing = FastOutSlowInEasing)) }
        launch {
            flyY.animateTo(-18f, tween(520, easing = FastOutSlowInEasing))
            flyY.animateTo(6f, tween(180, easing = FastOutSlowInEasing))
            flyY.animateTo(0f, GhostSprings.Snappy)
        }
        launch {
            flyScaleX.animateTo(0.95f, tween(540, easing = FastOutSlowInEasing))
            flyScaleX.animateTo(1.07f, tween(150))
            flyScaleX.animateTo(1f, GhostSprings.Snappy)
        }
        launch {
            flyScaleY.animateTo(1.05f, tween(540, easing = FastOutSlowInEasing))
            flyScaleY.animateTo(0.92f, tween(150))
            flyScaleY.animateTo(1f, GhostSprings.Snappy)
        }
        launch {
            flyRot.animateTo(8f, tween(420, easing = FastOutSlowInEasing))
            flyRot.animateTo(-4f, tween(220))
            flyRot.animateTo(0f, GhostSprings.Snappy)
        }
        // Branch flexes downward right as Owly lands
        delay(560L)
        branchDipY.animateTo(9f, tween(130, easing = FastOutSlowInEasing))
        branchDipY.animateTo(0f, GhostSprings.Snappy)
    }

    // Subtle spring hop on mood / trigger changes (non-landing moods)
    val hopOffsetY = remember { Animatable(0f) }
    LaunchedEffect(hopTrigger, reducedMotion) {
        if (reducedMotion || hopTrigger == null || showBranchLanding) return@LaunchedEffect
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

    val breathY = if (reducedMotion) 0f else sin(breathPhase) * 3.5f
    val breathRot = if (reducedMotion) 0f else sin(breathPhase) * (if (effectiveMood == OwlyMood.CURIOUS) 2.2f else 1.1f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        if (showBranchLanding) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(size * 0.24f)
                    .graphicsLayer { translationY = branchDipY.value }
            ) {
                val sx = this.size.width / 320f
                val sy = this.size.height / 76f
                scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                    drawPath(OwlyEmblemPaths.branchBody, OwlyEmblemPaths.branchFill)
                    drawPath(
                        OwlyEmblemPaths.branchBody,
                        OwlyEmblemPaths.ink,
                        style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        OwlyEmblemPaths.branchHighlight,
                        OwlyEmblemPaths.branchLight.copy(alpha = 0.72f),
                        style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                    )
                    drawPath(OwlyEmblemPaths.leafGreen, OwlyEmblemPaths.emerald)
                    drawPath(OwlyEmblemPaths.leafGreen, OwlyEmblemPaths.ink, style = Stroke(width = 3.2f))
                    drawPath(OwlyEmblemPaths.leafCyan, OwlyEmblemPaths.skyCyan)
                    drawPath(OwlyEmblemPaths.leafCyan, OwlyEmblemPaths.ink, style = Stroke(width = 3f))
                }
            }
        }

        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = "Owly mascot",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (showBranchLanding) size * 0.10f else 0.dp)
                .graphicsLayer {
                    translationX = flyX.value + shakeX.value
                    translationY = flyY.value + hopOffsetY.value + breathY
                    scaleX = flyScaleX.value
                    scaleY = flyScaleY.value
                    rotationZ = flyRot.value + breathRot
                    alpha = stealthAlpha
                }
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
