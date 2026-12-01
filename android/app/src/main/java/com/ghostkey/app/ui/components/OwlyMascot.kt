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
    KEYGEN
}

/**
 * GhostKey's animated cartoon Owl mascot ("Owly"), drawn natively in Compose Canvas
 * for sharp rendering at all densities, F-Droid purity (0 binary assets), and lively multi-step motion.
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
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyWave"
    )

    // Natural eye blink every ~3.4 seconds
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3200L)
            isBlinking = true
            delay(130L)
            isBlinking = false
        }
    }

    // Playful hop + squash-and-stretch whenever onboarding step or mood changes
    val hopOffset = remember { Animatable(0f) }
    val hopScale = remember { Animatable(1f) }
    LaunchedEffect(hopTrigger) {
        hopScale.animateTo(1.12f, tween(110, easing = FastOutSlowInEasing))
        hopOffset.animateTo(-14f, tween(150, easing = FastOutSlowInEasing))
        hopOffset.animateTo(0f, GhostSprings.Bouncy)
        hopScale.animateTo(1f, GhostSprings.Bouncy)
    }

    // Playful head-shake on error (e.g. PIN mismatch or failed test)
    val headShake = remember { Animatable(0f) }
    LaunchedEffect(errorTrigger) {
        if (errorTrigger == null || errorTrigger == 0 || errorTrigger == false) return@LaunchedEffect
        for (deg in listOf(-12f, 12f, -8f, 8f, -4f, 0f)) {
            headShake.animateTo(deg, tween(48, easing = FastOutSlowInEasing))
        }
    }

    val eyeCoverFraction by animateFloatAsState(
        targetValue = if (mood == OwlyMood.SHY_PIN && hideEyes) 1f else 0f,
        animationSpec = GhostSprings.Bouncy,
        label = "OwlyCoverEyes"
    )
    val stealthFraction by animateFloatAsState(
        targetValue = if (isStealth) 1f else 0f,
        animationSpec = GhostSprings.Snappy,
        label = "OwlyStealth"
    )
    val tiltTarget = when (mood) {
        OwlyMood.CURIOUS -> -6f
        OwlyMood.KEYGEN -> 4f
        else -> 0f
    }
    val animatedTilt by animateFloatAsState(
        targetValue = tiltTarget,
        animationSpec = GhostSprings.Gentle,
        label = "OwlyTilt"
    )

    val idleBobDp = sin(floatPhase) * if (mood == OwlyMood.KEYGEN) 5f else 3f
    val accentColor = palette.accent
    val bodyDark = if (palette.isDark) Color(0xFF265C8E) else Color(0xFF2478B8)
    val bodyLight = if (palette.isDark) Color(0xFF3474AE) else Color(0xFF3D9BE3)
    val bellyColor = if (palette.isDark) Color(0xFFE7EFF7) else Color(0xFFF7FAFD)
    val wingColor = if (palette.isDark) Color(0xFF1B456D) else Color(0xFF1A639B)
    val beakColor = Color(0xFFFFA726)
    val footColor = Color(0xFFFF9800)

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = (idleBobDp + hopOffset.value).dp.toPx()
                val sx = hopScale.value
                val sy = 2f - sx // gentle volume-preserving squash & stretch
                scaleX = sx
                scaleY = sy
                rotationZ = animatedTilt + headShake.value
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.54f

        // Soft ground glow shadow underneath Owly
        drawOval(
            color = accentColor.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
            topLeft = Offset(cx - w * 0.28f, h * 0.87f),
            size = Size(w * 0.56f, h * 0.08f)
        )

        // Cute orange feet
        drawOwlFeet(cx = cx, footY = h * 0.84f, unit = w * 0.045f, color = footColor)

        // Ear tufts
        drawEarTuft(cx - w * 0.21f, cy - h * 0.29f, w * 0.12f, h * 0.14f, isLeft = true, wingColor)
        drawEarTuft(cx + w * 0.21f, cy - h * 0.29f, w * 0.12f, h * 0.14f, isLeft = false, wingColor)

        // Chubby rounded cartoon body
        val bodyW = w * 0.64f
        val bodyH = h * 0.64f
        drawOval(
            color = bodyDark,
            topLeft = Offset(cx - bodyW / 2f, cy - bodyH * 0.52f),
            size = Size(bodyW, bodyH)
        )
        drawOval(
            color = bodyLight,
            topLeft = Offset(cx - bodyW * 0.45f, cy - bodyH * 0.49f),
            size = Size(bodyW * 0.90f, bodyH * 0.88f)
        )

        // Cozy creamy chest + tiny feather arcs
        val bellyW = bodyW * 0.62f
        val bellyH = bodyH * 0.50f
        drawOval(
            color = bellyColor,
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
        val eyeY = cy - h * 0.14f
        val eyeOffset = w * 0.145f
        val eyeOuterR = w * 0.145f
        drawCircle(color = Color.White, radius = eyeOuterR, center = Offset(cx - eyeOffset, eyeY))
        drawCircle(color = Color.White, radius = eyeOuterR, center = Offset(cx + eyeOffset, eyeY))

        // Subtle rim around white eye discs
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

        // Pupils & sparkles OR natural blink
        val pupilR = eyeOuterR * 0.56f
        val lookShiftX = when (mood) {
            OwlyMood.CURIOUS -> w * 0.018f
            else -> 0f
        }
        val lookShiftY = if (mood == OwlyMood.KEYGEN) -h * 0.015f else 0f
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * eyeOffset
            if (isBlinking) {
                drawArc(
                    color = Color(0xFF14212E),
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(ex - pupilR, eyeY - pupilR * 0.45f),
                    size = Size(pupilR * 2f, pupilR * 0.9f),
                    style = Stroke(width = w * 0.025f, cap = StrokeCap.Round)
                )
            } else {
                val px = ex + lookShiftX
                val py = eyeY + lookShiftY
                drawCircle(color = Color(0xFF14212E), radius = pupilR, center = Offset(px, py))
                drawCircle(
                    color = Color.White,
                    radius = pupilR * 0.34f,
                    center = Offset(px - pupilR * 0.30f, py - pupilR * 0.30f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.75f),
                    radius = pupilR * 0.16f,
                    center = Offset(px + pupilR * 0.28f, py + pupilR * 0.25f)
                )
            }
        }

        // Cute stealth privacy sunglasses visor when Ephemeral Mode is active
        if (stealthFraction > 0.02f) {
            val lensW = eyeOuterR * 1.95f
            val lensH = eyeOuterR * 1.25f
            val glassColor = Color(0xFF101923).copy(alpha = 0.90f * stealthFraction)
            val frameColor = accentColor.copy(alpha = stealthFraction)
            drawRoundRect(
                color = glassColor,
                topLeft = Offset(cx - eyeOffset - lensW / 2f, eyeY - lensH / 2f),
                size = Size(lensW, lensH),
                cornerRadius = CornerRadius(lensH * 0.35f, lensH * 0.35f)
            )
            drawRoundRect(
                color = glassColor,
                topLeft = Offset(cx + eyeOffset - lensW / 2f, eyeY - lensH / 2f),
                size = Size(lensW, lensH),
                cornerRadius = CornerRadius(lensH * 0.35f, lensH * 0.35f)
            )
            drawLine(
                color = frameColor,
                start = Offset(cx - eyeOffset + lensW * 0.48f, eyeY - lensH * 0.15f),
                end = Offset(cx + eyeOffset - lensW * 0.48f, eyeY - lensH * 0.15f),
                strokeWidth = w * 0.026f
            )
        }

        // Cute golden diamond-rounded beak
        val beakTop = eyeY + h * 0.03f
        val beakPath = Path().apply {
            moveTo(cx - w * 0.055f, beakTop)
            lineTo(cx + w * 0.055f, beakTop)
            lineTo(cx, beakTop + h * 0.085f)
            close()
        }
        drawPath(beakPath, color = beakColor)

        // Articulated Cartoon Wings (wave on WELCOME, lift over eyes on SHY_PIN, flap subtly on KEYGEN)
        val waveAngle = when (mood) {
            OwlyMood.WAVING -> -32f + sin(wavePhase) * 18f
            OwlyMood.KEYGEN -> -14f + sin(wavePhase) * 10f
            OwlyMood.CURIOUS -> -6f
            OwlyMood.SHY_PIN -> 0f
        }

        // Left wing: stays on left side OR slides up to cover left eye
        val leftPivotX = cx - bodyW * 0.47f + (eyeCoverFraction * (bodyW * 0.24f))
        val leftPivotY = cy + h * 0.04f - (eyeCoverFraction * (h * 0.19f))
        rotate(degrees = 14f - eyeCoverFraction * 52f, pivot = Offset(leftPivotX, leftPivotY)) {
            drawOval(
                color = wingColor,
                topLeft = Offset(leftPivotX - w * 0.08f, leftPivotY - h * 0.12f),
                size = Size(w * 0.18f, h * 0.28f)
            )
        }

        // Right wing: waves cheerfully OR slides up to cover right eye
        val rightPivotX = cx + bodyW * 0.47f - (eyeCoverFraction * (bodyW * 0.24f))
        val rightPivotY = cy + h * 0.04f - (eyeCoverFraction * (h * 0.19f))
        val rightAngle = if (eyeCoverFraction > 0.05f) {
            -14f + eyeCoverFraction * 52f
        } else {
            -14f + waveAngle
        }
        rotate(degrees = rightAngle, pivot = Offset(rightPivotX, rightPivotY)) {
            drawOval(
                color = wingColor,
                topLeft = Offset(rightPivotX - w * 0.10f, rightPivotY - h * 0.12f),
                size = Size(w * 0.18f, h * 0.28f)
            )
        }

        // Orbiting crypto sparkles during Keygen mode
        if (mood == OwlyMood.KEYGEN) {
            for (k in 0..2) {
                val angle = floatPhase + k * 2.094f
                val sx = cx + cos(angle) * w * 0.44f
                val sy = cy - h * 0.08f + sin(angle) * h * 0.34f
                drawCircle(
                    color = Color(0xFFFFD54F).copy(alpha = 0.85f),
                    radius = w * 0.024f,
                    center = Offset(sx, sy)
                )
            }
        }
    }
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
