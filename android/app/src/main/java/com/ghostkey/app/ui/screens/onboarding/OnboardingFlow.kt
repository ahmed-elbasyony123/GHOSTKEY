package com.ghostkey.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.AppLanguage
import com.ghostkey.app.RelayTestState
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberPulseProgress
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Telegram-clean single-task Onboarding Flow:
 * 0: Welcome + Language toggle
 * 1: Display Name + Relay URL (with Test Connection) + Ephemeral toggle
 * 2: 6-digit PIN via In-App Keypad (with Skip) -> Keygen Spinner
 */
@Composable
fun OnboardingFlow(
    language: AppLanguage,
    onToggleLanguage: (AppLanguage) -> Unit,
    relayTestState: RelayTestState,
    onTestRelay: (String) -> Unit,
    onResetRelayTest: () -> Unit,
    isGeneratingKey: Boolean,
    onCompleteOnboarding: (alias: String, relayUrl: String, appPin: String?, ephemeralMode: Boolean) -> Unit
) {
    val palette = GhostTheme.colors
    var step by remember { mutableIntStateOf(0) }
    var alias by remember { mutableStateOf("") }
    var relayUrl by remember { mutableStateOf("") }
    var ephemeralMode by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = palette.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .padding(innerPadding)
        ) {
            AnimatedVisibility(
                visible = !isGeneratingKey && step > 0,
                enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(160))
            ) {
                val totalSteps = if (ephemeralMode) 1f else 2f
                val progress by animateFloatAsState(
                    targetValue = (step / totalSteps).coerceIn(0.15f, 1f),
                    animationSpec = GhostSprings.Snappy,
                    label = "OnboardingProgress"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 36.dp, vertical = 10.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(palette.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.accent)
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = isGeneratingKey,
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(initialScale = 0.94f, animationSpec = GhostSprings.Gentle)) togetherWith
                            (fadeOut(tween(200)) + scaleOut(targetScale = 1.03f))
                    },
                    label = "OnboardingKeygenSwitch"
                ) { generating ->
                    if (generating) {
                        KeygenSpinnerStep()
                    } else {
                        AnimatedContent(
                            targetState = step,
                            transitionSpec = {
                                if (targetState > initialState) {
                                    (slideInHorizontally(tween(260)) { it / 2 } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(260)) { -it / 3 } + fadeOut(tween(180)))
                                } else {
                                    (slideInHorizontally(tween(260)) { -it / 2 } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(180)))
                                }
                            },
                            label = "OnboardingStep"
                        ) { currentStep ->
                            when (currentStep) {
                                0 -> WelcomeStep(
                                    language = language,
                                    onToggleLanguage = onToggleLanguage,
                                    onStart = { step = 1 }
                                )
                                1 -> IdentityRelayStep(
                                    alias = alias,
                                    onAliasChange = { alias = it },
                                    relayUrl = relayUrl,
                                    onRelayUrlChange = {
                                        relayUrl = it
                                        onResetRelayTest()
                                    },
                                    ephemeralMode = ephemeralMode,
                                    onEphemeralChange = { ephemeralMode = it },
                                    relayTestState = relayTestState,
                                    onTestRelay = { onTestRelay(relayUrl) },
                                    onBack = { step = 0 },
                                    onContinue = {
                                        if (ephemeralMode) {
                                            onCompleteOnboarding(alias, relayUrl, null, true)
                                        } else {
                                            step = 2
                                        }
                                    }
                                )
                                else -> PinSetupStep(
                                    onBack = { step = 1 },
                                    onSkip = { onCompleteOnboarding(alias, relayUrl, null, ephemeralMode) },
                                    onPinConfirmed = { pin -> onCompleteOnboarding(alias, relayUrl, pin, ephemeralMode) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeygenSpinnerStep() {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haloScale = rememberPulseProgress(min = 0.88f, max = 1.18f, durationMs = 1300, label = "KeygenHalo")
    val infinite = rememberInfiniteTransition(label = "KeygenSpin")
    val ringRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
        label = "KeygenOrbit"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(112.dp)) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .graphicsLayer {
                        scaleX = haloScale
                        scaleY = haloScale
                    }
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.12f))
            )
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .graphicsLayer { rotationZ = ringRotation }
                    .border(1.5.dp, palette.accent.copy(alpha = 0.38f), CircleShape)
            )
            Icon(
                imageVector = AppIcons.Key,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(44.dp)
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        CircularProgressIndicator(
            color = palette.accent,
            strokeWidth = 3.dp,
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = strings.keygenTitle,
            color = palette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.keygenSubtitle,
            color = palette.textSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
    }
}
