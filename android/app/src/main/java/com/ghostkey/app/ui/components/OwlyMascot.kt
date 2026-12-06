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
import androidx.compose.ui.graphics.StrokeJoin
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
 * GhostKey's geometric Vector-Art Owl mascot ("Owly"), drawn natively in Compose Canvas
 * with a sculpted Bezier silhouette, unified V-bridge facial mask, two-tone faceted beak,
 * layered feather wings, and crisp lineweight across all interactive moods (zero binary assets).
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
        hopScale.animateTo(1.11f, tween(105, easing = FastOutSlowInEasing))
        hopOffset.animateTo(-14f, tween(145, easing = FastOutSlowInEasing))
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
        OwlyMood.CURIOUS -> -6f
        OwlyMood.KEYGEN -> 4f
        OwlyMood.VERIFIED -> -3f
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
        OwlyMood.KEYGEN -> 4.5f
        OwlyMood.VERIFIED -> 3.5f
        else -> 2.5f
    }
    val earSwayDeg = sin(floatPhase - 0.6f) * 4.5f + (hopOffset.value * 0.45f)
    val shadowScale = (1f + hopOffset.value / 38f).coerceIn(0.65f, 1.04f)

    val accentColor = palette.accent
    val outlineColor = if (palette.isDark) Color(0xFF0E243B) else Color(0xFF103E66)
    val bodyTop = if (palette.isDark) Color(0xFF3A7EC2) else Color(0xFF3AA6F0)
    val bodyBottom = if (palette.isDark) Color(0xFF1C4A78) else Color(0xFF1B649B)
    val maskTop = if (palette.isDark) Color(0xFF285B8E) else Color(0xFF69C1FA)
    val maskBottom = if (palette.isDark) Color(0xFF1E4873) else Color(0xFF3E9EE3)
    val bellyTop = if (palette.isDark) Color(0xFFF0F6FC) else Color(0xFFFFFFFF)
    val bellyBottom = if (palette.isDark) Color(0xFFCDE0F2) else Color(0xFFE5EFF9)
    val wingDark = if (palette.isDark) Color(0xFF15395B) else Color(0xFF155384)
    val wingLight = if (palette.isDark) Color(0xFF2A6296) else Color(0xFF2980C4)
    val beakLight = Color(0xFFFFB74D)
    val beakShade = Color(0xFFF57C00)
    val talonColor = Color(0xFFFF9800)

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
        val cy = h * 0.525f
        val lineStroke = Stroke(width = w * 0.018f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Ground shadow tracking hop height
        val shadowW = w * 0.54f * shadowScale
        drawOval(
            color = accentColor.copy(alpha = (if (palette.isDark) 0.20f else 0.14f) * shadowScale),
            topLeft = Offset(cx - shadowW / 2f, h * 0.895f - (hopOffset.value * 0.3f).dp.toPx()),
            size = Size(shadowW, h * 0.062f * shadowScale)
        )

        // Sculpted vector talons
        drawVectorTalons(cx = cx, footY = h * 0.865f, unit = w * 0.044f, fill = talonColor, outline = outlineColor)

        // Sculpted feather ear tufts with inner highlight facet
        val leftTuftPivot = Offset(cx - w * 0.19f, cy - h * 0.27f)
        rotate(degrees = -earSwayDeg, pivot = leftTuftPivot) {
            drawVectorEarTuft(leftTuftPivot.x, leftTuftPivot.y, w * 0.14f, h * 0.17f, isLeft = true, wingDark, wingLight, outlineColor, lineStroke)
        }
        val rightTuftPivot = Offset(cx + w * 0.19f, cy - h * 0.27f)
        rotate(degrees = earSwayDeg, pivot = rightTuftPivot) {
            drawVectorEarTuft(rightTuftPivot.x, rightTuftPivot.y, w * 0.14f, h * 0.17f, isLeft = false, wingDark, wingLight, outlineColor, lineStroke)
        }

        // Unified sculpted Vector Owl silhouette (head crown -> cheeks -> tapered torso)
        val bodyW = w * 0.64f
        val bodyH = h * 0.64f
        val bodyTopY = cy - bodyH * 0.50f
        val bodyBotY = cy + bodyH * 0.50f
        val bodyPath = Path().apply {
            moveTo(cx, bodyTopY)
            cubicTo(
                cx + bodyW * 0.28f, bodyTopY,
                cx + bodyW * 0.48f, bodyTopY + bodyH * 0.14f,
                cx + bodyW * 0.48f, cy - bodyH * 0.06f
            )
            cubicTo(
                cx + bodyW * 0.51f, cy + bodyH * 0.22f,
                cx + bodyW * 0.36f, bodyBotY,
                cx, bodyBotY
            )
            cubicTo(
                cx - bodyW * 0.36f, bodyBotY,
                cx - bodyW * 0.51f, cy + bodyH * 0.22f,
                cx - bodyW * 0.48f, cy - bodyH * 0.06f
            )
            cubicTo(
                cx - bodyW * 0.48f, bodyTopY + bodyH * 0.14f,
                cx - bodyW * 0.28f, bodyTopY,
                cx, bodyTopY
            )
            close()
        }
        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(
                colors = listOf(bodyTop, bodyBottom),
                startY = bodyTopY,
                endY = bodyBotY
            )
        )
        drawPath(path = bodyPath, color = outlineColor.copy(alpha = 0.68f), style = lineStroke)

        // Sculpted geometric chest shield (belly)
        val bellyTopY = cy + bodyH * 0.02f
        val bellyBotY = bodyBotY - bodyH * 0.055f
        val bellyHalfW = bodyW * 0.30f
        val bellyPath = Path().apply {
            moveTo(cx, bellyTopY - bodyH * 0.04f)
            cubicTo(
                cx + bellyHalfW * 0.92f, bellyTopY - bodyH * 0.02f,
                cx + bellyHalfW, bellyTopY + bodyH * 0.18f,
                cx + bellyHalfW * 0.78f, bellyBotY - bodyH * 0.10f
            )
            quadraticBezierTo(cx + bellyHalfW * 0.42f, bellyBotY, cx, bellyBotY)
            quadraticBezierTo(cx - bellyHalfW * 0.42f, bellyBotY, cx - bellyHalfW * 0.78f, bellyBotY - bodyH * 0.10f)
            cubicTo(
                cx - bellyHalfW, bellyTopY + bodyH * 0.18f,
                cx - bellyHalfW * 0.92f, bellyTopY - bodyH * 0.02f,
                cx, bellyTopY - bodyH * 0.04f
            )
            close()
        }
        drawPath(
            path = bellyPath,
            brush = Brush.verticalGradient(
                colors = listOf(bellyTop, bellyBottom),
                startY = bellyTopY,
                endY = bellyBotY
            )
        )
        // Subtle geometric chevron contour inside chest shield
        val chevronPath = Path().apply {
            moveTo(cx - bellyHalfW * 0.42f, cy + h * 0.095f)
            lineTo(cx, cy + h * 0.145f)
            lineTo(cx + bellyHalfW * 0.42f, cy + h * 0.095f)
        }
        drawPath(
            path = chevronPath,
            color = bodyTop.copy(alpha = 0.22f),
            style = Stroke(width = w * 0.015f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Unified V-bridge Owl Facial Mask framing both eyes
        val eyeY = cy - h * 0.135f
        val eyeOffset = w * 0.142f
        val eyeOuterR = w * 0.142f
        val maskR = eyeOuterR * 1.24f
        val maskPath = Path().apply {
            moveTo(cx, eyeY - maskR * 0.42f)
            cubicTo(
                cx + eyeOffset * 0.55f, eyeY - maskR * 1.06f,
                cx + eyeOffset + maskR, eyeY - maskR * 0.92f,
                cx + eyeOffset + maskR, eyeY
            )
            cubicTo(
                cx + eyeOffset + maskR, eyeY + maskR * 0.94f,
                cx + eyeOffset * 0.35f, eyeY + maskR * 1.05f,
                cx, eyeY + maskR * 0.68f
            )
            cubicTo(
                cx - eyeOffset * 0.35f, eyeY + maskR * 1.05f,
                cx - eyeOffset - maskR, eyeY + maskR * 0.94f,
                cx - eyeOffset - maskR, eyeY
            )
            cubicTo(
                cx - eyeOffset - maskR, eyeY - maskR * 0.92f,
                cx - eyeOffset * 0.55f, eyeY - maskR * 1.06f,
                cx, eyeY - maskR * 0.42f
            )
            close()
        }
        drawPath(
            path = maskPath,
            brush = Brush.verticalGradient(
                colors = listOf(maskTop.copy(alpha = 0.46f), maskBottom.copy(alpha = 0.32f)),
                startY = eyeY - maskR,
                endY = eyeY + maskR
            )
        )
        drawPath(
            path = maskPath,
            color = outlineColor.copy(alpha = 0.28f),
            style = Stroke(width = w * 0.012f, join = StrokeJoin.Round)
        )

        // Crisp white eye discs with defined vector ring
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * eyeOffset
            drawCircle(color = Color.White, radius = eyeOuterR, center = Offset(ex, eyeY))
            drawCircle(
                color = outlineColor.copy(alpha = 0.42f),
                radius = eyeOuterR,
                center = Offset(ex, eyeY),
                style = Stroke(width = w * 0.014f)
            )
        }

        // Sharp geometric brow ridges
        val browStroke = Stroke(width = w * 0.024f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val leftBrowLift = if (mood == OwlyMood.VERIFIED) -h * 0.018f else 0f
        val rightBrowLift = -curiousBrowTarget * h * 0.026f + leftBrowLift
        val leftBrow = Path().apply {
            moveTo(cx - eyeOffset - eyeOuterR * 0.92f, eyeY - eyeOuterR * 0.95f + leftBrowLift)
            quadraticBezierTo(cx - eyeOffset, eyeY - eyeOuterR * 1.32f + leftBrowLift, cx - w * 0.018f, eyeY - eyeOuterR * 0.70f)
        }
        val rightBrow = Path().apply {
            moveTo(cx + w * 0.018f, eyeY - eyeOuterR * 0.70f)
            quadraticBezierTo(cx + eyeOffset, eyeY - eyeOuterR * 1.32f + rightBrowLift, cx + eyeOffset + eyeOuterR * 0.92f, eyeY - eyeOuterR * 0.95f + rightBrowLift)
        }
        drawPath(leftBrow, color = wingDark, style = browStroke)
        drawPath(rightBrow, color = wingDark, style = browStroke)

        // Eyes / Pupils / Verified Crescents / Blink
        val pupilR = eyeOuterR * 0.54f
        val lookShiftX = when (mood) {
            OwlyMood.CURIOUS -> w * 0.018f
            OwlyMood.WAVING -> sin(floatPhase * 0.5f) * w * 0.010f
            else -> 0f
        }
        val lookShiftY = if (mood == OwlyMood.KEYGEN) -h * 0.015f else 0f
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * eyeOffset
            when {
                mood == OwlyMood.VERIFIED -> {
                    drawArc(
                        color = Color(0xFF0F1B27),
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
                        color = Color(0xFF0F1B27),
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
                    drawCircle(color = Color(0xFF0F1B27), radius = pupilR, center = Offset(px, py))
                    // Outer iris ring accent for crisp vector depth
                    drawCircle(
                        color = accentColor.copy(alpha = 0.45f),
                        radius = pupilR * 0.88f,
                        center = Offset(px, py),
                        style = Stroke(width = w * 0.010f)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = pupilR * 0.34f,
                        center = Offset(px - pupilR * 0.30f, py - pupilR * 0.30f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.72f),
                        radius = pupilR * 0.14f,
                        center = Offset(px + pupilR * 0.28f, py + pupilR * 0.24f)
                    )
                }
            }
        }

        // Stealth privacy visor with animated specular glint
        if (stealthFraction > 0.02f) {
            val lensW = eyeOuterR * 1.98f
            val lensH = eyeOuterR * 1.22f
            val glassColor = Color(0xFF0D1722).copy(alpha = 0.94f * stealthFraction)
            val frameColor = accentColor.copy(alpha = stealthFraction)
            val glintBrush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.30f * stealthFraction),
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
                    cornerRadius = CornerRadius(lensH * 0.30f, lensH * 0.30f)
                )
                drawRoundRect(
                    brush = glintBrush,
                    topLeft = topLeft,
                    size = Size(lensW, lensH),
                    cornerRadius = CornerRadius(lensH * 0.30f, lensH * 0.30f)
                )
                drawRoundRect(
                    color = frameColor.copy(alpha = 0.55f * stealthFraction),
                    topLeft = topLeft,
                    size = Size(lensW, lensH),
                    cornerRadius = CornerRadius(lensH * 0.30f, lensH * 0.30f),
                    style = Stroke(width = w * 0.014f)
                )
            }
            drawLine(
                color = frameColor,
                start = Offset(cx - eyeOffset + lensW * 0.48f, eyeY - lensH * 0.15f),
                end = Offset(cx + eyeOffset - lensW * 0.48f, eyeY - lensH * 0.15f),
                strokeWidth = w * 0.026f
            )
        }

        // Two-tone faceted diamond vector beak
        val beakTop = eyeY + h * 0.020f
        val beakMidY = beakTop + h * 0.026f
        val beakTipY = beakTop + h * 0.098f
        val beakHalfW = w * 0.056f
        val leftBeakFacet = Path().apply {
            moveTo(cx, beakTop)
            lineTo(cx - beakHalfW, beakMidY)
            lineTo(cx, beakTipY)
            close()
        }
        val rightBeakFacet = Path().apply {
            moveTo(cx, beakTop)
            lineTo(cx + beakHalfW, beakMidY)
            lineTo(cx, beakTipY)
            close()
        }
        val fullBeakOutline = Path().apply {
            moveTo(cx, beakTop)
            lineTo(cx + beakHalfW, beakMidY)
            lineTo(cx, beakTipY)
            lineTo(cx - beakHalfW, beakMidY)
            close()
        }
        drawPath(leftBeakFacet, color = beakLight)
        drawPath(rightBeakFacet, color = beakShade)
        drawPath(
            fullBeakOutline,
            color = outlineColor.copy(alpha = 0.60f),
            style = Stroke(width = w * 0.012f, join = StrokeJoin.Round)
        )

        // Crisp padlock chest emblem in LOCKED mood
        if (mood == OwlyMood.LOCKED) {
            val lockW = w * 0.135f
            val lockH = h * 0.105f
            val lockX = cx - lockW / 2f
            val lockY = cy + h * 0.105f
            drawArc(
                color = palette.accent,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - lockW * 0.30f, lockY - lockH * 0.55f),
                size = Size(lockW * 0.60f, lockH * 0.85f),
                style = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
            )
            drawRoundRect(
                color = palette.accent,
                topLeft = Offset(lockX, lockY),
                size = Size(lockW, lockH),
                cornerRadius = CornerRadius(w * 0.025f, w * 0.025f)
            )
            drawCircle(
                color = bellyTop,
                radius = w * 0.015f,
                center = Offset(cx, lockY + lockH * 0.48f)
            )
        }

        // Layered Bezier Vector Wings (teardrop feather silhouette instead of flat ovals)
        val waveAngle = when (mood) {
            OwlyMood.WAVING -> -32f + sin(wavePhase) * 18f
            OwlyMood.VERIFIED -> -40f + sin(wavePhase * 1.35f) * 13f
            OwlyMood.KEYGEN -> -14f + sin(wavePhase) * 10f
            OwlyMood.CURIOUS -> -6f
            OwlyMood.SHY_PIN, OwlyMood.LOCKED -> 0f
        }
        val leftIdleAngle = when (mood) {
            OwlyMood.WAVING -> 14f + sin(wavePhase + 1.2f) * 5f
            OwlyMood.VERIFIED -> 26f + sin(wavePhase * 1.35f) * 9f
            else -> 14f
        }

        val leftPivotX = cx - bodyW * 0.46f + (eyeCoverFraction * (bodyW * 0.24f))
        val leftPivotY = cy + h * 0.02f - (eyeCoverFraction * (h * 0.18f))
        rotate(degrees = leftIdleAngle - eyeCoverFraction * 52f, pivot = Offset(leftPivotX, leftPivotY)) {
            drawVectorWing(
                pivotX = leftPivotX,
                pivotY = leftPivotY,
                wingW = w * 0.18f,
                wingH = h * 0.28f,
                isLeft = true,
                wingDark = wingDark,
                wingLight = wingLight,
                outlineColor = outlineColor,
                stroke = lineStroke
            )
        }

        val rightPivotX = cx + bodyW * 0.46f - (eyeCoverFraction * (bodyW * 0.24f))
        val rightPivotY = cy + h * 0.02f - (eyeCoverFraction * (h * 0.18f))
        val rightAngle = if (eyeCoverFraction > 0.05f) {
            -14f + eyeCoverFraction * 52f
        } else {
            -14f + waveAngle
        }
        rotate(degrees = rightAngle, pivot = Offset(rightPivotX, rightPivotY)) {
            drawVectorWing(
                pivotX = rightPivotX,
                pivotY = rightPivotY,
                wingW = w * 0.18f,
                wingH = h * 0.28f,
                isLeft = false,
                wingDark = wingDark,
                wingLight = wingLight,
                outlineColor = outlineColor,
                stroke = lineStroke
            )
        }

        // Crisp 4-pointed geometric vector stars in KEYGEN / VERIFIED
        if (mood == OwlyMood.KEYGEN || mood == OwlyMood.VERIFIED) {
            val sparkleColor = if (mood == OwlyMood.VERIFIED) palette.connected else Color(0xFFFFD54F)
            for (k in 0..2) {
                val angle = floatPhase + k * 2.094f
                val twinkle = 0.72f + 0.34f * sin(wavePhase + k * 1.7f)
                val sx = cx + cos(angle) * w * 0.44f
                val sy = cy - h * 0.08f + sin(angle) * h * 0.34f
                drawSparkleStar(
                    center = Offset(sx, sy),
                    radius = w * 0.036f * twinkle,
                    color = sparkleColor.copy(alpha = 0.92f)
                )
            }
        }
    }
}

