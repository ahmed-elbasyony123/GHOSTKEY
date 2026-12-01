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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.shakeOnError
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Telegram-style segmented PIN digit boxes with spring dot pop-in, active slot bounce,
 * and horizontal shake animation on PIN error.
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
    Row(
        modifier = modifier.shakeOnError(isError, key = errorKey),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until pinLength) {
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
            val boxScale by animateFloatAsState(
                targetValue = if (isActive) 1.07f else 1f,
                animationSpec = GhostSprings.Bouncy,
                label = "PinBoxScale"
            )
            Box(
                modifier = Modifier
                    .size(width = 42.dp, height = 50.dp)
                    .graphicsLayer {
                        scaleX = boxScale
                        scaleY = boxScale
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(if (isActive || isError) 2.dp else 1.dp, borderColor, RoundedCornerShape(12.dp)),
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
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (isError) palette.error else palette.textPrimary)
                    )
                }
            }
        }
    }
}

/**
 * In-app numeric keypad with tactile haptic feedback and spring press animation per key.
 */
@Composable
fun InAppNumericKeypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    keySize: Dp = 68.dp,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("C", "0", "DEL")
    )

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
                    val isUtility = key == "C" || key == "DEL"
                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()
                    val keyScale by animateFloatAsState(
                        targetValue = if (isPressed) 0.88f else 1f,
                        animationSpec = GhostSprings.Bouncy,
                        label = "KeypadKeyScale"
                    )
                    val keyBg by animateColorAsState(
                        targetValue = when {
                            isPressed && isUtility -> palette.surfaceVariant
                            isPressed -> palette.accent.copy(alpha = 0.16f)
                            isUtility -> Color.Transparent
                            else -> palette.surface
                        },
                        label = "KeypadKeyBg"
                    )
                    Box(
                        modifier = Modifier
                            .size(keySize)
                            .graphicsLayer {
                                scaleX = keyScale
                                scaleY = keyScale
                            }
                            .clip(CircleShape)
                            .background(keyBg)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                when (key) {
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
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (key == "DEL") {
                            Icon(
                                imageVector = AppIcons.Backspace,
                                contentDescription = "Backspace",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = key,
                                color = if (key == "C") palette.textSecondary else palette.textPrimary,
                                fontSize = if (key == "C") 18.sp else 24.sp,
                                fontWeight = if (key == "C") FontWeight.Medium else FontWeight.SemiBold,
                                fontFamily = FontFamily.SansSerif
                            )
                        }
                    }
                }
            }
        }
    }
}
