package com.ghostkey.app.ui.screens.chats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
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
import com.ghostkey.app.util.DetectedScheduleSuggestion
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.ScheduleTimeParser
import kotlin.math.abs
import kotlin.math.sin

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    isRecordingAudio: Boolean,
    recordElapsedMs: Long,
    isRecordingPaused: Boolean = false,
    onAttachClick: () -> Unit,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit,
    onScheduleClick: () -> Unit = {},
    detectedSchedule: DetectedScheduleSuggestion? = null,
    onAcceptDetectedSchedule: (Long) -> Unit = {},
    onDismissDetectedSchedule: () -> Unit = {},
    showScheduleHint: Boolean = false,
    onDismissScheduleHint: () -> Unit = {},
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onPauseRecording: () -> Unit = {},
    onResumeRecording: () -> Unit = {}
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isRtl = GhostTheme.isRtl
    val haptics = rememberGhostHaptics()
    val view = androidx.compose.ui.platform.LocalView.current
    var pendingMicStart by remember { mutableStateOf(false) }

    // Keep the display awake for the duration of the capture, the same way video playback does,
    // so a screen timeout cannot interrupt a voice note.
    DisposableEffect(isRecordingAudio) {
        view.keepScreenOn = isRecordingAudio
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(isRecordingAudio) {
        if (isRecordingAudio) pendingMicStart = false
    }
    val attachInteraction = remember { MutableInteractionSource() }
    val sendMicInteraction = remember { MutableInteractionSource() }
    val isTextEmpty = inputText.isBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.frostedBar)
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // Smart timestamp detection suggestion chip OR one-time long-press Send coachmark
        if (!isRecordingAudio) {
            AnimatedVisibility(
                visible = detectedSchedule != null && !isTextEmpty,
                enter = fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(130)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                detectedSchedule?.let { suggestion ->
                    val timeLabel = ScheduleTimeParser.formatSuggestionLabel(
                        suggestion = suggestion,
                        isRtl = isRtl,
                        todayLabel = strings.scheduleTodayLabel,
                        tomorrowLabel = strings.scheduleTomorrowLabel
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.accentSoft,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .border(0.75.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                .clickable {
                                    haptics.confirm()
                                    onDismissScheduleHint()
                                    onAcceptDetectedSchedule(suggestion.targetMs)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 11.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Hourglass,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "${strings.scheduleDetectedPrefix} $timeLabel",
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.tick()
                                            onDismissDetectedSchedule()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = strings.closeBtn,
                                        tint = palette.accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showScheduleHint && !isTextEmpty && detectedSchedule == null,
                enter = fadeIn(tween(200)) + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(130)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.surface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .border(0.75.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .clickable {
                                haptics.tick()
                                onDismissScheduleHint()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Hourglass,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = strings.scheduleSendLongPressHint,
                                color = palette.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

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
                    isPaused = isRecordingPaused,
                    onCancelRecording = onCancelRecording,
                    onStopRecording = onStopRecording,
                    onPauseRecording = onPauseRecording,
                    onResumeRecording = onResumeRecording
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

                    val actionBg by animateColorAsState(
                        targetValue = if (isTextEmpty) {
                            if (palette.isDark) palette.surfaceVariant else palette.accent.copy(alpha = 0.18f)
                        } else palette.accent,
                        animationSpec = tween(200),
                        label = "SendMicBg"
                    )
                    val actionDesc = if (isTextEmpty) strings.attachmentVoice else strings.attachmentSend
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .pressBounce(sendMicInteraction, pressedScale = 0.88f)
                            .clip(CircleShape)
                            .background(actionBg)
                            .then(
                                if (isTextEmpty) {
                                    Modifier.border(
                                        0.75.dp,
                                        if (palette.isDark) palette.divider else palette.accent.copy(alpha = 0.35f),
                                        CircleShape
                                    )
                                } else Modifier
                            )
                            .semantics { contentDescription = actionDesc }
                            .combinedClickable(
                                interactionSource = sendMicInteraction,
                                indication = LocalIndication.current,
                                role = Role.Button,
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
                                        onDismissScheduleHint()
                                        haptics.messageSent()
                                        onSendClick()
                                    }
                                },
                                onLongClick = if (!isTextEmpty) {
                                    {
                                        haptics.confirm()
                                        onDismissScheduleHint()
                                        onScheduleClick()
                                    }
                                } else null
                            )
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
                                contentDescription = null,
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
    isPaused: Boolean,
    onCancelRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(palette.surface)
            .border(
                width = 0.75.dp,
                color = if (isPaused) palette.divider else palette.error.copy(alpha = 0.4f),
                shape = RoundedCornerShape(26.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        val s = if (isPaused) 0.8f else recDotScaleState.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(if (isPaused) palette.textSecondary else palette.error)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = GhostKeyUtils.formatDurationMmSs(recordElapsedMs),
                color = if (isPaused) palette.textSecondary else palette.textPrimary,
                style = TabularMonoStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 48.dp)
                    .height(22.dp)
            ) {
                val phase = if (isPaused) 0f else recWavePhaseState.value
                val bars = 14
                val slotW = size.width / bars
                val barW = (slotW * 0.5f).coerceAtLeast(2.dp.toPx())
                for (i in 0 until bars) {
                    val amp = if (isPaused) 0.35f else 0.3f + 0.65f * abs(sin(phase + i * 0.7f))
                    val h = size.height * amp
                    drawRoundRect(
                        color = palette.accent.copy(alpha = if (isPaused) 0.35f else 0.65f),
                        topLeft = Offset(i * slotW, (size.height - h) / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.surfaceElevated)
                    .border(
                        width = 0.75.dp,
                        color = palette.accent.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .clickable {
                        haptics.tap()
                        if (isPaused) onResumeRecording() else onPauseRecording()
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Default.PlayArrow else AppIcons.Pause,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isPaused) strings.resumeRecordingAction else strings.pauseRecordingAction,
                        color = palette.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            IconButton(
                onClick = {
                    haptics.recordCancel()
                    onCancelRecording()
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(palette.error.copy(alpha = 0.16f))
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = strings.cancelBtn,
                    tint = palette.error,
                    modifier = Modifier.size(18.dp)
                )
            }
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
