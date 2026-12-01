package com.ghostkey.app.ui.components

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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

enum class OwlyMood {
    WAVING,
    CURIOUS,
    SHY_PIN,
    KEYGEN,
    VERIFIED,
    LOCKED
}

/**
 * GhostKey's animated cartoon Owl mascot ("Owly"), drawn natively in Compose Canvas
 * with multi-layered gradient shading, expressive brows, secondary ear-tuft follow-through,
 * twinkling 4-point star sparkles, stealth visor glint, and F-Droid purity (0 binary assets).
 */
@Composable
fun OwlyMascot(
    mood: OwlyMood = OwlyMood.WAVING,
    hideEyes: Boolean = false,
    isStealth: Boolean = false,
    hopTrigger: Any? = mood,
    errorTrigger: Any? = null,
    size: Dp = 112.dp,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val infinite = rememberInfiniteTransition(label = "OwlyLife")

    val floatPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyFloat"
    )
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyWave"
    )
    val glintPhase by infinite.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "OwlyVisorGlint"
    )

    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3100L)
            isBlinking = true
            delay(115L)
            isBlinking = false
            // Occasional playful double-blink
            if ((System.currentTimeMillis() % 3L) == 0L) {
                delay(140L)
                isBlinking = true
                delay(100L)
                isBlinking = false
            }
        }
    }

    val hopOffset = remember { Animatable(0f) }
    val hopScale = remember { Animatable(1f) }
    LaunchedEffect(hopTrigger) {
        hopScale.animateTo(1.13f, tween(105, easing = FastOutSlowInEasing))
        hopOffset.animateTo(-15f, tween(145, easing = FastOutSlowInEasing))
        hopOffset.animateTo(0f, GhostSprings.Bouncy)
        hopScale.animateTo(1f, GhostSprings.Bouncy)
    }

    val headShake = remember { Animatable(0f) }
    val errorDrop = remember { Animatable(0f) }
    LaunchedEffect(errorTrigger) {
        if (errorTrigger == null || errorTrigger == 0 || errorTrigger == false) return@LaunchedEffect
        errorDrop.snapTo(1f)
        for (deg in listOf(-12f, 12f, -8f, 8f, -4f, 0f)) {
            headShake.animateTo(deg, tween(46, easing = FastOutSlowInEasing))
        }
        errorDrop.animateTo(0f, GhostSprings.Gentle)
    }

    val shouldCoverEyes = (mood == OwlyMood.SHY_PIN || mood == OwlyMood.LOCKED) && hideEyes
    val eyeCoverFraction by animateFloatAsState(
        targetValue = if (shouldCoverEyes) 1f - (errorDrop.value * 0.45f) else 0f,
        animationSpec = GhostSprings.Bouncy,
        label = "OwlyCoverEyes"
    )
    val stealthFraction by animateFloatAsState(
        targetValue = if (isStealth) 1f else 0f,
        animationSpec = GhostSprings.Snappy,
        label = "OwlyStealth"
    )
    val tiltTarget = when (mood) {
        OwlyMood.CURIOUS -> -6.5f
        OwlyMood.KEYGEN -> 4.5f
        OwlyMood.VERIFIED -> -3.5f
        else -> 0f
    }
    val animatedTilt by animateFloatAsState(
        targetValue = tiltTarget,
        animationSpec = GhostSprings.Gentle,
        label = "OwlyTilt"
    )
    val curiousBrowTarget by animateFloatAsState(
        targetValue = if (mood == OwlyMood.CURIOUS) 1f else 0f,
        animationSpec = GhostSprings.Snappy,
        label = "OwlyCuriousBrow"
    )

    val idleBobDp = sin(floatPhase) * when (mood) {
        OwlyMood.KEYGEN -> 5f
        OwlyMood.VERIFIED -> 4f
        else -> 3f
    }
    val earSwayDeg = sin(floatPhase - 0.6f) * 5.5f + (hopOffset.value * 0.55f)
    val breathScale = 1f + sin(floatPhase) * 0.018f
    val shadowScale = (1f + hopOffset.value / 38f).coerceIn(0.65f, 1.04f)

    val accentColor = palette.accent
    val bodyDark = if (palette.isDark) Color(0xFF215282) else Color(0xFF1F6DA6)
    val bodyLight = if (palette.isDark) Color(0xFF3E83C4) else Color(0xFF47A7EE)
    val crownHighlight = if (palette.isDark) Color(0xFF4D94D6) else Color(0xFF69BCFA)
    val bellyTop = if (palette.isDark) Color(0xFFF2F7FC) else Color(0xFFFFFFFF)
    val bellyBottom = if (palette.isDark) Color(0xFFD5E2F0) else Color(0xFFE8F1FA)
    val wingDark = if (palette.isDark) Color(0xFF173D61) else Color(0xFF15578B)
    val wingLight = if (palette.isDark) Color(0xFF2D6599) else Color(0xFF2B84C7)
    val beakMain = Color(0xFFFFA726)
    val beakHighlight = Color(0xFFFFCC80)
    val footColor = Color(0xFFFF9800)
    val blushColor = Color(0xFFFF8A80).copy(alpha = if (palette.isDark) 0.30f else 0.36f)

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = (idleBobDp + hopOffset.value).dp.toPx()
                val sx = hopScale.value
                val sy = 2f - sx
                scaleX = sx
                scaleY = sy
                rotationZ = animatedTilt + headShake.value
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.54f

        // Ground shadow reacts physically to Owly's hop height
        val shadowW = w * 0.56f * shadowScale
        drawOval(
            color = accentColor.copy(alpha = (if (palette.isDark) 0.18f else 0.13f) * shadowScale),
            topLeft = Offset(cx - shadowW / 2f, h * 0.875f - (hopOffset.value * 0.3f).dp.toPx()),
            size = Size(shadowW, h * 0.075f * shadowScale)
        )

        // Cute orange feet
        drawOwlFeet(cx = cx, footY = h * 0.84f, unit = w * 0.045f, color = footColor)

        // Articulated ear tufts with follow-through sway
        val leftTuftBase = Offset(cx - w * 0.21f, cy - h * 0.29f)
        rotate(degrees = -earSwayDeg, pivot = leftTuftBase) {
            drawEarTuft(leftTuftBase.x, leftTuftBase.y, w * 0.125f, h * 0.145f, isLeft = true, wingDark)
        }
        val rightTuftBase = Offset(cx + w * 0.21f, cy - h * 0.29f)
        rotate(degrees = earSwayDeg, pivot = rightTuftBase) {
            drawEarTuft(rightTuftBase.x, rightTuftBase.y, w * 0.125f, h * 0.145f, isLeft = false, wingDark)
        }

        // Chubby rounded cartoon body with layered gradient depth
        val bodyW = w * 0.64f
        val bodyH = h * 0.64f
        drawOval(
            color = bodyDark,
            topLeft = Offset(cx - bodyW / 2f, cy - bodyH * 0.52f),
            size = Size(bodyW, bodyH)
        )
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(bodyLight, bodyDark),
                startY = cy - bodyH * 0.49f,
                endY = cy + bodyH * 0.42f
            ),
            topLeft = Offset(cx - bodyW * 0.45f, cy - bodyH * 0.49f),
            size = Size(bodyW * 0.90f, bodyH * 0.88f)
        )

        // Subtle heart-shaped facial disc framing the eyes
        val eyeY = cy - h * 0.14f
        val eyeOffset = w * 0.145f
        val eyeOuterR = w * 0.148f
        drawCircle(
            color = crownHighlight.copy(alpha = 0.28f),
            radius = eyeOuterR * 1.18f,
            center = Offset(cx - eyeOffset, eyeY)
        )
        drawCircle(
            color = crownHighlight.copy(alpha = 0.28f),
            radius = eyeOuterR * 1.18f,
            center = Offset(cx + eyeOffset, eyeY)
        )

        // Cozy creamy breathing chest + feather arcs
        val bellyW = bodyW * 0.62f * breathScale
        val bellyH = bodyH * 0.50f * breathScale
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(bellyTop, bellyBottom),
                startY = cy - bodyH * 0.05f,
                endY = cy + bellyH * 0.95f
            ),
            topLeft = Offset(cx - bellyW / 2f, cy - bodyH * 0.05f),
            size = Size(bellyW, bellyH)
        )
        val featherStroke = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
        for (fx in listOf(-0.07f, 0f, 0.07f)) {
            val arcCenter = Offset(cx + w * fx, cy + h * 0.12f)
            drawArc(
                color = bodyLight.copy(alpha = 0.28f),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(arcCenter.x - w * 0.032f, arcCenter.y),
                size = Size(w * 0.064f, h * 0.03f),
                style = featherStroke
            )
        }

        // Left & Right facial eye discs
        drawCircle(color = Color.White, radius = eyeOuterR, center = Offset(cx - eyeOffset, eyeY))
        drawCircle(color = Color.White, radius = eyeOuterR, center = Offset(cx + eyeOffset, eyeY))

        drawCircle(
            color = bodyDark.copy(alpha = 0.25f),
            radius = eyeOuterR,
            center = Offset(cx - eyeOffset, eyeY),
            style = Stroke(width = w * 0.012f)
        )
        drawCircle(
            color = bodyDark.copy(alpha = 0.25f),
            radius = eyeOuterR,
            center = Offset(cx + eyeOffset, eyeY),
            style = Stroke(width = w * 0.012f)
        )

        // Expressive eyebrow feather arcs
        val browStroke = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
        val leftBrowLift = if (mood == OwlyMood.VERIFIED) -h * 0.022f else 0f
        val rightBrowLift = -curiousBrowTarget * h * 0.028f + leftBrowLift
        drawArc(
            color = wingDark,
            startAngle = 205f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(cx - eyeOffset - eyeOuterR * 0.8f, eyeY - eyeOuterR * 1.18f + leftBrowLift),
            size = Size(eyeOuterR * 1.6f, eyeOuterR * 0.65f),
            style = browStroke
        )
        drawArc(
            color = wingDark,
            startAngle = 225f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(cx + eyeOffset - eyeOuterR * 0.8f, eyeY - eyeOuterR * 1.18f + rightBrowLift),
            size = Size(eyeOuterR * 1.6f, eyeOuterR * 0.65f),
            style = browStroke
        )

        // Rosy cheek blush ovals
        drawOval(
            color = blushColor,
            topLeft = Offset(cx - eyeOffset - w * 0.105f, eyeY + eyeOuterR * 0.78f),
            size = Size(w * 0.105f, h * 0.050f)
        )
        drawOval(
            color = blushColor,
            topLeft = Offset(cx + eyeOffset, eyeY + eyeOuterR * 0.78f),
            size = Size(w * 0.105f, h * 0.050f)
        )

        // Pupils & sparkles OR happy crescent (VERIFIED) OR natural blink
        val pupilR = eyeOuterR * 0.56f
        val lookShiftX = when (mood) {
            OwlyMood.CURIOUS -> w * 0.020f
            OwlyMood.WAVING -> sin(floatPhase * 0.5f) * w * 0.012f
            else -> 0f
        }
        val lookShiftY = if (mood == OwlyMood.KEYGEN) -h * 0.018f else 0f
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * eyeOffset
            when {
                mood == OwlyMood.VERIFIED -> {
                    drawArc(
                        color = Color(0xFF14212E),
                        startAngle = 195f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(ex - pupilR, eyeY - pupilR * 0.35f),
                        size = Size(pupilR * 2f, pupilR * 1.1f),
                        style = Stroke(width = w * 0.030f, cap = StrokeCap.Round)
                    )
                }
                isBlinking -> {
                    drawArc(
                        color = Color(0xFF14212E),
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(ex - pupilR, eyeY - pupilR * 0.45f),
                        size = Size(pupilR * 2f, pupilR * 0.9f),
                        style = Stroke(width = w * 0.025f, cap = StrokeCap.Round)
                    )
                }
                else -> {
                    val px = ex + lookShiftX
                    val py = eyeY + lookShiftY
                    drawCircle(color = Color(0xFF14212E), radius = pupilR, center = Offset(px, py))
                    drawCircle(
                        color = Color.White,
                        radius = pupilR * 0.35f,
                        center = Offset(px - pupilR * 0.30f, py - pupilR * 0.30f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.78f),
                        radius = pupilR * 0.16f,
                        center = Offset(px + pupilR * 0.28f, py + pupilR * 0.25f)
                    )
                }
            }
        }

        // Stealth privacy sunglasses visor with animated specular glint
        if (stealthFraction > 0.02f) {
            val lensW = eyeOuterR * 1.95f
            val lensH = eyeOuterR * 1.25f
            val glassColor = Color(0xFF0F1923).copy(alpha = 0.92f * stealthFraction)
            val frameColor = accentColor.copy(alpha = stealthFraction)
            val glintBrush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.28f * stealthFraction),
                    Color.Transparent
                ),
                start = Offset(cx - w * 0.35f + glintPhase * w * 0.7f, eyeY - lensH),
                end = Offset(cx - w * 0.15f + glintPhase * w * 0.7f, eyeY + lensH)
            )
            for (side in listOf(-1f, 1f)) {
                val topLeft = Offset(cx + side * eyeOffset - lensW / 2f, eyeY - lensH / 2f)
                drawRoundRect(
                    color = glassColor,
                    topLeft = topLeft,
                    size = Size(lensW, lensH),
                    cornerRadius = CornerRadius(lensH * 0.35f, lensH * 0.35f)
                )
                drawRoundRect(
                    brush = glintBrush,
                    topLeft = topLeft,
                    size = Size(lensW, lensH),
                    cornerRadius = CornerRadius(lensH * 0.35f, lensH * 0.35f)
                )
            }
            drawLine(
                color = frameColor,
                start = Offset(cx - eyeOffset + lensW * 0.48f, eyeY - lensH * 0.15f),
                end = Offset(cx + eyeOffset - lensW * 0.48f, eyeY - lensH * 0.15f),
                strokeWidth = w * 0.026f
            )
        }

        // Dimensional golden diamond-rounded beak
        val beakTop = eyeY + h * 0.03f
        val beakPath = Path().apply {
            moveTo(cx - w * 0.056f, beakTop)
            lineTo(cx + w * 0.056f, beakTop)
            lineTo(cx, beakTop + h * 0.088f)
            close()
        }
        drawPath(beakPath, color = beakMain)
        val beakSheen = Path().apply {
            moveTo(cx - w * 0.042f, beakTop + h * 0.008f)
            lineTo(cx, beakTop + h * 0.008f)
            lineTo(cx - w * 0.01f, beakTop + h * 0.052f)
            close()
        }
        drawPath(beakSheen, color = beakHighlight.copy(alpha = 0.65f))

        // Padlock chest emblem in LOCKED mood
        if (mood == OwlyMood.LOCKED) {
            val lockW = w * 0.135f
            val lockH = h * 0.105f
            val lockX = cx - lockW / 2f
            val lockY = cy + h * 0.10f
            drawArc(
                color = palette.accent,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - lockW * 0.32f, lockY - lockH * 0.55f),
                size = Size(lockW * 0.64f, lockH * 0.85f),
                style = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
            )
            drawRoundRect(
                color = palette.accent,
                topLeft = Offset(lockX, lockY),
                size = Size(lockW, lockH),
                cornerRadius = CornerRadius(w * 0.025f, w * 0.025f)
            )
        }

        // Articulated Cartoon Wings with gradient shading
        val waveAngle = when (mood) {
            OwlyMood.WAVING -> -32f + sin(wavePhase) * 19f
            OwlyMood.VERIFIED -> -40f + sin(wavePhase * 1.35f) * 14f
            OwlyMood.KEYGEN -> -14f + sin(wavePhase) * 11f
            OwlyMood.CURIOUS -> -6f
            OwlyMood.SHY_PIN, OwlyMood.LOCKED -> 0f
        }
        val leftIdleAngle = when (mood) {
            OwlyMood.WAVING -> 14f + sin(wavePhase + 1.2f) * 5f
            OwlyMood.VERIFIED -> 26f + sin(wavePhase * 1.35f) * 10f
            else -> 14f
        }

        val leftPivotX = cx - bodyW * 0.47f + (eyeCoverFraction * (bodyW * 0.24f))
        val leftPivotY = cy + h * 0.04f - (eyeCoverFraction * (h * 0.19f))
        rotate(degrees = leftIdleAngle - eyeCoverFraction * 52f, pivot = Offset(leftPivotX, leftPivotY)) {
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(wingLight, wingDark),
                    startY = leftPivotY - h * 0.12f,
                    endY = leftPivotY + h * 0.16f
                ),
                topLeft = Offset(leftPivotX - w * 0.08f, leftPivotY - h * 0.12f),
                size = Size(w * 0.18f, h * 0.28f)
            )
        }

        val rightPivotX = cx + bodyW * 0.47f - (eyeCoverFraction * (bodyW * 0.24f))
        val rightPivotY = cy + h * 0.04f - (eyeCoverFraction * (h * 0.19f))
        val rightAngle = if (eyeCoverFraction > 0.05f) {
            -14f + eyeCoverFraction * 52f
        } else {
            -14f + waveAngle
        }
        rotate(degrees = rightAngle, pivot = Offset(rightPivotX, rightPivotY)) {
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(wingLight, wingDark),
                    startY = rightPivotY - h * 0.12f,
                    endY = rightPivotY + h * 0.16f
                ),
                topLeft = Offset(rightPivotX - w * 0.10f, rightPivotY - h * 0.12f),
                size = Size(w * 0.18f, h * 0.28f)
            )
        }

        // Orbiting 4-pointed twinkling stars during Keygen or Verified mode
        if (mood == OwlyMood.KEYGEN || mood == OwlyMood.VERIFIED) {
            val sparkleColor = if (mood == OwlyMood.VERIFIED) palette.connected else Color(0xFFFFD54F)
            for (k in 0..2) {
                val angle = floatPhase + k * 2.094f
                val twinkle = 0.72f + 0.36f * sin(wavePhase + k * 1.7f)
                val sx = cx + cos(angle) * w * 0.44f
                val sy = cy - h * 0.08f + sin(angle) * h * 0.34f
                drawSparkleStar(
                    center = Offset(sx, sy),
                    radius = w * 0.036f * twinkle,
                    color = sparkleColor.copy(alpha = 0.90f)
                )
            }
        }
    }
}

private fun DrawScope.drawSparkleStar(
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.34f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawEarTuft(
    baseX: Float,
    baseY: Float,
    width: Float,
    height: Float,
    isLeft: Boolean,
    color: Color
) {
    val dir = if (isLeft) -1f else 1f
    val path = Path().apply {
        moveTo(baseX, baseY + height * 0.55f)
        lineTo(baseX + dir * width * 0.85f, baseY - height * 0.35f)
        lineTo(baseX + dir * width * 0.15f, baseY + height * 0.15f)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawOwlFeet(cx: Float, footY: Float, unit: Float, color: Color) {
    val stroke = Stroke(width = unit * 0.85f, cap = StrokeCap.Round)
    for (side in listOf(-1f, 1f)) {
        val fx = cx + side * unit * 2.8f
        drawLine(color, Offset(fx, footY - unit), Offset(fx - unit * 0.7f, footY + unit * 0.4f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(color, Offset(fx, footY - unit), Offset(fx, footY + unit * 0.55f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(color, Offset(fx, footY - unit), Offset(fx + unit * 0.7f, footY + unit * 0.4f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}
