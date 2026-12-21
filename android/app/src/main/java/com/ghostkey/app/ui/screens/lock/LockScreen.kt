package com.ghostkey.app.ui.screens.lock

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.components.InAppNumericKeypad
import com.ghostkey.app.ui.components.OwlyMascot
import com.ghostkey.app.ui.components.OwlyMood
import com.ghostkey.app.ui.components.PinCodeBoxes
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.GhostBitmapCache
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.staggeredEntrance
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Clean Lock Screen using the shared LTR-locked in-app keypad (guards against 3rd-party keyboard
 * logging, handles silent Duress PIN panic wipe, places biometric unlock right in the bottom-left
 * keypad slot when input is empty, and supports optional scrambled digit ordering).
 */
@Composable
fun LockScreen(
    onUnlock: () -> Unit,
    onDeviceUnlock: () -> Unit,
    onVerifyPin: (String) -> Boolean,
    onSilentVerifyPin: ((String) -> Boolean)? = null,
    scrambleKeypad: Boolean = false,
    appPinConfigured: Boolean = true,
    biometricUnlockEnabled: Boolean = true,
    autoTriggerBiometric: Boolean = false
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isRtl = GhostTheme.isRtl
    val haptics = rememberGhostHaptics()

    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var errorCount by remember { mutableIntStateOf(0) }
    var unlocked by remember { mutableStateOf(false) }
    var didAutoPrompt by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val digitsOrder = remember(scrambleKeypad, errorCount) {
        if (scrambleKeypad) listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9").shuffled()
        else null
    }

    LaunchedEffect(Unit) {
        // Evict volatile image cache whenever the lock curtain rises
        GhostBitmapCache.clear()
    }

    LaunchedEffect(autoTriggerBiometric, biometricUnlockEnabled) {
        if (autoTriggerBiometric && biometricUnlockEnabled && !didAutoPrompt) {
            didAutoPrompt = true
            kotlinx.coroutines.delay(220L)
            onDeviceUnlock()
        }
    }

    fun submitPin(pin: String) {
        if (pin.length < 4 || unlocked) return
        scope.launch {
            val ok = withContext(Dispatchers.Default) { onVerifyPin(pin) }
            if (ok) {
                haptics.unlockSuccess()
                unlocked = true
                onUnlock()
            } else {
                haptics.reject()
                isError = true
                errorCount++
                enteredPin = ""
            }
        }
    }

    LaunchedEffect(enteredPin) {
        if (unlocked || enteredPin.length < 4) return@LaunchedEffect
        val candidate = enteredPin
        if (candidate.length == 8) {
            submitPin(candidate)
        } else if (onSilentVerifyPin != null) {
            val ok = withContext(Dispatchers.Default) { onSilentVerifyPin(candidate) }
            if (ok && enteredPin == candidate && !unlocked) {
                haptics.unlockSuccess()
                unlocked = true
                onUnlock()
            }
        }
    }

    fun handleDigit(digit: String) {
        if (enteredPin.length >= 8) return
        isError = false
        enteredPin += digit
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                OwlyMascot(
                    mood = when {
                        unlocked -> OwlyMood.VERIFIED
                        enteredPin.isNotEmpty() -> OwlyMood.SHY_PIN
                        else -> OwlyMood.LOCKED
                    },
                    hideEyes = enteredPin.isNotEmpty(),
                    errorTrigger = errorCount,
                    isError = isError,
                    size = 96.dp,
                    modifier = Modifier.staggeredEntrance(0)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier.staggeredEntrance(1),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.lockScreenHeader,
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (isRtl) 0.sp else 0.8.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = strings.lockScreenSubtitle,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }

                if (appPinConfigured) {
                    Spacer(modifier = Modifier.height(22.dp))

                    PinCodeBoxes(
                        pinLength = maxOf(6, enteredPin.length),
                        enteredLength = enteredPin.length,
                        isError = isError,
                        errorKey = errorCount,
                        modifier = Modifier.staggeredEntrance(2)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier.heightIn(min = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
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
                                Spacer(modifier = Modifier.height(1.dp))
                            }
                        }
                    }
                }
            }

            if (appPinConfigured) {
                // Compact overlay slot for manual submit (any 4..8 digit PIN) without pushing keypad up
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp),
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
                            modifier = Modifier
                                .widthIn(max = 220.dp)
                                .heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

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
                    showBiometricKey = enteredPin.isEmpty() && biometricUnlockEnabled,
                    onBiometricClick = onDeviceUnlock,
                    digitsOrder = digitsOrder,
                    hasInput = enteredPin.isNotEmpty(),
                    modifier = Modifier.staggeredEntrance(3)
                )

                Spacer(modifier = Modifier.height(12.dp))
            } else {
                Spacer(modifier = Modifier.height(24.dp))
                PrimaryActionButton(
                    text = strings.deviceLockFallback,
                    onClick = {
                        haptics.tap()
                        onDeviceUnlock()
                    },
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .staggeredEntrance(2)
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
