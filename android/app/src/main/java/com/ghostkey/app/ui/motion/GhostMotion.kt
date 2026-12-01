package com.ghostkey.app.ui.motion

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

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

@Stable
class GhostHaptics(private val view: View) {
    fun tap() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun tick() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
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
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = GhostSprings.Bouncy,
        label = "PressBounce"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Horizontal spring shake when [isError] flips to true (used for wrong PIN / validation failures).
 */
fun Modifier.shakeOnError(isError: Boolean, key: Any? = Unit): Modifier = composed {
    val offset = remember { Animatable(0f) }
    LaunchedEffect(isError, key) {
        if (!isError) {
            offset.snapTo(0f)
            return@LaunchedEffect
        }
        val amplitudes = listOf(16f, -16f, 11f, -11f, 6f, -6f, 0f)
        for (target in amplitudes) {
            offset.animateTo(target, tween(42, easing = FastOutSlowInEasing))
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
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, 6) * 30).toLong()
        if (delayMs > 0L) kotlinx.coroutines.delay(delayMs)
        progress.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 18.dp.toPx()
        val s = 0.97f + p * 0.03f
        scaleX = s
        scaleY = s
    }
}

/**
 * Shared breathing/pulsing float value for live indicators, halos, and idle hero badges.
 */
@Composable
fun rememberPulseProgress(
    enabled: Boolean = true,
    min: Float = 0.94f,
    max: Float = 1.06f,
    durationMs: Int = 1400,
    label: String = "GhostPulse"
): Float {
    if (!enabled) return 1f
    val infinite = rememberInfiniteTransition(label = label)
    val value by infinite.animateFloat(
        initialValue = min,
        targetValue = max,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = label
    )
    return value
}
