package com.ghostkey.app.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.motion.GhostSoundEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class EasterEggTier {
    STARTER_GOONER,
    BIG_GOONER
}

data class EasterEggAchievementEvent(
    val id: Long,
    val tier: EasterEggTier,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val badgeEmoji: String
)

/**
 * Pure, RAM-only detector for the "send nudes" meme achievement easter egg.
 * Zero bytes are ever persisted to disk.
 */
object EasterEggAchievementDetector {
    private val SEND_NUDES_REGEX = Regex("""\bsend\s+nudes\b""", RegexOption.IGNORE_CASE)

    fun matchesSendNudes(text: String): Boolean = SEND_NUDES_REGEX.containsMatchIn(text)

    fun buildEventForCount(triggerCount: Int, id: Long = System.nanoTime()): EasterEggAchievementEvent {
        return if (triggerCount <= 1) {
            EasterEggAchievementEvent(
                id = id,
                tier = EasterEggTier.STARTER_GOONER,
                eyebrow = "ACHIEVEMENT UNLOCKED",
                title = "Starter Gooner",
                subtitle = "Wasted potential? Not anymore.",
                badgeEmoji = "🏆"
            )
        } else {
            EasterEggAchievementEvent(
                id = id,
                tier = EasterEggTier.BIG_GOONER,
                eyebrow = "ACHIEVEMENT UPGRADED",
                title = "Big Gooner",
                subtitle = "Zero logs. Maximum audacity.",
                badgeEmoji = "👑"
            )
        }
    }
}

private fun triggerAchievementVibration(context: Context, tier: EasterEggTier) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return

        val (timings, amplitudes) = when (tier) {
            EasterEggTier.STARTER_GOONER -> Pair(
                longArrayOf(0L, 38L, 42L, 58L, 38L, 115L),
                intArrayOf(0, 150, 0, 210, 0, 255)
            )
            EasterEggTier.BIG_GOONER -> Pair(
                longArrayOf(0L, 55L, 35L, 75L, 35L, 55L, 30L, 170L),
                intArrayOf(0, 190, 0, 240, 0, 210, 0, 255)
            )
        }
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }
}

@Composable
internal fun AchievementOverlayHost(
    event: EasterEggAchievementEvent?,
    onConsumed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeEvent by remember { mutableStateOf<EasterEggAchievementEvent?>(null) }
    var visible by remember { mutableStateOf(false) }
    var screenFlickerAlpha by remember { mutableFloatStateOf(0f) }
    var cardFlickerAlpha by remember { mutableFloatStateOf(1f) }
    val shakeOffsetPx = remember { Animatable(0f) }
    val badgeScale = remember { Animatable(0.4f) }

    LaunchedEffect(event?.id) {
        if (event == null) return@LaunchedEffect
        activeEvent = event
        visible = true

        triggerAchievementVibration(context, event.tier)
        GhostSoundEngine.play(context, GhostSoundEngine.Cue.ACHIEVEMENT_UNLOCK)

        // Badge pop animation
        launch {
            badgeScale.snapTo(0.4f)
            badgeScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }

        // Screen edge neon flicker + card glitch flicker
        launch {
            val peaks = if (event.tier == EasterEggTier.BIG_GOONER) {
                listOf(0.28f, 0.0f, 0.22f, 0.0f, 0.18f, 0.0f, 0.12f, 0.0f)
            } else {
                listOf(0.20f, 0.0f, 0.14f, 0.0f, 0.09f, 0.0f)
            }
            for (alpha in peaks) {
                screenFlickerAlpha = alpha
                delay(52L)
            }
            screenFlickerAlpha = 0f
        }

        launch {
            val cardFlickers = if (event.tier == EasterEggTier.BIG_GOONER) {
                listOf(0.35f, 1.0f, 0.50f, 1.0f, 0.65f, 1.0f, 0.78f, 1.0f)
            } else {
                listOf(0.45f, 1.0f, 0.65f, 1.0f, 0.82f, 1.0f)
            }
            for (a in cardFlickers) {
                cardFlickerAlpha = a
                delay(48L)
            }
            cardFlickerAlpha = 1f
        }

        // Punchy micro-shake (stronger for Big Gooner)
        launch {
            val amp = if (event.tier == EasterEggTier.BIG_GOONER) 14f else 7f
            val steps = listOf(-amp, amp, -amp * 0.65f, amp * 0.65f, -amp * 0.3f, 0f)
            for (dx in steps) {
                shakeOffsetPx.animateTo(dx, tween(40, easing = LinearEasing))
            }
        }

        delay(if (event.tier == EasterEggTier.BIG_GOONER) 4200L else 3600L)
        visible = false
        delay(280L)
        activeEvent = null
        onConsumed()
    }

    val current = activeEvent ?: return
    val isBig = current.tier == EasterEggTier.BIG_GOONER
    val accentPrimary = if (isBig) Color(0xFFEC4899) else Color(0xFFF59E0B)
    val accentSecondary = if (isBig) Color(0xFFFACC15) else Color(0xFF38BDF8)
    val cardBgStart = if (isBig) Color(0xFF1F0A24) else Color(0xFF111827)
    val cardBgEnd = if (isBig) Color(0xFF2B1020) else Color(0xFF1A1523)

    val infiniteTransition = rememberInfiniteTransition(label = "achievementShimmer")
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerX"
    )
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Non-blocking full-screen neon vignette flicker
        if (screenFlickerAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accentPrimary.copy(alpha = screenFlickerAlpha * 0.35f),
                                accentSecondary.copy(alpha = screenFlickerAlpha * 0.55f),
                                accentPrimary.copy(alpha = screenFlickerAlpha)
                            )
                        )
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { -it - 40 } + fadeIn(tween(180)) + scaleIn(initialScale = 0.86f),
            exit = slideOutVertically(tween(240)) { -it - 40 } + fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 14.dp, start = 18.dp, end = 18.dp)
        ) {
            val shape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier
                    .offset { IntOffset(shakeOffsetPx.value.roundToInt(), 0) }
                    .alpha(cardFlickerAlpha)
                    .fillMaxWidth()
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(listOf(cardBgStart, cardBgEnd))
                    )
                    .border(
                        width = if (isBig) 1.8.dp else 1.4.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                accentPrimary.copy(alpha = glowPulse),
                                accentSecondary.copy(alpha = glowPulse),
                                accentPrimary.copy(alpha = glowPulse)
                            )
                        ),
                        shape = shape
                    )
                    .drawWithContent {
                        drawContent()
                        val w = size.width
                        val h = size.height
                        val startX = w * shimmerProgress
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (isBig) 0.24f else 0.16f),
                                    Color.Transparent
                                ),
                                start = Offset(startX - w * 0.22f, 0f),
                                end = Offset(startX + w * 0.22f, h)
                            )
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .scale(badgeScale.value)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    accentSecondary.copy(alpha = 0.34f),
                                    accentPrimary.copy(alpha = 0.22f)
                                )
                            )
                        )
                        .border(
                            width = 1.5.dp,
                            color = accentSecondary.copy(alpha = glowPulse),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = current.badgeEmoji,
                        fontSize = 22.sp
                    )
                }

                Spacer(Modifier.width(13.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = current.eyebrow,
                        color = accentSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.4.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = current.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.2.sp
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = current.subtitle,
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
