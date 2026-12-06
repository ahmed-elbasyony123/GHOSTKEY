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
 * GhostKey's geometric Guardian Horned Owl ("Owly"), drawn natively in Compose Canvas
 * blending architectural geometric cuts, swept horned V-brows, piercing amber-gold eyes,
 * layered primary feathers, an angled perch branch, and a warm celestial halo disc.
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
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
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
            delay(3300L)
            isBlinking = true
            delay(110L)
            isBlinking = false
            if ((System.currentTimeMillis() % 3L) == 0L) {
                delay(140L)
                isBlinking = true
                delay(95L)
                isBlinking = false
            }
        }
    }

    val hopOffset = remember { Animatable(0f) }
    val hopScale = remember { Animatable(1f) }
    LaunchedEffect(hopTrigger) {
        hopScale.animateTo(1.09f, tween(105, easing = FastOutSlowInEasing))
        hopOffset.animateTo(-12f, tween(145, easing = FastOutSlowInEasing))
        hopOffset.animateTo(0f, GhostSprings.Bouncy)
        hopScale.animateTo(1f, GhostSprings.Bouncy)
    }

    val headShake = remember { Animatable(0f) }
    val errorDrop = remember { Animatable(0f) }
    LaunchedEffect(errorTrigger) {
        if (errorTrigger == null || errorTrigger == 0 || errorTrigger == false) return@LaunchedEffect
        errorDrop.snapTo(1f)
        for (deg in listOf(-10f, 10f, -7f, 7f, -3f, 0f)) {
            headShake.animateTo(deg, tween(45, easing = FastOutSlowInEasing))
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
        OwlyMood.KEYGEN -> 3.5f
        OwlyMood.VERIFIED -> -2.5f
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
        OwlyMood.KEYGEN -> 3.8f
        OwlyMood.VERIFIED -> 3.0f
        else -> 2.0f
    }
    val hornSwayDeg = sin(floatPhase - 0.6f) * 3.0f + (hopOffset.value * 0.35f)

    // Geometric Guardian Palette
    val accentColor = palette.accent
    val haloColor = when (mood) {
        OwlyMood.VERIFIED -> palette.connected.copy(alpha = if (palette.isDark) 0.24f else 0.20f)
        OwlyMood.KEYGEN -> accentColor.copy(alpha = if (palette.isDark) 0.26f else 0.20f)
        else -> Color(0xFFEA580C).copy(alpha = if (palette.isDark) 0.28f else 0.20f)
    }
    val inkOutline = if (palette.isDark) Color(0xFF07111C) else Color(0xFF0B1F35)
    val plumageTop = if (palette.isDark) Color(0xFF285580) else Color(0xFF1E4976)
    val plumageBot = if (palette.isDark) Color(0xFF142E4A) else Color(0xFF102A46)
    val wingPrimary = if (palette.isDark) Color(0xFF1C3F63) else Color(0xFF16385B)
    val wingFeatherHighlight = if (palette.isDark) Color(0xFF4788C7) else Color(0xFF397BB8)
    val discLight = if (palette.isDark) Color(0xFFE7EFF7) else Color(0xFFF8FAFC)
    val chestShade = if (palette.isDark) Color(0xFFC2D5E8) else Color(0xFFDCE7F2)
    val irisGold = Color(0xFFF59E0B)
    val irisGoldBright = Color(0xFFFBBF24)
    val beakLight = Color(0xFFFBBF24)
    val beakShade = Color(0xFFD97706)
    val perchColor = if (palette.isDark) Color(0xFF475569) else Color(0xFF64748B)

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
        val cx = w * 0.50f
        val cy = h * 0.48f
        val lineStroke = Stroke(width = w * 0.017f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // 1. Celestial sun/moon halo disc behind silhouette
        val haloCenter = Offset(cx, cy - h * 0.08f)
        val haloRadius = w * 0.37f
        drawCircle(color = haloColor, radius = haloRadius, center = haloCenter)
        if (mood == OwlyMood.KEYGEN || mood == OwlyMood.VERIFIED) {
            drawCircle(
                color = (if (mood == OwlyMood.VERIFIED) palette.connected else accentColor).copy(alpha = 0.45f),
                radius = haloRadius + w * 0.025f,
                center = haloCenter,
                style = Stroke(width = w * 0.012f)
            )
        }

        // 2. Crisp angled geometric perch branch behind tail & under talons
        val perchStart = Offset(cx - w * 0.30f, h * 0.775f)
        val perchEnd = Offset(cx + w * 0.31f, h * 0.895f)
        drawLine(
            color = inkOutline.copy(alpha = 0.28f),
            start = perchStart.copy(y = perchStart.y + h * 0.018f),
            end = perchEnd.copy(y = perchEnd.y + h * 0.018f),
            strokeWidth = w * 0.040f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = perchColor,
            start = perchStart,
            end = perchEnd,
            strokeWidth = w * 0.036f,
            cap = StrokeCap.Round
        )

        // 3. Tail fan extending below torso behind perch
        val bodyW = w * 0.48f
        val bodyH = h * 0.62f
        val bodyTopY = cy - bodyH * 0.48f
        val bodyBotY = cy + bodyH * 0.48f
        val tailPath = Path().apply {
            moveTo(cx - bodyW * 0.14f, bodyBotY - h * 0.04f)
            lineTo(cx + bodyW * 0.24f, h * 0.92f)
            lineTo(cx + bodyW * 0.08f, bodyBotY - h * 0.01f)
            lineTo(cx - bodyW * 0.02f, h * 0.90f)
            lineTo(cx - bodyW * 0.20f, bodyBotY - h * 0.03f)
            close()
        }
        drawPath(tailPath, color = wingPrimary)
        drawPath(tailPath, color = inkOutline.copy(alpha = 0.75f), style = lineStroke)

        // 4. Architectural horned ear crests sweeping outward
        val leftHornPivot = Offset(cx - bodyW * 0.32f, bodyTopY + h * 0.055f)
        rotate(degrees = -hornSwayDeg, pivot = leftHornPivot) {
            drawGeometricHornTuft(leftHornPivot.x, leftHornPivot.y, w * 0.16f, h * 0.17f, isLeft = true, wingPrimary, plumageTop, inkOutline, lineStroke)
        }
        val rightHornPivot = Offset(cx + bodyW * 0.32f, bodyTopY + h * 0.055f)
        rotate(degrees = hornSwayDeg, pivot = rightHornPivot) {
            drawGeometricHornTuft(rightHornPivot.x, rightHornPivot.y, w * 0.16f, h * 0.17f, isLeft = false, wingPrimary, plumageTop, inkOutline, lineStroke)
        }

        // 5. Noble geometric sentinel body silhouette (broad shoulders -> tapered lower plumage)
        val bodyPath = Path().apply {
            moveTo(cx, bodyTopY + h * 0.022f)
            cubicTo(
                cx + bodyW * 0.36f, bodyTopY - h * 0.01f,
                cx + bodyW * 0.54f, bodyTopY + bodyH * 0.16f,
                cx + bodyW * 0.50f, cy - bodyH * 0.02f
            )
            cubicTo(
                cx + bodyW * 0.48f, cy + bodyH * 0.24f,
                cx + bodyW * 0.30f, bodyBotY,
                cx, bodyBotY
            )
            cubicTo(
                cx - bodyW * 0.30f, bodyBotY,
                cx - bodyW * 0.48f, cy + bodyH * 0.24f,
                cx - bodyW * 0.50f, cy - bodyH * 0.02f
            )
            cubicTo(
                cx - bodyW * 0.54f, bodyTopY + bodyH * 0.16f,
                cx - bodyW * 0.36f, bodyTopY - h * 0.01f,
                cx, bodyTopY + h * 0.022f
            )
            close()
        }
        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(
                colors = listOf(plumageTop, plumageBot),
                startY = bodyTopY,
                endY = bodyBotY
            )
        )
        drawPath(path = bodyPath, color = inkOutline.copy(alpha = 0.80f), style = lineStroke)

        // 6. Sculpted Geometric Chest Shield + Diamond Plumage Pattern
        val shieldTopY = cy + h * 0.03f
        val shieldBotY = bodyBotY - h * 0.045f
        val shieldHalfW = bodyW * 0.31f
        val shieldPath = Path().apply {
            moveTo(cx, shieldTopY - h * 0.025f)
            cubicTo(
                cx + shieldHalfW * 0.96f, shieldTopY,
                cx + shieldHalfW, shieldTopY + h * 0.12f,
                cx + shieldHalfW * 0.72f, shieldBotY - h * 0.06f
            )
            lineTo(cx, shieldBotY)
            lineTo(cx - shieldHalfW * 0.72f, shieldBotY - h * 0.06f)
            cubicTo(
                cx - shieldHalfW, shieldTopY + h * 0.12f,
                cx - shieldHalfW * 0.96f, shieldTopY,
                cx, shieldTopY - h * 0.025f
            )
            close()
        }
        drawPath(
            path = shieldPath,
            brush = Brush.verticalGradient(
                colors = listOf(discLight, chestShade),
                startY = shieldTopY,
                endY = shieldBotY
            )
        )
        drawPath(path = shieldPath, color = inkOutline.copy(alpha = 0.22f), style = Stroke(width = w * 0.010f))

        if (mood == OwlyMood.LOCKED) {
            val lockW = w * 0.125f
            val lockH = h * 0.095f
            val lockX = cx - lockW / 2f
            val lockY = cy + h * 0.115f
            drawArc(
                color = accentColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - lockW * 0.30f, lockY - lockH * 0.55f),
                size = Size(lockW * 0.60f, lockH * 0.85f),
                style = Stroke(width = w * 0.020f, cap = StrokeCap.Round)
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(lockX, lockY),
                size = Size(lockW, lockH),
                cornerRadius = CornerRadius(w * 0.022f, w * 0.022f)
            )
            drawCircle(color = discLight, radius = w * 0.013f, center = Offset(cx, lockY + lockH * 0.48f))
        } else {
            // Subtle crisp geometric chest diamonds (inspired by Swiss owl motifs)
            val diamondColor = plumageTop.copy(alpha = 0.34f)
            val dR = w * 0.020f
            drawDiamond(Offset(cx, cy + h * 0.115f), dR, diamondColor)
            drawDiamond(Offset(cx - w * 0.044f, cy + h * 0.160f), dR * 0.85f, diamondColor)
            drawDiamond(Offset(cx + w * 0.044f, cy + h * 0.160f), dR * 0.85f, diamondColor)
            drawDiamond(Offset(cx, cy + h * 0.205f), dR * 0.78f, diamondColor)
        }

        // 7. Geometric Heart/Shield Facial Disc framing piercing eyes
        val eyeY = cy - h * 0.135f
        val eyeOffset = w * 0.116f
        val eyeOuterR = w * 0.104f
        val discR = eyeOuterR * 1.32f
        val faceDiscPath = Path().apply {
            moveTo(cx, eyeY - discR * 0.28f)
            cubicTo(
                cx + eyeOffset * 0.45f, eyeY - discR * 1.04f,
                cx + eyeOffset + discR, eyeY - discR * 0.90f,
                cx + eyeOffset + discR, eyeY + discR * 0.04f
            )
            cubicTo(
                cx + eyeOffset + discR * 0.96f, eyeY + discR * 0.92f,
                cx + eyeOffset * 0.36f, eyeY + discR * 1.06f,
                cx, eyeY + discR * 0.72f
            )
            cubicTo(
                cx - eyeOffset * 0.36f, eyeY + discR * 1.06f,
                cx - eyeOffset - discR * 0.96f, eyeY + discR * 0.92f,
                cx - eyeOffset - discR, eyeY + discR * 0.04f
            )
            cubicTo(
                cx - eyeOffset - discR, eyeY - discR * 0.90f,
                cx - eyeOffset * 0.45f, eyeY - discR * 1.04f,
                cx, eyeY - discR * 0.28f
            )
            close()
        }
        drawPath(path = faceDiscPath, color = discLight)
        drawPath(path = faceDiscPath, color = inkOutline.copy(alpha = 0.65f), style = Stroke(width = w * 0.013f, join = StrokeJoin.Round))

        // 8. Piercing Amber-Gold Eyes
        val pupilR = eyeOuterR * 0.56f
        val lookShiftX = when (mood) {
            OwlyMood.CURIOUS -> w * 0.015f
            OwlyMood.WAVING -> sin(floatPhase * 0.5f) * w * 0.008f
            else -> 0f
        }
        val lookShiftY = if (mood == OwlyMood.KEYGEN) -h * 0.012f else 0f
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * eyeOffset
            when {
                mood == OwlyMood.VERIFIED -> {
                    drawArc(
                        color = inkOutline,
                        startAngle = 195f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(ex - eyeOuterR * 0.72f, eyeY - eyeOuterR * 0.22f),
                        size = Size(eyeOuterR * 1.44f, eyeOuterR * 0.90f),
                        style = Stroke(width = w * 0.026f, cap = StrokeCap.Round)
                    )
                }
                isBlinking -> {
                    drawArc(
                        color = inkOutline,
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(ex - eyeOuterR * 0.72f, eyeY - eyeOuterR * 0.30f),
                        size = Size(eyeOuterR * 1.44f, eyeOuterR * 0.75f),
                        style = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
                    )
                }
                else -> {
                    val px = ex + lookShiftX
                    val py = eyeY + lookShiftY
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(irisGoldBright, irisGold),
                            center = Offset(px, py),
                            radius = eyeOuterR * 0.90f
                        ),
                        radius = eyeOuterR * 0.88f,
                        center = Offset(ex, eyeY)
                    )
                    drawCircle(
                        color = inkOutline.copy(alpha = 0.78f),
                        radius = eyeOuterR * 0.88f,
                        center = Offset(ex, eyeY),
                        style = Stroke(width = w * 0.013f)
                    )
                    drawCircle(color = Color(0xFF09111B), radius = pupilR, center = Offset(px, py))
                    drawCircle(
                        color = Color.White,
                        radius = pupilR * 0.34f,
                        center = Offset(px - pupilR * 0.32f, py - pupilR * 0.32f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.75f),
                        radius = pupilR * 0.14f,
                        center = Offset(px + pupilR * 0.28f, py + pupilR * 0.26f)
                    )
                }
            }
        }

        // 9. Bold Architectural V-Brow Bridge sweeping across the facial disc
        val leftBrowLift = if (mood == OwlyMood.VERIFIED) -h * 0.016f else 0f
        val rightBrowLift = -curiousBrowTarget * h * 0.024f + leftBrowLift
        val browPath = Path().apply {
            moveTo(cx - eyeOffset - eyeOuterR * 1.18f, eyeY - eyeOuterR * 1.02f + leftBrowLift)
            quadraticBezierTo(cx - eyeOffset * 0.55f, eyeY - eyeOuterR * 0.98f + leftBrowLift, cx, eyeY - eyeOuterR * 0.34f)
            quadraticBezierTo(cx + eyeOffset * 0.55f, eyeY - eyeOuterR * 0.98f + rightBrowLift, cx + eyeOffset + eyeOuterR * 1.18f, eyeY - eyeOuterR * 1.02f + rightBrowLift)
        }
        drawPath(
            path = browPath,
            color = plumageBot,
            style = Stroke(width = w * 0.032f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // 10. Stealth privacy visor
        if (stealthFraction > 0.02f) {
            val lensW = eyeOuterR * 1.92f
            val lensH = eyeOuterR * 1.16f
            val glassColor = Color(0xFF0B141E).copy(alpha = 0.94f * stealthFraction)
            val frameColor = accentColor.copy(alpha = stealthFraction)
            val glintBrush = Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.28f * stealthFraction), Color.Transparent),
                start = Offset(cx - w * 0.35f + glintPhase * w * 0.7f, eyeY - lensH),
                end = Offset(cx - w * 0.15f + glintPhase * w * 0.7f, eyeY + lensH)
            )
            for (side in listOf(-1f, 1f)) {
                val topLeft = Offset(cx + side * eyeOffset - lensW / 2f, eyeY - lensH / 2f)
                drawRoundRect(color = glassColor, topLeft = topLeft, size = Size(lensW, lensH), cornerRadius = CornerRadius(lensH * 0.26f, lensH * 0.26f))
                drawRoundRect(brush = glintBrush, topLeft = topLeft, size = Size(lensW, lensH), cornerRadius = CornerRadius(lensH * 0.26f, lensH * 0.26f))
                drawRoundRect(color = frameColor.copy(alpha = 0.55f * stealthFraction), topLeft = topLeft, size = Size(lensW, lensH), cornerRadius = CornerRadius(lensH * 0.26f, lensH * 0.26f), style = Stroke(width = w * 0.013f))
            }
            drawLine(color = frameColor, start = Offset(cx - eyeOffset + lensW * 0.48f, eyeY - lensH * 0.15f), end = Offset(cx + eyeOffset - lensW * 0.48f, eyeY - lensH * 0.15f), strokeWidth = w * 0.024f)
        }

        // 11. Sleek Geometric Vertical Faceted Dagger Beak
        val beakTop = eyeY + h * 0.008f
        val beakMidY = beakTop + h * 0.030f
        val beakTipY = beakTop + h * 0.105f
        val beakHalfW = w * 0.042f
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
        val fullBeak = Path().apply {
            moveTo(cx, beakTop)
            lineTo(cx + beakHalfW, beakMidY)
            lineTo(cx, beakTipY)
            lineTo(cx - beakHalfW, beakMidY)
            close()
        }
        drawPath(leftBeakFacet, color = beakLight)
        drawPath(rightBeakFacet, color = beakShade)
        drawPath(fullBeak, color = inkOutline.copy(alpha = 0.72f), style = Stroke(width = w * 0.011f, join = StrokeJoin.Round))

        // 12. Layered Geometric Wings (fold cleanly or sweep across face on SHY_PIN / wave on WAVING)
        val waveAngle = when (mood) {
            OwlyMood.WAVING -> -36f + sin(wavePhase) * 16f
            OwlyMood.VERIFIED -> -42f + sin(wavePhase * 1.3f) * 12f
            OwlyMood.KEYGEN -> -16f + sin(wavePhase) * 10f
            OwlyMood.CURIOUS -> -6f
            OwlyMood.SHY_PIN, OwlyMood.LOCKED -> 0f
        }
        val leftIdleAngle = when (mood) {
            OwlyMood.WAVING -> 10f + sin(wavePhase + 1.1f) * 4f
            OwlyMood.VERIFIED -> 28f + sin(wavePhase * 1.3f) * 9f
            else -> 10f
        }

        val leftPivotX = cx - bodyW * 0.45f + (eyeCoverFraction * (bodyW * 0.25f))
        val leftPivotY = cy - h * 0.015f - (eyeCoverFraction * (h * 0.16f))
        rotate(degrees = leftIdleAngle - eyeCoverFraction * 58f, pivot = Offset(leftPivotX, leftPivotY)) {
            drawGeometricWing(
                pivotX = leftPivotX,
                pivotY = leftPivotY,
                wingW = w * 0.17f,
                wingH = h * 0.34f,
                isLeft = true,
                wingDark = wingPrimary,
                wingLight = plumageTop,
                featherAccent = wingFeatherHighlight,
                outlineColor = inkOutline,
                stroke = lineStroke
            )
        }

        val rightPivotX = cx + bodyW * 0.45f - (eyeCoverFraction * (bodyW * 0.25f))
        val rightPivotY = cy - h * 0.015f - (eyeCoverFraction * (h * 0.16f))
        val rightAngle = if (eyeCoverFraction > 0.05f) {
            -10f + eyeCoverFraction * 58f
        } else {
            -10f + waveAngle
        }
        rotate(degrees = rightAngle, pivot = Offset(rightPivotX, rightPivotY)) {
            drawGeometricWing(
                pivotX = rightPivotX,
                pivotY = rightPivotY,
                wingW = w * 0.17f,
                wingH = h * 0.34f,
                isLeft = false,
                wingDark = wingPrimary,
                wingLight = plumageTop,
                featherAccent = wingFeatherHighlight,
                outlineColor = inkOutline,
                stroke = lineStroke
            )
        }

        // 13. Amber-gold gripping talons seated directly on the angled perch branch
        drawPerchedTalons(
            cx = cx,
            perchStart = perchStart,
            perchEnd = perchEnd,
            unit = w * 0.040f,
            fill = irisGold,
            outline = inkOutline
        )

        // 14. Geometric stars / sparks in KEYGEN / VERIFIED
        if (mood == OwlyMood.KEYGEN || mood == OwlyMood.VERIFIED) {
            val sparkleColor = if (mood == OwlyMood.VERIFIED) palette.connected else irisGoldBright
            for (k in 0..2) {
                val angle = floatPhase + k * 2.094f
                val twinkle = 0.72f + 0.34f * sin(wavePhase + k * 1.7f)
                val sx = cx + cos(angle) * w * 0.42f
                val sy = cy - h * 0.06f + sin(angle) * h * 0.34f
                drawSparkleStar(center = Offset(sx, sy), radius = w * 0.034f * twinkle, color = sparkleColor.copy(alpha = 0.92f))
            }
        }
    }
}

