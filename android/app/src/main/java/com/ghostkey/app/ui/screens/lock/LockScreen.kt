package com.ghostkey.app.ui.screens.lock

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.InAppNumericKeypad
import com.ghostkey.app.ui.components.PinCodeBoxes
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rememberPulseProgress
import com.ghostkey.app.ui.motion.staggeredEntrance
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Clean Lock Screen using the shared in-app keypad (guards against 3rd-party keyboard logging
 * and handles silent Duress PIN panic wipe identically to normal unlock attempts).
 */
@Composable
fun LockScreen(
    onUnlock: () -> Unit,
    onDeviceUnlock: () -> Unit,
    onVerifyPin: (String) -> Boolean
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val badgePulse = rememberPulseProgress(min = 0.94f, max = 1.07f, durationMs = 1700, label = "LockBadgePulse")

    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var errorCount by remember { mutableIntStateOf(0) }

    fun submitPin(pin: String) {
        if (pin.length < 4) return
        if (onVerifyPin(pin)) {
            haptics.confirm()
            onUnlock()
        } else {
            haptics.reject()
            isError = true
            errorCount++
            enteredPin = ""
        }
    }

    fun handleDigit(digit: String) {
        if (enteredPin.length >= 8) return
        isError = false
        val next = enteredPin + digit
        enteredPin = next
        if (next.length == 6 && onVerifyPin(next)) {
            haptics.confirm()
            onUnlock()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(0.5f))

            Box(
                modifier = Modifier
                    .size(58.dp)
                    .staggeredEntrance(0)
                    .graphicsLayer {
                        scaleX = badgePulse
                        scaleY = badgePulse
                    }
                    .clip(CircleShape)
                    .background(palette.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier.staggeredEntrance(1),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.lockScreenHeader,
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = strings.lockScreenSubtitle,
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            PinCodeBoxes(
                pinLength = maxOf(6, enteredPin.length),
                enteredLength = enteredPin.length,
                isError = isError,
                errorKey = errorCount,
                modifier = Modifier.staggeredEntrance(2)
            )

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedContent(
                targetState = isError,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                label = "LockError"
            ) { err ->
                if (err) {
                    Text(
                        text = strings.invalidPinError,
                        color = palette.error,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                } else {
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            Spacer(modifier = Modifier.weight(0.5f))

            InAppNumericKeypad(
                onDigit = ::handleDigit,
                onBackspace = {
                    if (enteredPin.isNotEmpty()) {
                        enteredPin = enteredPin.dropLast(1)
                        isError = false
                    }
                },
                onClear = {
                    enteredPin = ""
                    isError = false
                },
                modifier = Modifier.staggeredEntrance(3)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Fixed-height slot prevents the keypad from shifting upward when the 4th digit is typed.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = enteredPin.length >= 4,
                    enter = scaleIn(initialScale = 0.85f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(150)),
                    exit = scaleOut(targetScale = 0.85f) + fadeOut(tween(120))
                ) {
                    PrimaryActionButton(
                        text = strings.continueBtn,
                        onClick = { submitPin(enteredPin) },
                        modifier = Modifier.widthIn(max = 260.dp)
                    )
                }
            }

            TextButton(onClick = {
                haptics.tap()
                onDeviceUnlock()
            }) {
                Icon(AppIcons.Fingerprint, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.deviceLockFallback, color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