private fun DrawScope.drawVectorWing(
    pivotX: Float,
    pivotY: Float,
    wingW: Float,
    wingH: Float,
    isLeft: Boolean,
    wingDark: Color,
    wingLight: Color,
    outlineColor: Color,
    stroke: Stroke
) {
    val dir = if (isLeft) -1f else 1f
    val topY = pivotY - wingH * 0.32f
    val botY = pivotY + wingH * 0.68f
    val outerX = pivotX + dir * wingW * 0.72f
    val innerX = pivotX - dir * wingW * 0.28f

    val wingPath = Path().apply {
        moveTo(pivotX, topY)
        cubicTo(
            outerX, topY + wingH * 0.12f,
            outerX + dir * wingW * 0.14f, pivotY + wingH * 0.32f,
            pivotX + dir * wingW * 0.18f, botY
        )
        quadraticBezierTo(
            innerX, pivotY + wingH * 0.44f,
            pivotX, topY
        )
        close()
    }
    drawPath(
        path = wingPath,
        brush = Brush.verticalGradient(
            colors = listOf(wingLight, wingDark),
            startY = topY,
            endY = botY
        )
    )
    val innerFeather = Path().apply {
        moveTo(pivotX + dir * wingW * 0.06f, topY + wingH * 0.16f)
        cubicTo(
            outerX - dir * wingW * 0.18f, topY + wingH * 0.26f,
            outerX - dir * wingW * 0.12f, pivotY + wingH * 0.28f,
            pivotX + dir * wingW * 0.14f, botY - wingH * 0.16f
        )
    }
    drawPath(
        path = innerFeather,
        color = wingLight.copy(alpha = 0.55f),
        style = Stroke(width = stroke.width * 0.72f, cap = StrokeCap.Round)
    )
    drawPath(path = wingPath, color = outlineColor.copy(alpha = 0.68f), style = stroke)
}