private fun DrawScope.drawDiamond(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius * 0.76f, center.y)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius * 0.76f, center.y)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawGeometricWing(
    pivotX: Float,
    pivotY: Float,
    wingW: Float,
    wingH: Float,
    isLeft: Boolean,
    wingDark: Color,
    wingLight: Color,
    featherAccent: Color,
    outlineColor: Color,
    stroke: Stroke
) {
    val dir = if (isLeft) -1f else 1f
    val topY = pivotY - wingH * 0.24f
    val botY = pivotY + wingH * 0.74f
    val outerX = pivotX + dir * wingW * 0.78f
    val innerX = pivotX - dir * wingW * 0.16f

    val wingPath = Path().apply {
        moveTo(pivotX, topY)
        cubicTo(
            outerX, topY + wingH * 0.08f,
            outerX + dir * wingW * 0.10f, pivotY + wingH * 0.38f,
            pivotX + dir * wingW * 0.14f, botY
        )
        lineTo(innerX, pivotY + wingH * 0.42f)
        close()
    }
    drawPath(
        path = wingPath,
        brush = Brush.verticalGradient(colors = listOf(wingLight, wingDark), startY = topY, endY = botY)
    )
    // Crisp geometric diagonal feather cuts sweeping cleanly toward the wingtip
    for ((idx, lenFactor) in listOf(0.22f to 0.72f, 0.44f to 0.58f)) {
        val startY = topY + wingH * idx
        val startX = pivotX + dir * wingW * (0.28f + idx * 0.16f)
        val endX = pivotX + dir * wingW * (0.14f + idx * 0.08f)
        val endY = startY + wingH * (0.24f * lenFactor)
        drawLine(
            color = featherAccent.copy(alpha = 0.65f),
            start = Offset(startX, startY),
            end = Offset(endX, endY),
            strokeWidth = stroke.width * 0.68f,
            cap = StrokeCap.Round
        )
    }
    drawPath(path = wingPath, color = outlineColor.copy(alpha = 0.78f), style = stroke)
}

