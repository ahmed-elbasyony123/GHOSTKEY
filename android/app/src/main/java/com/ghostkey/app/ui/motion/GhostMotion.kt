package com.ghostkey.app.ui.motion

import android.os.Build
import android.provider.Settings
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ghostkey.app.ui.theme.GhostTheme

object GhostSprings {
    val Bouncy = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = Spring.StiffnessMediumLow
    )
    val Snappy = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )
    val Gentle = spring<Float>(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessLow
    )

    fun <T> snappy(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> gentle(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessLow
    )
}

/** Returns true when Android system animator scale is 0 (reduced motion enabled). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

@Stable
class GhostHaptics(private val view: View) {
    fun tap() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun tick() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Subtle tactile detent when crossing swipe/drag commit thresholds. */
    fun detent() {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.GESTURE_START
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(flag)
    }

    /** Ultra-light tick for media scrubbing and zoom boundary snaps. */
    fun scrubTick() {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(flag)
    }

    fun heavy() {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    fun confirm() {
        val flag = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> HapticFeedbackConstants.CONTEXT_CLICK
            else -> HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(flag)
    }

    fun reject() {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(flag)
    }
}

@Composable
fun rememberGhostHaptics(): GhostHaptics {
    val view = LocalView.current
    return remember(view) { GhostHaptics(view) }
}

/**
 * Applies smooth spring press-scale driven by an existing [InteractionSource],
 * never interfering with click or gesture handlers.
 */
fun Modifier.pressBounce(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) pressedScale else 1f,
        animationSpec = GhostSprings.Bouncy,
        label = "PressBounce"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Horizontal shake when [isError] flips to true (used for wrong PIN / validation failures).
 */
fun Modifier.shakeOnError(isError: Boolean, key: Any? = Unit): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val offset = remember { Animatable(0f) }
    LaunchedEffect(isError, key, reducedMotion) {
        if (!isError || reducedMotion) {
            offset.snapTo(0f)
            return@LaunchedEffect
        }
        val amplitudes = listOf(14f, -14f, 10f, -10f, 5f, -5f, 0f)
        for (target in amplitudes) {
            offset.animateTo(target, tween(40, easing = FastOutSlowInEasing))
        }
    }
    graphicsLayer {
        translationX = offset.value.dp.toPx()
    }
}

/**
 * Smooth entrance slide + fade for newly mounted cards/items.
 */
fun Modifier.staggeredEntrance(index: Int = 0): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        val delayMs = (index.coerceIn(0, 6) * 28).toLong()
        if (delayMs > 0L) kotlinx.coroutines.delay(delayMs)
        progress.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 14.dp.toPx()
        val s = 0.98f + p * 0.02f
        scaleX = s
        scaleY = s
    }
}

/**
 * Shared breathing/pulsing float value for live indicators, halos, and idle hero badges.
 * Smoothly returns to 1f when disabled or reduced motion is enabled without tearing down the transition.
 */
@Composable
fun rememberPulseProgress(
    enabled: Boolean = true,
    min: Float = 0.94f,
    max: Float = 1.06f,
    durationMs: Int = 1800,
    label: String = "GhostPulse"
): Float {
    val reducedMotion = rememberReducedMotion()
    val active = enabled && !reducedMotion
    val infinite = rememberInfiniteTransition(label = label)
    val rawValue by infinite.animateFloat(
        initialValue = min,
        targetValue = max,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = label
    )
    val weight by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(220),
        label = "${label}Weight"
    )
    return 1f + (rawValue - 1f) * weight
}

/** Returns +1 in LTR and -1 in RTL so horizontal push/pop animations match reading direction. */
@Composable
fun rtlSlideSign(): Int = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1

/**
 * Pure-Compose shimmer placeholder drawn in draw scope using composable-relative coordinates
 * (zero per-frame recomposition).
 */
fun Modifier.ghostShimmer(): Modifier = composed {
    val palette = GhostTheme.colors
    val reducedMotion = rememberReducedMotion()
    val baseColor = palette.surfaceVariant
    val highlightColor = palette.surfaceElevated
    if (reducedMotion) {
        return@composed drawBehind { drawRect(baseColor) }
    }
    val infinite = rememberInfiniteTransition(label = "GhostShimmer")
    val fraction = infinite.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "GhostShimmerShift"
    )
    val colors = remember(baseColor, highlightColor) {
        listOf(baseColor, highlightColor, baseColor)
    }
    drawBehind {
        val w = size.width.coerceAtLeast(1f)
        val band = (w * 0.65f).coerceAtLeast(120f)
        val startX = fraction.value * w - band * 0.5f
        val brush = Brush.linearGradient(
            colors = colors,
            start = Offset(startX, 0f),
            end = Offset(startX + band, size.height * 0.4f)
        )
        drawRect(brush)
    }
}

/**
 * Byte-budgeted volatile in-memory cache (~16 MB cap) for decoded chat thumbnails & avatars
 * so LazyColumn scrolling stays 60/120fps without risking OOM. Cleared explicitly on Panic Wipe / Lock.
 */
object GhostBitmapCache {
    private const val MAX_BYTES = 16 * 1024 * 1024 // 16 MB

    private val cache = object : LruCache<String, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return (value.width * value.height * 4).coerceAtLeast(4096)
        }
    }

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }

    fun clear() {
        cache.evictAll()
    }
}
