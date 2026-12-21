package com.ghostkey.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.components.InAppNumericKeypad
import com.ghostkey.app.ui.components.PinCodeBoxes
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rtlSlideSign
import com.ghostkey.app.ui.motion.staggeredEntrance
import com.ghostkey.app.ui.theme.GhostTheme

private const val ONBOARDING_PIN_LENGTH = 6

@Composable
internal fun PinSetupStep(
    firstPin: String?,
    currentInput: String,
    isMismatchError: Boolean,
    errorCount: Int,
    isSubmitted: Boolean,
    onStateChange: (
        firstPin: String?,
        currentInput: String,
        isMismatchError: Boolean,
        errorCount: Int,
        isSubmitted: Boolean
    ) -> Unit,
    onPinConfirmed: (String) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val slideSign = rtlSlideSign()

    val isConfirming = firstPin != null

    fun handleDigit(digit: String) {
        if (isSubmitted || currentInput.length >= ONBOARDING_PIN_LENGTH) return
        val next = currentInput + digit
        if (next.length == ONBOARDING_PIN_LENGTH) {
            val chosen = firstPin
            if (chosen == null) {
                haptics.confirm()
                onStateChange(next, "", false, errorCount, false)
            } else if (chosen == next) {
                haptics.confirm()
                onStateChange(chosen, next, false, errorCount, true)
                onPinConfirmed(next)
            } else {
                haptics.reject()
                onStateChange(null, "", true, errorCount + 1, false)
            }
        } else {
            onStateChange(firstPin, next, false, errorCount, false)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AnimatedContent(
                targetState = isConfirming,
                transitionSpec = {
                    if (targetState) {
                        (slideInHorizontally(tween(220)) { slideSign * (it / 2) } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(180)) { -slideSign * (it / 2) } + fadeOut(tween(150)))
                    } else {
                        (slideInHorizontally(tween(220)) { -slideSign * (it / 2) } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(180)) { slideSign * (it / 2) } + fadeOut(tween(150)))
                    }
                },
                label = "PinSetupHeader"
            ) { confirming ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (confirming) strings.pinConfirmTitle else strings.pinTitle,
                        color = palette.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (confirming) strings.pinConfirmSubtitle else strings.pinSubtitle,
                        color = palette.textSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            PinCodeBoxes(
                pinLength = ONBOARDING_PIN_LENGTH,
                enteredLength = currentInput.length,
                isError = isMismatchError,
                errorKey = errorCount,
                modifier = Modifier.staggeredEntrance(0)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isMismatchError,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "PinSetupNote"
                ) { mismatch ->
                    if (mismatch) {
                        Text(
                            text = strings.pinMismatchError,
                            color = palette.error,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Text(
                            text = strings.pinSecurityNote,
                            color = palette.textTertiary,
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        InAppNumericKeypad(
            onDigit = ::handleDigit,
            onBackspace = {
                if (currentInput.isNotEmpty()) {
                    onStateChange(firstPin, currentInput.dropLast(1), false, errorCount, false)
                }
            },
            onClear = {
                onStateChange(firstPin, "", false, errorCount, false)
            },
            hasInput = currentInput.isNotEmpty(),
            modifier = Modifier.staggeredEntrance(1)
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}
