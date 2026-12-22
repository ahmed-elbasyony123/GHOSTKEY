package com.ghostkey.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.shakeOnError
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Telegram-style segmented PIN digit boxes/capsules with spring dot pop-in, active slot bounce,
 * horizontal shake on error, and forced LTR layout so Arabic RTL never reverses PIN order.
 */
@Composable
fun PinCodeBoxes(
    pinLength: Int,
    enteredLength: Int,
    isError: Boolean = false,
    errorKey: Any? = enteredLength,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val count = pinLength.coerceAtLeast(1)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    contentDescription = "$enteredLength / $count"
                },
            contentAlignment = Alignment.Center
        ) {
            val spacing = if (count >= 7) 6.dp else 8.dp
            val maxBoxWidth = ((maxWidth - spacing * (count - 1)) / count).coerceIn(28.dp, 36.dp)
            val boxHeight = (maxBoxWidth * 1.28f).coerceIn(40.dp, 46.dp)
            val dotSize = if (maxBoxWidth < 34.dp) 10.dp else 12.dp
            Row(
                modifier = Modifier.shakeOnError(isError, key = errorKey),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until count) {
                    val isFilled = i < enteredLength
                    val isActive = i == enteredLength && !isError
                    val borderColor by animateColorAsState(
                        targetValue = when {
                            isError -> palette.error
                            isActive -> palette.accent
                            isFilled -> palette.textPrimary
                            else -> palette.divider
                        },
                        label = "PinBoxBorder"
                    )
                    val bgColor by animateColorAsState(
                        targetValue = when {
                            isError -> palette.errorSoft
                            isActive -> palette.accentSoft
                            else -> palette.surface
                        },
                        label = "PinBoxBg"
                    )
                    val popBounce = remember(i) { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(isFilled) {
                        if (isFilled) {
                            popBounce.snapTo(1f)
                            popBounce.animateTo(0f, GhostSprings.Bouncy)
                        }
                    }
                    val activeScale by animateFloatAsState(
                        targetValue = if (isActive) 1.07f else 1f,
                        animationSpec = GhostSprings.Bouncy,
                        label = "PinBoxScale"
                    )
                    Box(
                        modifier = Modifier
                            .size(width = maxBoxWidth, height = boxHeight)
                            .graphicsLayer {
                                val bounce = popBounce.value
                                val s = activeScale * (1f + 0.18f * bounce)
                                scaleX = s
                                scaleY = s
                                translationY = (-4.5f * bounce).dp.toPx()
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .background(bgColor)
                            .border(if (isActive || isError) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isFilled,
                            enter = scaleIn(
                                initialScale = 0.2f,
                                animationSpec = GhostSprings.Bouncy
                            ) + fadeIn(),
                            exit = scaleOut(targetScale = 0.2f) + fadeOut()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(dotSize)
                                    .clip(CircleShape)
                                    .background(if (isError) palette.error else palette.textPrimary)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * In-app numeric keypad with forced LTR digit ordering (1-2-3), tactile haptic feedback,
 * spring press bounce, optional biometric slot (bottom-left), and optional scrambled digit order.
 */
@Composable
fun InAppNumericKeypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    keySize: Dp = 68.dp,
    showBiometricKey: Boolean = false,
    onBiometricClick: (() -> Unit)? = null,
    digitsOrder: List<String>? = null,
    hasInput: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isRtl = GhostTheme.isRtl
    val clearLabel = strings.clearKeyLabel
    val haptics = rememberGhostHaptics()
    val digits = remember(digitsOrder) {
        if (digitsOrder != null && digitsOrder.size == 10) digitsOrder
        else listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    }
    val bottomLeftKey = if (showBiometricKey && onBiometricClick != null) "BIO" else "C"
    val rows = listOf(
        digits.subList(0, 3),
        digits.subList(3, 6),
        digits.subList(6, 9),
        listOf(bottomLeftKey, digits[9], "DEL")
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            for (row in rows) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (key in row) {
                        val isUtility = key == "C" || key == "DEL" || key == "BIO"
                        val keyEnabled = when (key) {
                            "C", "DEL" -> hasInput
                            else -> true
                        }
                        val interactionSource = remember(key) { MutableInteractionSource() }
                        val isPressed by interactionSource.collectIsPressedAsState()
                        val keyScale by animateFloatAsState(
                            targetValue = if (isPressed && keyEnabled) 0.88f else 1f,
                            animationSpec = GhostSprings.Bouncy,
                            label = "KeypadKeyScale"
                        )
                        val keyBg by animateColorAsState(
                            targetValue = when {
                                key == "BIO" && isPressed -> palette.accent.copy(alpha = 0.28f)
                                key == "BIO" -> palette.accentSoft
                                isPressed && isUtility && keyEnabled -> palette.surfaceVariant
                                isPressed && keyEnabled -> palette.accentSoft
                                key == "DEL" || key == "C" -> (if (palette.isDark) palette.surfaceElevated else palette.surface).copy(alpha = 0.75f)
                                else -> if (palette.isDark) palette.surfaceElevated else palette.surface
                            },
                            label = "KeypadKeyBg"
                        )
                        Box(
                            modifier = Modifier
                                .size(keySize)
                                .graphicsLayer {
                                    scaleX = keyScale
                                    scaleY = keyScale
                                    alpha = if (keyEnabled) 1f else 0.42f
                                }
                                .clip(CircleShape)
                                .background(keyBg)
                                .then(
                                    when {
                                        key == "BIO" -> Modifier.border(0.75.dp, palette.accent.copy(alpha = 0.38f), CircleShape)
                                        key == "DEL" || key == "C" -> Modifier.border(0.85.dp, if (palette.isDark) Color.White.copy(alpha = 0.14f) else palette.divider.copy(alpha = 0.65f), CircleShape)
                                        else -> Modifier.border(0.85.dp, if (palette.isDark) Color.White.copy(alpha = 0.18f) else palette.divider.copy(alpha = 0.8f), CircleShape)
                                    }
                                )
                                .clickable(
                                    enabled = keyEnabled,
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Button
                                ) {
                                    when (key) {
                                        "BIO" -> {
                                            haptics.tap()
                                            onBiometricClick?.invoke()
                                        }
                                        "C" -> {
                                            haptics.tick()
                                            onClear()
                                        }
                                        "DEL" -> {
                                            haptics.tap()
                                            onBackspace()
                                        }
                                        else -> {
                                            haptics.tap()
                                            onDigit(key)
                                        }
                                    }
                                }
                                .semantics {
                                    if (key == "C") {
                                        contentDescription = clearLabel
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when (key) {
                                "DEL" -> Icon(
                                    imageVector = AppIcons.Backspace,
                                    contentDescription = strings.backspaceLabel,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                "BIO" -> Icon(
                                    imageVector = AppIcons.Fingerprint,
                                    contentDescription = strings.deviceLockFallback,
                                    tint = palette.accent,
                                    modifier = Modifier.size(24.dp)
                                )
                                "C" -> Text(
                                    text = if (isRtl) "مسح" else "Clear",
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.SansSerif
                                )
                                else -> Text(
                                    text = key,
                                    color = palette.textPrimary,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.SansSerif
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
