package com.ghostkey.app.ui.screens.chats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.strings.AppStrings
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.util.GhostKeyUtils
import kotlin.math.abs
import kotlin.math.sin

@Composable
internal fun ChatComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    isRecordingAudio: Boolean,
    recordElapsedMs: Long,
    onAttachClick: () -> Unit,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit,
    onScheduleClick: () -> Unit = {},
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val view = androidx.compose.ui.platform.LocalView.current
    var pendingMicStart by remember { mutableStateOf(false) }
    LaunchedEffect(isRecordingAudio) {
        if (isRecordingAudio) pendingMicStart = false
    }
    val attachInteraction = remember { MutableInteractionSource() }
    val sendMicInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.frostedBar)
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        AnimatedContent(
            targetState = isRecordingAudio,
            transitionSpec = {
                (fadeIn(tween(200)) + scaleIn(initialScale = 0.95f, animationSpec = GhostSprings.Snappy)) togetherWith
                    (fadeOut(tween(140)) + scaleOut(targetScale = 0.95f))
            },
            label = "ComposerRecordSwap"
        ) { recording ->
            if (recording) {
                RecordingBarContent(
                    recordElapsedMs = recordElapsedMs,
                    onCancelRecording = onCancelRecording,
                    onStopRecording = onStopRecording
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onAttachClick()
                        },
                        interactionSource = attachInteraction,
                        modifier = Modifier
                            .size(48.dp)
                            .pressBounce(attachInteraction, pressedScale = 0.88f)
                    ) {
                        Icon(AppIcons.AttachFile, contentDescription = strings.attachmentTitle, tint = palette.textSecondary)
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = palette.surface,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .border(0.75.dp, palette.divider.copy(alpha = 0.75f), RoundedCornerShape(24.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = inputText,
                                onValueChange = onInputChange,
                                textStyle = TextStyle(
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                    textDirection = TextDirection.Content
                                ),
                                cursorBrush = SolidColor(palette.accent),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    autoCorrect = false
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (inputText.isEmpty()) {
                                            Text(
                                                text = strings.messageInputPlaceholder,
                                                color = palette.textTertiary,
                                                fontSize = 14.5.sp,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    val isTextEmpty = inputText.isBlank()
                    if (!isTextEmpty) {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onScheduleClick()
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceVariant)
                        ) {
                            Icon(
                                imageVector = AppIcons.Hourglass,
                                contentDescription = strings.scheduleMessageTitle,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    val actionBg by animateColorAsState(
                        targetValue = if (isTextEmpty) {
                            if (palette.isDark) palette.surfaceVariant else palette.accentSoft
                        } else palette.accent,
                        animationSpec = tween(200),
                        label = "SendMicBg"
                    )
                    IconButton(
                        onClick = {
                            if (isTextEmpty) {
                                if (!pendingMicStart) {
                                    pendingMicStart = true
                                    haptics.recordStart()
                                    // Wait 110ms so the 38ms start cue finishes before opening the mic
                                    view.postDelayed({
                                        pendingMicStart = false
                                        onMicClick()
                                    }, 110L)
                                }
                            } else {
                                haptics.messageSent()
                                onSendClick()
                            }
                        },
                        interactionSource = sendMicInteraction,
                        modifier = Modifier
                            .size(48.dp)
                            .pressBounce(sendMicInteraction, pressedScale = 0.88f)
                            .clip(CircleShape)
                            .background(actionBg)
                    ) {
                        AnimatedContent(
                            targetState = isTextEmpty,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.55f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(150))) togetherWith
                                    (scaleOut(targetScale = 0.55f) + fadeOut(tween(120)))
                            },
                            label = "SendMicIcon"
                        ) { empty ->
                            Icon(
                                imageVector = if (empty) AppIcons.Mic else Icons.AutoMirrored.Filled.Send,
                                contentDescription = if (empty) strings.attachmentVoice else strings.attachmentSend,
                                tint = if (empty) palette.textPrimary else palette.accentText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingBarContent(
    recordElapsedMs: Long,
    onCancelRecording: () -> Unit,
    onStopRecording: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val infinite = rememberInfiniteTransition(label = "RecordingPulse")
    val recDotScaleState = infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "VoiceRecordDot"
    )
    val recWavePhaseState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "VoiceWavePhase"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(palette.surface)
            .border(0.75.dp, palette.error.copy(alpha = 0.4f), RoundedCornerShape(26.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .graphicsLayer {
                    val s = recDotScaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(palette.error)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = GhostKeyUtils.formatDurationMmSs(recordElapsedMs),
            color = palette.textPrimary,
            style = TabularMonoStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Canvas(
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 48.dp)
                .height(22.dp)
        ) {
            val phase = recWavePhaseState.value
            val bars = 14
            val slotW = size.width / bars
            val barW = (slotW * 0.5f).coerceAtLeast(2.dp.toPx())
            for (i in 0 until bars) {
                val amp = 0.3f + 0.65f * abs(sin(phase + i * 0.7f))
                val h = size.height * amp
                drawRoundRect(
                    color = palette.accent.copy(alpha = 0.65f),
                    topLeft = Offset(i * slotW, (size.height - h) / 2f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }
        TextButton(onClick = {
            haptics.recordCancel()
            onCancelRecording()
        }) {
            Text(strings.cancelBtn, color = palette.error, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        IconButton(
            onClick = {
                haptics.recordSend()
                onStopRecording()
            },
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(palette.accent)
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Send,
                contentDescription = strings.attachmentSend,
                tint = palette.accentText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun DisappearingTimerSheet(
    currentTtl: Long?,
    onSelect: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val options = remember(strings) {
        listOf(
            null to strings.timerOff,
            30L to "30${strings.unitSecondsShort}",
            300L to "5${strings.unitMinutesShort}",
            3600L to "1${strings.unitHoursShort}",
            86400L to "24${strings.unitHoursShort}",
            604800L to "7${strings.unitDaysShort}"
        )
    }
    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.timerTitle,
        headerIcon = AppIcons.Hourglass,
        headerIconTint = palette.accent
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (sec, label) ->
                val selected = currentTtl == sec
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) palette.accentSoft else Color.Transparent)
                        .clickable {
                            haptics.tick()
                            onSelect(sec)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        color = if (selected) palette.accent else palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

internal fun formatShortTtl(seconds: Long, strings: AppStrings): String = when {
    seconds >= 86400 -> "${seconds / 86400}${strings.unitDaysShort}"
    seconds >= 3600 -> "${seconds / 3600}${strings.unitHoursShort}"
    seconds >= 60 -> "${seconds / 60}${strings.unitMinutesShort}"
    else -> "${seconds}${strings.unitSecondsShort}"
}