private fun DrawScope.drawSparkleStar(
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.32f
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

private fun DrawScope.drawVectorEarTuft(
    baseX: Float,
    baseY: Float,
    width: Float,
    height: Float,
    isLeft: Boolean,
    wingDark: Color,
    wingLight: Color,
    outlineColor: Color,
    stroke: Stroke
) {
    val dir = if (isLeft) -1f else 1f
    val tipX = baseX + dir * width * 0.92f
    val tipY = baseY - height * 0.56f
    val path = Path().apply {
        moveTo(baseX - dir * width * 0.08f, baseY + height * 0.42f)
        cubicTo(
            baseX + dir * width * 0.24f, baseY - height * 0.15f,
            baseX + dir * width * 0.56f, baseY - height * 0.42f,
            tipX, tipY
        )
        cubicTo(
            baseX + dir * width * 0.62f, baseY + height * 0.05f,
            baseX + dir * width * 0.40f, baseY + height * 0.28f,
            baseX + dir * width * 0.18f, baseY + height * 0.36f
        )
        close()
    }
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(wingLight, wingDark),
            start = Offset(tipX, tipY),
            end = Offset(baseX, baseY + height * 0.4f)
        )
    )
    drawPath(path = path, color = outlineColor.copy(alpha = 0.65f), style = stroke)
}

private fun DrawScope.drawVectorTalons(
    cx: Float,
    footY: Float,
    unit: Float,
    fill: Color,
    outline: Color
) {
    val outlineStroke = Stroke(width = unit * 0.24f, join = StrokeJoin.Round)
    for (side in listOf(-1f, 1f)) {
        val fx = cx + side * unit * 2.75f
        for (toeOffset in listOf(-0.68f, 0f, 0.68f)) {
            val tx = fx + toeOffset * unit * 0.85f
            val ty = footY + if (toeOffset == 0f) unit * 0.55f else unit * 0.36f
            val toeW = unit * 0.44f
            val toePath = Path().apply {
                moveTo(fx - toeW * 0.4f, footY - unit * 0.65f)
                quadraticBezierTo(tx - toeW * 0.5f, (footY + ty) * 0.5f, tx, ty)
                quadraticBezierTo(tx + toeW * 0.5f, (footY + ty) * 0.5f, fx + toeW * 0.4f, footY - unit * 0.65f)
                close()
            }
            drawPath(toePath, color = fill)
            drawPath(toePath, color = outline.copy(alpha = 0.55f), style = outlineStroke)
        }
    }
}
