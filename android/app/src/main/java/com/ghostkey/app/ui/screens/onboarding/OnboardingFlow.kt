package com.ghostkey.app.ui.screens.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.ghostkey.app.RelayProbeState
import com.ghostkey.app.RelayTestState
import com.ghostkey.app.net.ArtiTorState
import com.ghostkey.app.net.ImportedRelayConfig
import com.ghostkey.app.ui.components.OwlyMascot
import com.ghostkey.app.ui.components.OwlyMood
import com.ghostkey.app.ui.dialogs.ImportRelayDialog
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rememberPulseProgress
import com.ghostkey.app.ui.motion.rtlSlideSign
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Telegram-clean Onboarding Flow with a single persistent Owly stage across steps:
 * 0: Welcome + Language toggle
 * 1: Display Name + Relay URL (with Test Connection) + Ephemeral toggle
 * 2: 6-digit PIN via In-App Keypad (with Skip) -> Keygen Spinner
 */
@Composable
fun OnboardingFlow(
    language: AppLanguage,
    onToggleLanguage: (AppLanguage) -> Unit,
    initialRelayUrl: String = "",
    relayTestState: RelayTestState,
    onTestRelay: (String) -> Unit,
    onResetRelayTest: () -> Unit,
    showImportRelayDialog: Boolean = false,
    pendingRelayImport: ImportedRelayConfig? = null,
    relayProbeState: RelayProbeState = RelayProbeState.Idle,
    artiState: ArtiTorState = ArtiTorState.Idle,
    onOpenImportRelay: () -> Unit = {},
    onDismissImportRelay: () -> Unit = {},
    onStageRelayImport: (ImportedRelayConfig) -> Unit = {},
    onClearStagedRelay: () -> Unit = {},
    onProbeRelay: (String) -> Unit = {},
    onConfirmRelayImport: (ImportedRelayConfig, Boolean) -> Unit = { _, _ -> },
    isGeneratingKey: Boolean,
    onCompleteOnboarding: (alias: String, relayUrl: String, appPin: String?, ephemeralMode: Boolean) -> Unit,
    initialStep: Int = 0,
    initialAlias: String = "",
    initialShowRelayWizard: Boolean = false
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val slideSign = rtlSlideSign()

    var step by remember { mutableIntStateOf(initialStep) }
    var alias by remember { mutableStateOf(initialAlias) }
    var relayUrl by remember { mutableStateOf(initialRelayUrl) }
    var ephemeralMode by remember { mutableStateOf(false) }
    var showRelayWizard by remember { mutableStateOf(initialShowRelayWizard) }

    LaunchedEffect(initialRelayUrl) {
        if (initialRelayUrl.isNotBlank() && initialRelayUrl != relayUrl) {
            relayUrl = initialRelayUrl
        }
    }

    // Shared PinSetup state hoisted so the persistent Owly stage reacts live
    var pinFirst by remember { mutableStateOf<String?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var pinMismatchError by remember { mutableStateOf(false) }
    var pinErrorCount by remember { mutableIntStateOf(0) }
    var pinSubmitted by remember { mutableStateOf(false) }

    BackHandler(enabled = !isGeneratingKey && step > 0) {
        haptics.tap()
        if (step == 3 && pinFirst != null) {
            pinFirst = null
            pinInput = ""
            pinMismatchError = false
        } else {
            step = (step - 1).coerceAtLeast(0)
        }
    }

    val owlyMood = when {
        isGeneratingKey -> OwlyMood.KEYGEN
        step == 0 -> OwlyMood.WAVING
        step == 1 -> OwlyMood.VERIFIED
        step == 2 && relayTestState is RelayTestState.Success -> OwlyMood.VERIFIED
        step == 2 -> OwlyMood.CURIOUS
        else -> OwlyMood.SHY_PIN
    }
    val owlySize by animateDpAsState(
        targetValue = when {
            isGeneratingKey -> 108.dp
            step == 0 -> 124.dp
            step == 1 -> 74.dp
            step == 2 -> 68.dp
            else -> 80.dp
        },
        animationSpec = GhostSprings.gentle(),
        label = "SharedOwlySize"
    )
    val owlyStageHeight by animateDpAsState(
        targetValue = when {
            isGeneratingKey -> 146.dp
            step == 0 -> 172.dp
            step == 1 -> 86.dp
            step == 2 -> 76.dp
            else -> 94.dp
        },
        animationSpec = GhostSprings.gentle(),
        label = "SharedOwlyStageHeight"
    )

    val outerHalo = rememberPulseProgress(
        enabled = step == 0 || isGeneratingKey,
        min = 0.90f,
        max = 1.15f,
        durationMs = 1700,
        label = "StageHaloOuter"
    )
    val innerHalo = rememberPulseProgress(
        enabled = step == 0 || isGeneratingKey,
        min = 0.95f,
        max = 1.07f,
        durationMs = 1500,
        label = "StageHaloInner"
    )

    Scaffold(
        containerColor = palette.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .padding(innerPadding)
        ) {
            // Unified Onboarding Top Chrome (Language toggle on Step 0, Back + Progress + Skip on Steps 1..2)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isGeneratingKey && step == 0,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140)),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    val langInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .pressBounce(langInteraction, pressedScale = 0.92f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.divider, RoundedCornerShape(22.dp))
                            .clickable(interactionSource = langInteraction, indication = null) {
                                haptics.tick()
                                val next = if (language == AppLanguage.EN) AppLanguage.AR else AppLanguage.EN
                                onToggleLanguage(next)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ExtraIcons.Language,
                            contentDescription = strings.languageToggleLabel,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        AnimatedContent(
                            targetState = language,
                            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                            label = "WelcomeLangText"
                        ) { lang ->
                            Text(
                                text = if (lang == AppLanguage.EN) "عربي" else "EN",
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isGeneratingKey && step > 0,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val totalSteps = if (ephemeralMode) 2f else 3f
                    val progress by animateFloatAsState(
                        targetValue = (step / totalSteps).coerceIn(0.15f, 1f),
                        animationSpec = GhostSprings.Snappy,
                        label = "OnboardingProgress"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            haptics.tap()
                            if (step == 3 && pinFirst != null) {
                                pinFirst = null
                                pinInput = ""
                                pinMismatchError = false
                            } else {
                                step = (step - 1).coerceAtLeast(0)
                            }
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.backBtn,
                                tint = palette.textPrimary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 14.dp)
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

                        if (step == 3) {
                            TextButton(onClick = {
                                haptics.tick()
                                onCompleteOnboarding(alias, relayUrl, null, ephemeralMode)
                            }) {
                                Text(
                                    text = strings.skipBtn,
                                    color = palette.accent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(48.dp))
                        }
                    }
                }
            }

            if (isGeneratingKey) {
                Spacer(modifier = Modifier.weight(0.55f))
            } else if (step == 0) {
                Spacer(modifier = Modifier.weight(0.35f))
            }

            // Persistent Shared Owly Stage across all onboarding steps & keygen
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(owlyStageHeight),
                contentAlignment = Alignment.Center
            ) {
                if (step == 0 || isGeneratingKey) {
                    Box(
                        modifier = Modifier
                            .size(if (isGeneratingKey) 136.dp else 156.dp)
                            .graphicsLayer {
                                scaleX = outerHalo
                                scaleY = outerHalo
                            }
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.06f))
                            .border(1.dp, palette.accent.copy(alpha = 0.14f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(if (isGeneratingKey) 108.dp else 122.dp)
                            .graphicsLayer {
                                scaleX = innerHalo
                                scaleY = innerHalo
                            }
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.11f))
                            .then(
                                if (isGeneratingKey) {
                                    Modifier.border(1.5.dp, palette.accent.copy(alpha = 0.35f), CircleShape)
                                } else Modifier
                            )
                    )
                }

                OwlyMascot(
                    mood = owlyMood,
                    hideEyes = step == 3 && pinInput.isNotEmpty(),
                    isStealth = step >= 2 && ephemeralMode,
                    hopTrigger = Triple(step, language, ephemeralMode) to (pinFirst != null) to (relayTestState is RelayTestState.Success),
                    errorTrigger = when {
                        step == 2 && relayTestState is RelayTestState.Failed -> relayTestState
                        step == 3 -> pinErrorCount
                        else -> null
                    },
                    size = owlySize
                )
            }

            // Lower Step Content Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = isGeneratingKey,
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(initialScale = 0.94f, animationSpec = GhostSprings.Gentle)) togetherWith
                            (fadeOut(tween(200)) + scaleOut(targetScale = 1.03f))
                    },
                    label = "OnboardingKeygenSwitch"
                ) { generating ->
                    if (generating) {
                        KeygenSpinnerDetails()
                    } else {
                        AnimatedContent(
                            targetState = step,
                            transitionSpec = {
                                if (targetState > initialState) {
                                    (slideInHorizontally(tween(260)) { slideSign * (it / 2) } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(260)) { -slideSign * (it / 3) } + fadeOut(tween(180)))
                                } else {
                                    (slideInHorizontally(tween(260)) { -slideSign * (it / 2) } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(260)) { slideSign * (it / 3) } + fadeOut(tween(180)))
                                }
                            },
                            label = "OnboardingStep"
                        ) { currentStep ->
                            when (currentStep) {
                                0 -> WelcomeStep(
                                    onStart = { step = 1 }
                                )
                                1 -> SecurityPrimerStep(
                                    onContinue = { step = 2 }
                                )
                                2 -> IdentityRelayStep(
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
                                    onOpenImportRelay = onOpenImportRelay,
                                    onOpenRelayWizard = { showRelayWizard = true },
                                    onContinue = {
                                        if (ephemeralMode) {
                                            onCompleteOnboarding(alias, relayUrl, null, true)
                                        } else {
                                            pinFirst = null
                                            pinInput = ""
                                            pinMismatchError = false
                                            pinSubmitted = false
                                            step = 3
                                        }
                                    }
                                )
                                else -> PinSetupStep(
                                    firstPin = pinFirst,
                                    currentInput = pinInput,
                                    isMismatchError = pinMismatchError,
                                    errorCount = pinErrorCount,
                                    isSubmitted = pinSubmitted,
                                    onStateChange = { nextFirst, nextInput, nextErr, nextErrCount, nextSub ->
                                        pinFirst = nextFirst
                                        pinInput = nextInput
                                        pinMismatchError = nextErr
                                        pinErrorCount = nextErrCount
                                        pinSubmitted = nextSub
                                    },
                                    onPinConfirmed = { pin -> onCompleteOnboarding(alias, relayUrl, pin, ephemeralMode) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportRelayDialog) {
        ImportRelayDialog(
            pendingConfig = pendingRelayImport,
            probeState = relayProbeState,
            artiState = artiState,
            showSaveAsBackup = relayUrl.isNotBlank(),
            onRelayParsed = onStageRelayImport,
            onClearStaged = onClearStagedRelay,
            onProbeRelay = onProbeRelay,
            onConfirmImport = { config, asBackup ->
                if (!asBackup) {
                    relayUrl = config.primaryUrl
                    if (step < 2) step = 2
                }
                onConfirmRelayImport(config, asBackup)
            },
            onDismiss = onDismissImportRelay
        )
    }

    if (showRelayWizard) {
        RelaySetupWizardSheet(
            onOpenImportRelay = {
                showRelayWizard = false
                onOpenImportRelay()
            },
            onChooseOfflineOnly = {
                showRelayWizard = false
                relayUrl = ""
                onResetRelayTest()
            },
            onDismiss = { showRelayWizard = false }
        )
    }
}

@Composable
private fun KeygenSpinnerDetails() {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(modifier = Modifier.height(22.dp))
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
