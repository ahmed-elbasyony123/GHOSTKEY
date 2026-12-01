package com.ghostkey.app.ui.components

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.audio.PlaybackState
import com.ghostkey.app.crypto.SignatureStatus
import com.ghostkey.app.data.ChatMessage
import com.ghostkey.app.data.DeliveryState
import com.ghostkey.app.data.MessageContent
import com.ghostkey.app.data.PollResult
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.MemoryMediaDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Minimal chat bubble: black/white outgoing, light gray incoming, with embedded reply quote support.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: ChatMessage,
    replyTargetMessage: ChatMessage? = null,
    playbackState: PlaybackState = PlaybackState(),
    nowMs: Long = System.currentTimeMillis(),
    onManualDecrypt: () -> Unit,
    onAudioPlayPause: (ChatMessage) -> Unit = {},
    onAudioSeek: (ChatMessage, Float) -> Unit = { _, _ -> },
    onReplyToMessage: (ChatMessage) -> Unit = {},
    onAcceptIntroduction: (alias: String, dropId: String, armoredKey: String, safetyCode: String?) -> Unit = { _, _, _, _ -> },
    pollResult: PollResult = PollResult(emptyMap(), 0),
    votedOptionId: String? = null,
    onPollVote: (pollId: String, optionId: String) -> Unit = { _, _ -> },
    onOpenImage: (bytes: ByteArray, title: String) -> Unit = { _, _ -> },
    onOpenVideo: (bytes: ByteArray, title: String) -> Unit = { _, _ -> }
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isOut = message.isOutgoing
    val align = if (isOut) Alignment.End else Alignment.Start
    val bubbleBg = if (isOut) palette.bubbleOutgoing else palette.bubbleIncoming
    val textColor = if (isOut) palette.bubbleOutgoingText else palette.bubbleIncomingText
    val subColor = if (isOut) palette.bubbleOutgoingSubtext else palette.bubbleIncomingSubtext

    val maxPullPx = with(density) { 78.dp.toPx() }
    val triggerPx = with(density) { 44.dp.toPx() }
    val dragOffset = remember(message.id) { Animatable(0f) }
    var triggeredSwipeHaptic by remember(message.id) { mutableStateOf(false) }

    val enterProgress = remember(message.id) { Animatable(0f) }
    LaunchedEffect(message.id) {
        enterProgress.animateTo(1f, tween(190, easing = FastOutSlowInEasing))
    }

    val swipeProgress = (abs(dragOffset.value) / triggerPx).coerceIn(0f, 1f)
    val isMediaBubble = message.content is MessageContent.ImageMedia ||
        (message.content is MessageContent.FileMedia && message.content.mimeType.startsWith("video/", ignoreCase = true))
    val hasHeaderAbove = (!isOut && (message.isGroup || !message.senderAlias.isNullOrBlank())) || replyTargetMessage != null
    val isPureMedia = isMediaBubble && !hasHeaderAbove

    val bubbleShape = if (isOut) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .graphicsLayer {
                val p = enterProgress.value
                alpha = p
                val s = 0.96f + p * 0.04f
                scaleX = s
                scaleY = s
                translationY = (1f - p) * 10.dp.toPx()
            }
            .draggable(
                orientation = Orientation.Horizontal,
                enabled = message.isDecrypted,
                state = rememberDraggableState { delta ->
                    val current = dragOffset.value
                    val resistance = if (abs(current) >= triggerPx) 0.32f else 1.0f
                    val candidate = (current + delta * resistance).coerceIn(-maxPullPx, maxPullPx)
                    if (!triggeredSwipeHaptic && abs(candidate) >= triggerPx) {
                        triggeredSwipeHaptic = true
                        haptics.confirm()
                    } else if (triggeredSwipeHaptic && abs(candidate) < triggerPx * 0.85f) {
                        triggeredSwipeHaptic = false
                    }
                    scope.launch { dragOffset.snapTo(candidate) }
                },
                onDragStopped = {
                    val fireReply = abs(dragOffset.value) >= triggerPx
                    triggeredSwipeHaptic = false
                    scope.launch {
                        if (fireReply && message.isDecrypted) {
                            onReplyToMessage(message)
                        }
                        dragOffset.animateTo(0f, GhostSprings.Bouncy)
                    }
                }
            )
    ) {
        if (swipeProgress > 0.05f) {
            Box(
                modifier = Modifier
                    .align(if (dragOffset.value >= 0f) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 4.dp)
                    .size(30.dp)
                    .graphicsLayer {
                        alpha = swipeProgress
                        val iconScale = 0.65f + swipeProgress * 0.35f
                        scaleX = iconScale
                        scaleY = iconScale
                    }
                    .clip(CircleShape)
                    .background(palette.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ExtraIcons.Reply,
                    contentDescription = "Reply",
                    tint = if (swipeProgress >= 1f) palette.accent else palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) },
            horizontalAlignment = align
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = if (isPureMedia) 190.dp else 84.dp, max = 288.dp)
                    .animateContentSize(animationSpec = GhostSprings.gentle())
                    .clip(bubbleShape)
                    .background(bubbleBg)
                    .combinedClickable(
                        onClick = {
                            if (!message.isDecrypted) {
                                haptics.tap()
                                onManualDecrypt()
                            }
                        },
                        onLongClick = {
                            if (message.isDecrypted) {
                                haptics.heavy()
                                onReplyToMessage(message)
                            }
                        }
                    )
                    .padding(
                        horizontal = if (isPureMedia) 3.dp else 12.dp,
                        vertical = if (isPureMedia) 3.dp else 8.dp
                    )
            ) {
            Column {
                if (!isOut && (message.isGroup || !message.senderAlias.isNullOrBlank())) {
                    val displayName = message.senderAlias ?: message.signerFingerprint?.take(8) ?: "Member"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Text(
                            text = displayName,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = palette.accent
                        )
                        if (message.isUnverifiedRequest) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = GhostTheme.strings.unverifiedRequestBadge,
                                fontSize = 9.sp,
                                color = palette.error,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (message.signatureStatus == SignatureStatus.VERIFIED) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                AppIcons.VerifiedUser,
                                contentDescription = null,
                                tint = palette.connected,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                if (replyTargetMessage != null) {
                    ReplyQuotePreview(
                        target = replyTargetMessage,
                        isOutgoing = isOut
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                when (val content = message.content) {
                    is MessageContent.AudioNote -> {
                        AudioBubble(
                            message = message,
                            playbackState = playbackState,
                            isOutgoing = isOut,
                            onPlayPause = { onAudioPlayPause(message) },
                            onSeek = { fraction -> onAudioSeek(message, fraction) }
                        )
                    }
                    is MessageContent.ImageMedia -> {
                        val imageMeta = remember(message.id, content.imageBytes.size) {
                            decodeImageMeta(content.imageBytes)
                        }
                        if (imageMeta != null) {
                            val imgInteraction = remember { MutableInteractionSource() }
                            val mediaShape = if (isPureMedia) {
                                if (isOut) RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 5.dp)
                                else RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 5.dp, bottomEnd = 18.dp)
                            } else RoundedCornerShape(12.dp)
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 190.dp, max = 276.dp)
                                    .aspectRatio(imageMeta.aspectRatio)
                                    .pressBounce(imgInteraction, pressedScale = 0.97f)
                                    .clip(mediaShape)
                                    .clickable(interactionSource = imgInteraction, indication = null) {
                                        haptics.tap()
                                        onOpenImage(content.imageBytes, content.filename)
                                    }
                            ) {
                                Image(
                                    bitmap = imageMeta.bitmap,
                                    contentDescription = content.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isPureMedia) {
                                    FloatingMediaTimestampPill(
                                        message = message,
                                        nowMs = nowMs,
                                        isOut = isOut,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                    )
                                }
                            }
                        } else {
                            FileAttachmentChip(content.filename, content.mimeType, isOut)
                        }
                    }
                    is MessageContent.FileMedia -> {
                        if (content.mimeType.startsWith("video/", ignoreCase = true)) {
                            val mediaShape = if (isPureMedia) {
                                if (isOut) RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 5.dp)
                                else RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 5.dp, bottomEnd = 18.dp)
                            } else RoundedCornerShape(12.dp)
                            VideoAttachmentCard(
                                bytes = content.dataBytes,
                                filename = content.filename,
                                isOutgoing = isOut,
                                shape = mediaShape,
                                showFloatingTimestamp = isPureMedia,
                                message = message,
                                nowMs = nowMs,
                                enabled = content.dataBytes != null,
                                onClick = {
                                    content.dataBytes?.let { onOpenVideo(it, content.filename) }
                                }
                            )
                        } else {
                            FileAttachmentChip(content.filename, content.mimeType, isOut)
                        }
                    }
                    is MessageContent.Poll -> {
                        PollBubble(
                            question = content.question,
                            options = content.options,
                            result = pollResult,
                            votedOptionId = votedOptionId,
                            isOutgoing = isOut,
                            onVote = { optionId -> onPollVote(message.id, optionId) }
                        )
                    }
                    is MessageContent.PollVote -> Unit
                    is MessageContent.ContactIntro -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(textColor.copy(alpha = 0.08f))
                                .padding(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    AppIcons.Handshake,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.contactIntroTitle,
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = content.alias,
                                color = textColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (content.dropId.isNotBlank()) {
                                Text(
                                    text = "ID: ${content.dropId.take(12)}...",
                                    color = subColor,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            if (!content.safetyCode.isNullOrBlank()) {
                                Text(
                                    text = "SAS: ${content.safetyCode}",
                                    color = palette.connected,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (!isOut && content.armoredKey.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        onAcceptIntroduction(content.alias, content.dropId, content.armoredKey, content.safetyCode)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.accentText
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(vertical = 6.dp, horizontal = 12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.addIntroducedContact, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    MessageContent.Encrypted -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = strings.encryptedPlaceholderTitle,
                                    color = textColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = strings.encryptedPlaceholderSubtitle,
                                    color = subColor,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = message.previewText(""),
                            color = textColor,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            style = TextStyle(textDirection = TextDirection.Content)
                        )
                    }
                }

                if (!isPureMedia) {
                    Spacer(modifier = Modifier.height(4.dp))
                    MessageTimestampRow(
                        message = message,
                        nowMs = nowMs,
                        isOut = isOut,
                        textColor = subColor,
                        accentColor = palette.accent,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun ReplyQuotePreview(
    target: ChatMessage,
    isOutgoing: Boolean
) {
    val palette = GhostTheme.colors
    val textColor = if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText
    val subColor = if (isOutgoing) palette.bubbleOutgoingSubtext else palette.bubbleIncomingSubtext
    val senderLabel = if (target.isOutgoing) "You" else (target.senderAlias ?: "Peer")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(textColor.copy(alpha = 0.08f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.accent)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = senderLabel,
                color = palette.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = target.previewText("Message"),
                color = subColor,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DeliveryStateIcon(state: DeliveryState, tint: androidx.compose.ui.graphics.Color) {
    val palette = GhostTheme.colors
    when (state) {
        DeliveryState.FAILED -> Icon(Icons.Default.Warning, contentDescription = null, tint = palette.error, modifier = Modifier.size(13.dp))
        DeliveryState.QUEUED -> Icon(AppIcons.Hourglass, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
        DeliveryState.DELIVERED_LAN,
        DeliveryState.RELAYED_BLE_MESH -> Icon(ExtraIcons.DoneAll, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
        DeliveryState.SENT_RELAY,
        DeliveryState.NONE -> Icon(Icons.Default.Done, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
    }
}

@Composable
private fun PollBubble(
    question: String,
    options: List<MessageContent.PollOption>,
    result: PollResult,
    votedOptionId: String?,
    isOutgoing: Boolean,
    onVote: (String) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val hasVoted = votedOptionId != null
    val showResults = hasVoted || result.totalVotes > 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.PollChart, contentDescription = null, tint = palette.accent, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                question,
                color = if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        options.forEach { option ->
            val count = result.countsByOption[option.id] ?: 0
            val fraction = if (result.totalVotes == 0) 0f else count.toFloat() / result.totalVotes
            val animatedFraction by animateFloatAsState(
                targetValue = if (showResults) fraction.coerceIn(0f, 1f) else 0f,
                animationSpec = GhostSprings.Snappy,
                label = "PollFraction"
            )
            val percent = (fraction * 100f).roundToInt()
            val isMyChoice = votedOptionId == option.id
            val textColor = if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isMyChoice) palette.accent.copy(alpha = 0.14f)
                        else textColor.copy(alpha = 0.06f)
                    )
                    .clickable(enabled = !hasVoted) {
                        haptics.confirm()
                        onVote(option.id)
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (isMyChoice) palette.accent else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (isMyChoice) palette.accent else palette.textTertiary,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isMyChoice,
                            enter = scaleIn(initialScale = 0.3f, animationSpec = GhostSprings.Bouncy) + fadeIn(),
                            exit = scaleOut() + fadeOut()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = palette.accentText,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        option.text,
                        color = textColor,
                        fontSize = 13.sp,
                        fontWeight = if (isMyChoice) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                    if (showResults) {
                        Text(
                            text = "$percent% ($count)",
                            color = if (isMyChoice) palette.accent else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isMyChoice) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
                if (showResults) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(textColor.copy(alpha = 0.12f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedFraction)
                                .fillMaxHeight()
                                .background(palette.accent)
                        )
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
        }
        Text(
            text = if (hasVoted) {
                "${strings.pollVoted} · ${result.totalVotes} ${strings.pollVoteCount}"
            } else if (showResults) {
                "${result.totalVotes} ${strings.pollVoteCount}"
            } else {
                strings.pollSelectPrompt
            },
            color = palette.textSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
        Text(
            strings.pollPrivacyNote,
            color = palette.textSecondary,
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

private data class ImageBubbleMeta(val bitmap: ImageBitmap, val aspectRatio: Float)

private data class VideoBubbleMeta(
    val thumbnail: Bitmap?,
    val aspectRatio: Float,
    val durationMs: Long
)

private fun decodeImageMeta(bytes: ByteArray): ImageBubbleMeta? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val aspect = (bounds.outWidth.toFloat() / bounds.outHeight.toFloat()).coerceIn(0.68f, 1.85f)
    val opts = BitmapFactory.Options().apply {
        inSampleSize = GhostKeyUtils.calculateInSampleSize(bounds.outWidth, bounds.outHeight, 1024)
    }
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
        ?: return@runCatching null
    ImageBubbleMeta(bmp, aspect)
}.getOrNull()

@Composable
private fun FloatingMediaTimestampPill(
    message: ChatMessage,
    nowMs: Long,
    isOut: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.50f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        MessageTimestampRow(
            message = message,
            nowMs = nowMs,
            isOut = isOut,
            textColor = Color.White,
            accentColor = Color.White
        )
    }
}

@Composable
private fun MessageTimestampRow(
    message: ChatMessage,
    nowMs: Long,
    isOut: Boolean,
    textColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (message.expiresAt != null) {
            val rem = message.remainingSeconds(nowMs)
            val remText = rem?.let {
                when {
                    it >= 3600 -> "${it / 3600}h"
                    it >= 60 -> "${it / 60}m"
                    else -> "${it}s"
                }
            }.orEmpty()
            Icon(
                AppIcons.Hourglass,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(11.dp)
            )
            if (remText.isNotBlank()) {
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = remText,
                    fontSize = 10.sp,
                    color = accentColor,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = GhostKeyUtils.formatClockTime(message.timestamp),
            fontSize = 10.sp,
            color = textColor
        )
        if (isOut) {
            Spacer(modifier = Modifier.width(4.dp))
            DeliveryStateIcon(state = message.deliveryState, tint = textColor)
        }
    }
}

@Composable
private fun VideoAttachmentCard(
    bytes: ByteArray?,
    filename: String,
    isOutgoing: Boolean,
    shape: RoundedCornerShape,
    showFloatingTimestamp: Boolean,
    message: ChatMessage,
    nowMs: Long,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val textColor = if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText
    val haptics = rememberGhostHaptics()
    val videoInteraction = remember { MutableInteractionSource() }
    var meta by remember(bytes) { mutableStateOf(VideoBubbleMeta(null, 16f / 10f, 0L)) }

    LaunchedEffect(bytes) {
        if (bytes != null) {
            meta = withContext(Dispatchers.IO) { decodeVideoMeta(bytes) }
        }
    }

    Box(
        modifier = Modifier
            .widthIn(min = 190.dp, max = 276.dp)
            .aspectRatio(meta.aspectRatio)
            .pressBounce(videoInteraction, pressedScale = 0.97f)
            .clip(shape)
            .clickable(enabled = enabled, interactionSource = videoInteraction, indication = null) {
                haptics.tap()
                onClick()
            }
            .background(Color.Black)
    ) {
        val currentThumbnail = meta.thumbnail
        if (currentThumbnail != null) {
            Image(
                bitmap = currentThumbnail.asImageBitmap(),
                contentDescription = filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(textColor.copy(alpha = 0.08f))
            )
        }

        if (meta.durationMs > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.Black.copy(alpha = 0.50f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = GhostKeyUtils.formatDurationMmSs(meta.durationMs),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(48.dp)
                .background(Color.Black.copy(alpha = 0.52f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }

        if (showFloatingTimestamp) {
            FloatingMediaTimestampPill(
                message = message,
                nowMs = nowMs,
                isOut = isOutgoing,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
            )
        }
    }
}

private fun decodeVideoMeta(bytes: ByteArray): VideoBubbleMeta {
    val source = MemoryMediaDataSource(bytes)
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(source)
        val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.takeIf { it > 0 } ?: 640
        val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.takeIf { it > 0 } ?: 400
        val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val sourceW = if (rot == 90 || rot == 270) rawH else rawW
        val sourceH = if (rot == 90 || rot == 270) rawW else rawH
        val aspect = (sourceW.toFloat() / sourceH.toFloat()).coerceIn(0.68f, 1.85f)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val thumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val scale = minOf(1f, 720f / sourceW, 720f / sourceH)
            val targetW = (sourceW * scale).toInt().coerceAtLeast(1)
            val targetH = (sourceH * scale).toInt().coerceAtLeast(1)
            retriever.getScaledFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetW, targetH)
                ?: retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetW, targetH)
        } else {
            retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }
        VideoBubbleMeta(thumb, aspect, durationMs)
    } catch (_: Exception) {
        VideoBubbleMeta(null, 16f / 10f, 0L)
    } finally {
        retriever.release()
        source.close()
    }
}

@Composable
private fun FileAttachmentChip(filename: String, mimeType: String, isOutgoing: Boolean) {
    val palette = GhostTheme.colors
    val textColor = if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText
    val subColor = if (isOutgoing) palette.bubbleOutgoingSubtext else palette.bubbleIncomingSubtext
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(textColor.copy(alpha = 0.08f))
            .padding(10.dp)
    ) {
        Icon(AppIcons.AttachFile, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = filename.ifEmpty { "Attachment" },
                color = textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mimeType.ifEmpty { "application/octet-stream" },
                color = subColor,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
