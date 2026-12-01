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
    KEYGEN
}

/**
 * GhostKey's animated nocturnal owl mascot ("Owly"), drawn natively in Compose Canvas
 * with sleek modern geometric proportions, gradient plumage, sweeping ear tufts,
 * sculpted brow mask, and articulated feathered wings.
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
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyFloat"
    )
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyWave"
    )

    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3400L)
            isBlinking = true
            delay(120L)
            isBlinking = false
        }
    }

    val hopOffset = remember { Animatable(0f) }
    val hopScale = remember { Animatable(1f) }
    LaunchedEffect(hopTrigger) {
        hopScale.animateTo(1.09f, tween(110, easing = FastOutSlowInEasing))
        hopOffset.animateTo(-12f, tween(150, easing = FastOutSlowInEasing))
        hopOffset.animateTo(0f, GhostSprings.Bouncy)
        hopScale.animateTo(1f, GhostSprings.Bouncy)
    }

    val headShake = remember { Animatable(0f) }
    LaunchedEffect(errorTrigger) {
        if (errorTrigger == null || errorTrigger == 0 || errorTrigger == false) return@LaunchedEffect
        for (deg in listOf(-10f, 10f, -7f, 7f, -3f, 0f)) {
            headShake.animateTo(deg, tween(45, easing = FastOutSlowInEasing))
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
        OwlyMood.CURIOUS -> -5f
        OwlyMood.KEYGEN -> 3f
        else -> 0f
    }
    val animatedTilt by animateFloatAsState(
        targetValue = tiltTarget,
        animationSpec = GhostSprings.Gentle,
        label = "OwlyTilt"
    )

    val idleBobDp = sin(floatPhase) * if (mood == OwlyMood.KEYGEN) 4.5f else 2.5f
    val accentColor = palette.accent
    val bodyTop = if (palette.isDark) Color(0xFF284D76) else Color(0xFF1F4E78)
    val bodyBottom = if (palette.isDark) Color(0xFF172E49) else Color(0xFF163757)
    val wingPrimary = if (palette.isDark) Color(0xFF12263C) else Color(0xFF112D48)
    val browColor = if (palette.isDark) Color(0xFF3A6A9B) else Color(0xFF2E6DA4)
    val faceDisc = if (palette.isDark) Color(0xFFDDE8F3) else Color(0xFFF3F7FB)
    val chestHighlight = if (palette.isDark) Color(0xFFCADAE9) else Color(0xFFE4EDF6)
    val irisGold = Color(0xFFF5A623)
    val beakGold = Color(0xFFE59220)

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

        // Crisp subtle ambient shadow
        drawOval(
            color = accentColor.copy(alpha = if (palette.isDark) 0.18f else 0.12f),
            topLeft = Offset(cx - w * 0.24f, h * 0.89f),
            size = Size(w * 0.48f, h * 0.06f)
        )

        // Tail plumage tip behind body
        val tailPath = Path().apply {
            moveTo(cx - w * 0.09f, h * 0.78f)
            lineTo(cx, h * 0.90f)
            lineTo(cx + w * 0.09f, h * 0.78f)
            close()
        }
        drawPath(tailPath, color = wingPrimary)

        // Swept horned-owl ear plumes (sleek curved silhouettes)
        drawSleekEarPlume(cx, h * 0.24f, w, h, isLeft = true, color = wingPrimary)
        drawSleekEarPlume(cx, h * 0.24f, w, h, isLeft = false, color = wingPrimary)

        // Tapered sculpted body silhouette
        val bodyPath = Path().apply {
            moveTo(cx, h * 0.16f)
            cubicTo(cx + w * 0.30f, h * 0.16f, cx + w * 0.34f, h * 0.42f, cx + w * 0.28f, h * 0.68f)
            cubicTo(cx + w * 0.23f, h * 0.82f, cx + w * 0.12f, h * 0.86f, cx, h * 0.86f)
            cubicTo(cx - w * 0.12f, h * 0.86f, cx - w * 0.23f, h * 0.82f, cx - w * 0.28f, h * 0.68f)
            cubicTo(cx - w * 0.34f, h * 0.42f, cx - w * 0.30f, h * 0.16f, cx, h * 0.16f)
            close()
        }
        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(listOf(bodyTop, bodyBottom), startY = h * 0.16f, endY = h * 0.86f)
        )

        // Sculpted belly V-crest
        val crestPath = Path().apply {
            moveTo(cx, h * 0.44f)
            cubicTo(cx + w * 0.18f, h * 0.46f, cx + w * 0.20f, h * 0.68f, cx, h * 0.83f)
            cubicTo(cx - w * 0.20f, h * 0.68f, cx - w * 0.18f, h * 0.46f, cx, h * 0.44f)
            close()
        }
        drawPath(
            path = crestPath,
            brush = Brush.verticalGradient(listOf(faceDisc, chestHighlight), startY = h * 0.44f, endY = h * 0.83f)
        )

        // Heart-shaped owl facial mask + sculpted brow bridge
        val eyeY = h * 0.38f
        val eyeOffset = w * 0.125f
        val eyeRadius = w * 0.118f
        val maskPath = Path().apply {
            moveTo(cx, h * 0.30f)
            cubicTo(cx + w * 0.08f, h * 0.22f, cx + w * 0.26f, h * 0.24f, cx + w * 0.26f, h * 0.38f)
            cubicTo(cx + w * 0.26f, h * 0.48f, cx + w * 0.10f, h * 0.51f, cx, h * 0.50f)
            cubicTo(cx - w * 0.10f, h * 0.51f, cx - w * 0.26f, h * 0.48f, cx - w * 0.26f, h * 0.38f)
            cubicTo(cx - w * 0.26f, h * 0.24f, cx - w * 0.08f, h * 0.22f, cx, h * 0.30f)
            close()
        }
        drawPath(maskPath, color = faceDisc)

        // Focused brow V-ridge for sharp, confident expression
        val browPath = Path().apply {
            moveTo(cx - w * 0.22f, h * 0.28f)
            lineTo(cx, h * 0.35f)
            lineTo(cx + w * 0.22f, h * 0.28f)
        }
        drawPath(
            path = browPath,
            color = browColor,
            style = Stroke(width = w * 0.028f, cap = StrokeCap.Round)
        )

        // Expressive almond-framed nocturnal eyes (golden iris + crisp dark pupil + sharp glint)
        val lookX = if (mood == OwlyMood.CURIOUS) w * 0.015f else 0f
        val lookY = if (mood == OwlyMood.KEYGEN) -h * 0.01f else 0f
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * eyeOffset
            if (isBlinking) {
                drawLine(
                    color = Color(0xFF14212E),
                    start = Offset(ex - eyeRadius * 0.65f, eyeY),
                    end = Offset(ex + eyeRadius * 0.65f, eyeY),
                    strokeWidth = w * 0.022f,
                    cap = StrokeCap.Round
                )
            } else {
                drawCircle(color = irisGold, radius = eyeRadius * 0.72f, center = Offset(ex, eyeY))
                drawCircle(color = Color(0xFF0E1722), radius = eyeRadius * 0.46f, center = Offset(ex + lookX, eyeY + lookY))
                drawCircle(
                    color = Color.White,
                    radius = eyeRadius * 0.18f,
                    center = Offset(ex + lookX - eyeRadius * 0.18f, eyeY + lookY - eyeRadius * 0.18f)
                )
            }
        }

        // Sleek cyber-privacy visor when Ephemeral Mode is active
        if (stealthFraction > 0.02f) {
            val visorW = eyeRadius * 2.15f
            val visorH = eyeRadius * 1.18f
            val lensFill = Color(0xFF0D151F).copy(alpha = 0.92f * stealthFraction)
            val rim = accentColor.copy(alpha = 0.9f * stealthFraction)
            for (side in listOf(-1f, 1f)) {
                val vx = cx + side * eyeOffset
                drawRoundRect(
                    color = lensFill,
                    topLeft = Offset(vx - visorW / 2f, eyeY - visorH / 2f),
                    size = Size(visorW, visorH),
                    cornerRadius = CornerRadius(visorH * 0.30f, visorH * 0.30f)
                )
                drawRoundRect(
                    color = rim,
                    topLeft = Offset(vx - visorW / 2f, eyeY - visorH / 2f),
                    size = Size(visorW, visorH),
                    cornerRadius = CornerRadius(visorH * 0.30f, visorH * 0.30f),
                    style = Stroke(width = w * 0.015f)
                )
            }
            drawLine(
                color = rim,
                start = Offset(cx - eyeOffset + visorW * 0.48f, eyeY - visorH * 0.1f),
                end = Offset(cx + eyeOffset - visorW * 0.48f, eyeY - visorH * 0.1f),
                strokeWidth = w * 0.022f
            )
        }

        // Sculpted diamond beak
        val beakPath = Path().apply {
            moveTo(cx, h * 0.39f)
            lineTo(cx + w * 0.044f, h * 0.44f)
            lineTo(cx, h * 0.50f)
            lineTo(cx - w * 0.044f, h * 0.44f)
            close()
        }
        drawPath(beakPath, color = beakGold)

        // Subtle perched talons at base
        for (side in listOf(-1f, 1f)) {
            val fx = cx + side * w * 0.095f
            drawLine(beakGold, Offset(fx - w * 0.025f, h * 0.855f), Offset(fx + w * 0.025f, h * 0.855f), strokeWidth = w * 0.024f, cap = StrokeCap.Round)
        }

        // Articulated sculpted wings with tapered feather silhouette
        val waveAngle = when (mood) {
            OwlyMood.WAVING -> -34f + sin(wavePhase) * 16f
            OwlyMood.KEYGEN -> -16f + sin(wavePhase) * 9f
            OwlyMood.CURIOUS -> -6f
            OwlyMood.SHY_PIN -> 0f
        }

        // Left wing
        val leftPivotX = cx - w * 0.28f + eyeCoverFraction * w * 0.145f
        val leftPivotY = cy - h * 0.02f - eyeCoverFraction * h * 0.16f
        rotate(degrees = 10f - eyeCoverFraction * 48f, pivot = Offset(leftPivotX, leftPivotY)) {
            drawSculptedWing(leftPivotX, leftPivotY, w, h, isLeft = true, wingPrimary)
        }

        // Right wing
        val rightPivotX = cx + w * 0.28f - eyeCoverFraction * w * 0.145f
        val rightPivotY = cy - h * 0.02f - eyeCoverFraction * h * 0.16f
        val rightDeg = if (eyeCoverFraction > 0.05f) -10f + eyeCoverFraction * 48f else -10f + waveAngle
        rotate(degrees = rightDeg, pivot = Offset(rightPivotX, rightPivotY)) {
            drawSculptedWing(rightPivotX, rightPivotY, w, h, isLeft = false, wingPrimary)
        }

        // Crisp accent crypto sparks during Keygen
        if (mood == OwlyMood.KEYGEN) {
            for (k in 0..2) {
                val angle = floatPhase + k * 2.094f
                val sx = cx + cos(angle) * w * 0.42f
                val sy = cy - h * 0.08f + sin(angle) * h * 0.30f
                drawCircle(
                    color = accentColor.copy(alpha = 0.85f),
                    radius = w * 0.020f,
                    center = Offset(sx, sy)
                )
            }
        }
    }
}

private fun DrawScope.drawSleekEarPlume(
    cx: Float,
    baseY: Float,
    w: Float,
    h: Float,
    isLeft: Boolean,
    color: Color
) {
    val s = if (isLeft) -1f else 1f
    val path = Path().apply {
        moveTo(cx + s * w * 0.14f, baseY)
        quadraticBezierTo(cx + s * w * 0.26f, baseY - h * 0.11f, cx + s * w * 0.31f, baseY - h * 0.12f)
        quadraticBezierTo(cx + s * w * 0.28f, baseY - h * 0.02f, cx + s * w * 0.22f, baseY + h * 0.06f)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawSculptedWing(
    pivotX: Float,
    pivotY: Float,
    w: Float,
    h: Float,
    isLeft: Boolean,
    color: Color
) {
    val s = if (isLeft) -1f else 1f
    val path = Path().apply {
        moveTo(pivotX, pivotY - h * 0.08f)
        cubicTo(
            pivotX + s * w * 0.12f, pivotY - h * 0.02f,
            pivotX + s * w * 0.12f, pivotY + h * 0.18f,
            pivotX + s * w * 0.03f, pivotY + h * 0.25f
        )
        cubicTo(
            pivotX - s * w * 0.04f, pivotY + h * 0.20f,
            pivotX - s * w * 0.04f, pivotY + h * 0.04f,
            pivotX, pivotY - h * 0.08f
        )
        close()
    }
    drawPath(path, color = color)
}