private fun DrawScope.drawSparkleStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.30f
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

private fun DrawScope.drawGeometricHornTuft(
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
    val tipX = baseX + dir * width * 0.98f
    val tipY = baseY - height * 0.68f
    val path = Path().apply {
        moveTo(baseX - dir * width * 0.12f, baseY + height * 0.36f)
        quadraticBezierTo(baseX + dir * width * 0.32f, baseY - height * 0.26f, tipX, tipY)
        quadraticBezierTo(baseX + dir * width * 0.58f, baseY + height * 0.06f, baseX + dir * width * 0.18f, baseY + height * 0.38f)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.linearGradient(colors = listOf(wingLight, wingDark), start = Offset(tipX, tipY), end = Offset(baseX, baseY + height * 0.4f))
    )
    drawPath(path = path, color = outlineColor.copy(alpha = 0.78f), style = stroke)
}

private fun DrawScope.drawPerchedTalons(
    cx: Float,
    perchStart: Offset,
    perchEnd: Offset,
    unit: Float,
    fill: Color,
    outline: Color
) {
    val outlineStroke = Stroke(width = unit * 0.22f, join = StrokeJoin.Round)
    val dx = perchEnd.x - perchStart.x
    val dy = perchEnd.y - perchStart.y
    for (side in listOf(-1f, 1f)) {
        val fx = cx + side * unit * 1.88f
        val t = ((fx - perchStart.x) / dx).coerceIn(0.1f, 0.9f)
        val perchY = perchStart.y + dy * t
        for (toeOffset in listOf(-0.55f, 0.15f)) {
            val tx = fx + toeOffset * unit * 0.95f
            val ty = perchY + unit * 0.48f
            val toeW = unit * 0.42f
            val toePath = Path().apply {
                moveTo(tx - toeW * 0.52f, perchY - unit * 0.55f)
                quadraticBezierTo(tx - toeW * 0.62f, perchY + unit * 0.10f, tx, ty)
                quadraticBezierTo(tx + toeW * 0.58f, perchY + unit * 0.10f, tx + toeW * 0.48f, perchY - unit * 0.55f)
                close()
            }
            drawPath(toePath, color = fill)
            drawPath(toePath, color = outline.copy(alpha = 0.75f), style = outlineStroke)
        }
    }
}
