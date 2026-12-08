package com.ghostkey.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.audio.PlaybackState
import com.ghostkey.app.data.ChatMessage
import com.ghostkey.app.data.MessageContent
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.util.GhostKeyUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Telegram-inspired waveform voice note bubble with LTR-locked scrubber bar,
 * horizontal drag-to-scrub + tap-to-seek, haptic ticks, and tabular timer.
 */
@Composable
fun AudioBubble(
    message: ChatMessage,
    playbackState: PlaybackState,
    isOutgoing: Boolean,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val buttonInteraction = remember { MutableInteractionSource() }
    val isThisActive = playbackState.activeMessageId == message.id
    val isThisPlaying = isThisActive && playbackState.isPlaying
    val currentWavePhase = if (isThisPlaying) {
        val infinite = rememberInfiniteTransition(label = "AudioWave")
        val phase by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
            label = "AudioWavePhase"
        )
        phase
    } else {
        0f
    }

    val noteContent = message.content as? MessageContent.AudioNote
    val noteDurationMs = noteContent?.durationMs ?: 0L
    val currentMs = if (isThisActive) playbackState.currentPositionMs else 0L
    val totalMs = if (isThisActive && playbackState.durationMs > 0) playbackState.durationMs else noteDurationMs
    val progress = if (isThisActive) playbackState.progress.coerceIn(0f, 1f) else 0f

    val fgColor = if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText
    val activeAccent = palette.accent
    val subColor = if (isOutgoing) palette.bubbleOutgoingSubtext else palette.bubbleIncomingSubtext
    val inactiveBarColor = fgColor.copy(alpha = 0.25f)

    val bars = remember(message.id, noteContent?.audioBytes?.size) {
        val bytes = noteContent?.audioBytes
        List(30) { idx ->
            val raw = if (bytes != null && bytes.isNotEmpty()) {
                val sampleIdx = (idx * bytes.size / 30).coerceIn(0, bytes.lastIndex)
                abs(bytes[sampleIdx].toInt()) % 100
            } else {
                abs((message.id.hashCode() * (idx + 7)) % 100)
            }
            0.22f + (raw / 100f) * 0.78f
        }
    }

    var lastScrubBucket by remember(message.id) { mutableIntStateOf(-1) }

    val parentLayoutDirection = LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .widthIn(min = 216.dp, max = 264.dp)
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    haptics.tap()
                    onPlayPause()
                },
                interactionSource = buttonInteraction,
                modifier = Modifier
                    .size(48.dp)
                    .pressBounce(buttonInteraction, pressedScale = 0.88f)
                    .clip(CircleShape)
                    .background(if (isOutgoing) fgColor else activeAccent)
            ) {
                AnimatedContent(
                    targetState = isThisPlaying,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.6f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(120))) togetherWith
                            (scaleOut(targetScale = 0.6f) + fadeOut(tween(100)))
                    },
                    label = "AudioPlayPauseIcon"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) AppIcons.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playing) strings.mediaViewerPause else strings.mediaViewerPlay,
                        tint = if (isOutgoing) palette.bubbleOutgoing else palette.accentText,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .pointerInput(message.id) {
                            detectTapGestures { offset ->
                                if (size.width > 0) {
                                    haptics.scrubTick()
                                    onSeek((offset.x / size.width).coerceIn(0f, 1f))
                                }
                            }
                        }
                        .pointerInput(message.id) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    if (size.width > 0) {
                                        val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                        lastScrubBucket = (frac * 15).toInt()
                                        haptics.scrubTick()
                                        onSeek(frac)
                                    }
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    if (size.width > 0) {
                                        val frac = (change.position.x / size.width).coerceIn(0f, 1f)
                                        val bucket = (frac * 15).toInt()
                                        if (bucket != lastScrubBucket) {
                                            lastScrubBucket = bucket
                                            haptics.scrubTick()
                                        }
                                        onSeek(frac)
                                    }
                                }
                            )
                        }
                ) {
                    val count = bars.size
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.56f).coerceAtLeast(2.dp.toPx())
                    val activeCount = (progress * count).toInt()
                    val playedBarColor = if (isOutgoing) fgColor else activeAccent
                    bars.forEachIndexed { idx, amp ->
                        val liveBoost = if (isThisPlaying && idx <= activeCount + 2) {
                            0.86f + 0.16f * sin(currentWavePhase + idx * 0.65f)
                        } else 1f
                        val barHeight = (size.height * amp * liveBoost).coerceIn(4.dp.toPx(), size.height)
                        val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val y = (size.height - barHeight) / 2f
                        drawRoundRect(
                            color = if (idx <= activeCount && isThisActive) playedBarColor else inactiveBarColor,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                CompositionLocalProvider(LocalLayoutDirection provides parentLayoutDirection) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = GhostKeyUtils.formatDurationMmSs(if (isThisActive) currentMs else 0L),
                            color = subColor,
                            style = TabularMonoStyle.copy(fontSize = 10.sp)
                        )
                        Text(
                            text = "${strings.voiceNoteLabel} · ${GhostKeyUtils.formatDurationMmSs(totalMs)}",
                            color = subColor,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}
