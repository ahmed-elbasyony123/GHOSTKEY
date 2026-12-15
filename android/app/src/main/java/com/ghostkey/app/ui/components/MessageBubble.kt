package com.ghostkey.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.os.Build
import java.io.ByteArrayInputStream
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.audio.PlaybackState
import com.ghostkey.app.crypto.SignatureStatus
import com.ghostkey.app.data.ChatMessage
import com.ghostkey.app.data.DeliveryState
import com.ghostkey.app.data.MessageContent
import com.ghostkey.app.data.PollResult
import com.ghostkey.app.data.ReactionGroup
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostBitmapCache
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.ghostShimmer
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.MemoryMediaDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

enum class BubblePosition {
    SINGLE,
    FIRST,
    MIDDLE,
    LAST
}

/**
 * Telegram-grade grouped chat bubble with curved vector tails, async LruCache media decoding,
 * shimmer placeholders, directional swipe-to-reply with detent haptic, reply-jump, and context menu hook.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: ChatMessage,
    position: BubblePosition = BubblePosition.SINGLE,
    replyTargetMessage: ChatMessage? = null,
    playbackState: PlaybackState = PlaybackState(),
    nowMs: Long = System.currentTimeMillis(),
    isHighlighted: Boolean = false,
    isInteractive: Boolean = true,
    animateEntrance: Boolean = false,
    onManualDecrypt: () -> Unit,
    onAudioPlayPause: (ChatMessage) -> Unit = {},
    onAudioSeek: (ChatMessage, Float) -> Unit = { _, _ -> },
    onReplyToMessage: (ChatMessage) -> Unit = {},
    onLongPressMenu: (ChatMessage) -> Unit = {},
    onJumpToMessage: (String) -> Unit = {},
    onFileClick: (ChatMessage) -> Unit = {},
    onAcceptIntroduction: (alias: String, dropId: String, armoredKey: String, safetyCode: String?) -> Unit = { _, _, _, _ -> },
    pollResult: PollResult = PollResult(emptyMap(), 0),
    votedOptionId: String? = null,
    onPollVote: (pollId: String, optionId: String) -> Unit = { _, _ -> },
    reactions: List<ReactionGroup> = emptyList(),
    onToggleReaction: (String) -> Unit = {},
    onOpenImage: (bytes: ByteArray, title: String) -> Unit = { _, _ -> },
    onOpenVideo: (bytes: ByteArray, title: String) -> Unit = { _, _ -> }
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isOut = message.isOutgoing
    val align = if (isOut) Alignment.End else Alignment.Start
    val baseBubbleBg = if (isOut) palette.bubbleOutgoing else palette.bubbleIncoming
    val bubbleBg by animateColorAsState(
        targetValue = if (isHighlighted) palette.accent.copy(alpha = if (isOut) 0.42f else 0.24f) else baseBubbleBg,
        animationSpec = tween(260),
        label = "BubbleHighlightFlash"
    )
    val textColor = if (isOut) palette.bubbleOutgoingText else palette.bubbleIncomingText
    val subColor = when {
        isOut -> palette.bubbleOutgoingSubtext
        palette.isDark -> palette.bubbleIncomingText.copy(alpha = 0.72f)
        else -> palette.bubbleIncomingSubtext
    }

    val isMediaBubble = message.content is MessageContent.ImageMedia ||
        (message.content is MessageContent.FileMedia && message.content.mimeType.startsWith("video/", ignoreCase = true))
    val showSenderHeader = !isOut && message.isGroup && !message.senderAlias.isNullOrBlank() &&
        (position == BubblePosition.SINGLE || position == BubblePosition.FIRST)
    val hasHeaderAbove = showSenderHeader || replyTargetMessage != null
    val isPureMedia = isMediaBubble && !hasHeaderAbove
    val hasTail = position == BubblePosition.SINGLE || position == BubblePosition.LAST

    val bubbleShape = remember(isOut, position) {
        groupedBubbleShape(isOutgoing = isOut, position = position)
    }
    val topGap = if (position == BubblePosition.SINGLE || position == BubblePosition.FIRST) 5.dp else 1.5.dp

    SwipeToReplyContainer(
        stableKey = message.id,
        isOutgoing = isOut,
        topGap = topGap,
        isInteractive = isInteractive,
        swipeEnabled = isInteractive && message.isDecrypted,
        animateEntrance = animateEntrance,
        onReply = { onReplyToMessage(message) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = align
        ) {
            val tailPaddingEnd = if (hasTail && isOut) 5.dp else 0.dp
            val tailPaddingStart = if (hasTail && !isOut) 5.dp else 0.dp
            Box(
                modifier = Modifier
                    .padding(start = tailPaddingStart, end = tailPaddingEnd)
                    .widthIn(min = if (isPureMedia) 190.dp else 84.dp, max = 290.dp)
                    .animateContentSize(animationSpec = GhostSprings.gentle())
                    .drawBehind {
                        if (hasTail && !isPureMedia) {
                            val drawRightTail = (isOut && !isRtl) || (!isOut && isRtl)
                            val tailW = 7.dp.toPx()
                            val tailH = 11.dp.toPx()
                            val path = Path().apply {
                                if (drawRightTail) {
                                    val x = size.width
                                    val y = size.height
                                    moveTo(x - 6.dp.toPx(), y)
                                    lineTo(x + tailW * 0.72f, y)
                                    cubicTo(
                                        x + tailW * 0.27f,
                                        y,
                                        x + tailW * 0.1f,
                                        y - tailH * 0.57f,
                                        x,
                                        y - tailH
                                    )
                                    close()
                                } else {
                                    val y = size.height
                                    moveTo(6.dp.toPx(), y)
                                    lineTo(-tailW * 0.72f, y)
                                    cubicTo(
                                        -tailW * 0.27f,
                                        y,
                                        -tailW * 0.1f,
                                        y - tailH * 0.57f,
                                        0f,
                                        y - tailH
                                    )
                                    close()
                                }
                            }
                            drawPath(path, color = bubbleBg)
                        }
                    }
                    .clip(bubbleShape)
                    .background(bubbleBg)
                    .then(
                        if (!isOut && !palette.isDark && !isPureMedia) {
                            Modifier.border(0.75.dp, palette.textPrimary.copy(alpha = 0.14f), bubbleShape)
                        } else Modifier
                    )
                    .then(
                        if (isInteractive) {
                            Modifier.combinedClickable(
                                onClick = {
                                    if (!message.isDecrypted) {
                                        haptics.tap()
                                        onManualDecrypt()
                                    }
                                },
                                onLongClick = {
                                    if (message.isDecrypted) {
                                        haptics.heavy()
                                        onLongPressMenu(message)
                                    }
                                }
                            )
                        } else Modifier
                    )
                    .padding(
                        horizontal = if (isPureMedia) 3.dp else 12.dp,
                        vertical = if (isPureMedia) 3.dp else 8.dp
                    )
            ) {
                Column {
                    if (showSenderHeader) {
                        val displayName = message.senderAlias ?: message.signerFingerprint?.take(8) ?: strings.memberLabel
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
                                    text = strings.unverifiedRequestBadge,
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
                            isOutgoing = isOut,
                            onClick = if (isInteractive) {
                                {
                                    haptics.tap()
                                    onJumpToMessage(replyTargetMessage.id)
                                }
                            } else null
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
                            AsyncImageBubbleContent(
                                message = message,
                                content = content,
                                isPureMedia = isPureMedia,
                                isOut = isOut,
                                nowMs = nowMs,
                                isInteractive = isInteractive,
                                onOpenImage = onOpenImage,
                                onLongClick = {
                                    haptics.heavy()
                                    onLongPressMenu(message)
                                }
                            )
                        }
                        is MessageContent.FileMedia -> {
                            if (content.mimeType.startsWith("video/", ignoreCase = true)) {
                                val mediaShape = if (isPureMedia) {
                                    groupedBubbleShape(isOutgoing = isOut, position = position, outerDp = 17f)
                                } else RoundedCornerShape(12.dp)
                                VideoAttachmentCard(
                                    messageId = message.id,
                                    bytes = content.dataBytes,
                                    filename = content.filename,
                                    isOutgoing = isOut,
                                    shape = mediaShape,
                                    showFloatingTimestamp = isPureMedia,
                                    message = message,
                                    nowMs = nowMs,
                                    enabled = isInteractive && content.dataBytes != null,
                                    onClick = {
                                        content.dataBytes?.let { onOpenVideo(it, content.filename) }
                                    },
                                    onLongClick = {
                                        haptics.heavy()
                                        onLongPressMenu(message)
                                    }
                                )
                            } else {
                                FileAttachmentChip(
                                    filename = content.filename,
                                    mimeType = content.mimeType,
                                    sizeBytes = content.sizeBytes,
                                    isOutgoing = isOut,
                                    isProtectedRamOnly = !isOut && !content.allowSave,
                                    onClick = if (isInteractive) {
                                        {
                                            haptics.tap()
                                            onFileClick(message)
                                        }
                                    } else null,
                                    onLongClick = if (isInteractive) {
                                        {
                                            haptics.heavy()
                                            onLongPressMenu(message)
                                        }
                                    } else null
                                )
                            }
                        }
                        is MessageContent.Poll -> {
                            PollBubble(
                                question = content.question,
                                options = content.options,
                                result = pollResult,
                                votedOptionId = votedOptionId,
                                isOutgoing = isOut,
                                onVote = { optionId -> onPollVote(content.pollId.ifBlank { message.id }, optionId) }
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
                                        text = "${strings.dropIdLabel}: ${content.dropId.take(12)}...",
                                        color = subColor,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                if (!content.safetyCode.isNullOrBlank()) {
                                    Text(
                                        text = "${strings.safetyCodeAction}: ${content.safetyCode}",
                                        color = palette.connected,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (!isOut && content.armoredKey.isNotBlank() && isInteractive) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = {
                                            haptics.confirm()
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
                                lineHeight = 21.sp,
                                style = TextStyle(textDirection = TextDirection.Content)
                            )
                        }
                    }

                    if (!isPureMedia) {
                        Spacer(modifier = Modifier.height(3.dp))
                        MessageTimestampRow(
                            message = message,
                            nowMs = nowMs,
                            isOut = isOut,
                            textColor = subColor,
                            accentColor = palette.accent,
                            modifier = Modifier
                                .align(Alignment.End)
                                .heightIn(min = 14.dp)
                        )
                    }
                }
            }
            if (reactions.isNotEmpty()) {
                ReactionChipsRow(
                    reactions = reactions,
                    isOutgoing = isOut,
                    isInteractive = isInteractive,
                    onToggleReaction = onToggleReaction,
                    modifier = Modifier.padding(
                        start = tailPaddingStart,
                        end = tailPaddingEnd,
                        top = 4.dp,
                        bottom = 3.dp
                    )
                )
            }
        }
    }
}

/**
 * Shared horizontal swipe-to-reply + optional entrance animation container for bubbles and albums.
 */
@Composable
private fun SwipeToReplyContainer(
    stableKey: String,
    isOutgoing: Boolean,
    topGap: androidx.compose.ui.unit.Dp,
    isInteractive: Boolean,
    swipeEnabled: Boolean,
    animateEntrance: Boolean,
    onReply: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val maxPullPx = with(density) { 78.dp.toPx() }
    val triggerPx = with(density) { 44.dp.toPx() }
    val dragOffset = remember(stableKey) { Animatable(0f) }
    var triggeredSwipeHaptic by remember(stableKey) { mutableStateOf(false) }

    val enterProgress = remember(stableKey) { Animatable(if (animateEntrance && isInteractive) 0f else 1f) }
    LaunchedEffect(stableKey, isInteractive) {
        if (isInteractive && enterProgress.value < 1f) {
            enterProgress.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
        }
    }

    val showSwipeIndicator by remember(stableKey) {
        derivedStateOf { abs(dragOffset.value) / triggerPx > 0.05f }
    }
    val swipeTriggered by remember(stableKey) {
        derivedStateOf { abs(dragOffset.value) >= triggerPx }
    }
    val pullSign = if (isRtl) 1f else -1f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = topGap, bottom = 1.5.dp)
            .graphicsLayer {
                val p = enterProgress.value
                alpha = p
                val s = 0.96f + p * 0.04f
                scaleX = s
                scaleY = s
                translationY = (1f - p) * 10.dp.toPx()
            }
            .then(
                if (isInteractive) {
                    Modifier.draggable(
                        orientation = Orientation.Horizontal,
                        enabled = swipeEnabled,
                        state = rememberDraggableState { delta ->
                            val current = dragOffset.value
                            val resistance = if (abs(current) >= triggerPx) 0.30f else 1.0f
                            val rawNext = current + delta * resistance
                            val candidate = if (pullSign < 0f) {
                                rawNext.coerceIn(-maxPullPx, 0f)
                            } else {
                                rawNext.coerceIn(0f, maxPullPx)
                            }
                            if (!triggeredSwipeHaptic && abs(candidate) >= triggerPx) {
                                triggeredSwipeHaptic = true
                                haptics.detent()
                            } else if (triggeredSwipeHaptic && abs(candidate) < triggerPx * 0.85f) {
                                triggeredSwipeHaptic = false
                            }
                            scope.launch { dragOffset.snapTo(candidate) }
                        },
                        onDragStopped = {
                            val fireReply = abs(dragOffset.value) >= triggerPx
                            triggeredSwipeHaptic = false
                            scope.launch {
                                if (fireReply && swipeEnabled) {
                                    haptics.confirm()
                                    onReply()
                                }
                                dragOffset.animateTo(0f, GhostSprings.Bouncy)
                            }
                        }
                    )
                } else Modifier
            )
    ) {
        if (showSwipeIndicator) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(horizontal = 4.dp)
                    .size(32.dp)
                    .graphicsLayer {
                        val p = (abs(dragOffset.value) / triggerPx).coerceIn(0f, 1f)
                        alpha = p
                        val iconScale = 0.65f + p * 0.40f
                        scaleX = iconScale
                        scaleY = iconScale
                    }
                    .clip(CircleShape)
                    .background(if (swipeTriggered) palette.accent else palette.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ExtraIcons.Reply,
                    contentDescription = strings.replyPrefix,
                    tint = if (swipeTriggered) palette.accentText else palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = dragOffset.value },
            contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart,
            content = content
        )
    }
}

/**
 * Grouped Telegram-style 2..4+ photo album mosaic bubble for consecutive ImageMedia messages.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaAlbumBubble(
    messages: List<ChatMessage>,
    position: BubblePosition = BubblePosition.SINGLE,
    nowMs: Long = System.currentTimeMillis(),
    isHighlighted: Boolean = false,
    animateEntrance: Boolean = false,
    reactions: List<ReactionGroup> = emptyList(),
    onToggleReaction: (String) -> Unit = {},
    onReplyToMessage: (ChatMessage) -> Unit = {},
    onOpenImage: (message: ChatMessage, bytes: ByteArray, title: String) -> Unit,
    onLongPressMenu: (ChatMessage) -> Unit
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    val lead = messages.firstOrNull() ?: return
    val tailMsg = messages.last()
    val isOut = lead.isOutgoing
    val baseBubbleBg = if (isOut) palette.bubbleOutgoing else palette.bubbleIncoming
    val bubbleBg by animateColorAsState(
        targetValue = if (isHighlighted) palette.accent.copy(alpha = if (isOut) 0.42f else 0.24f) else baseBubbleBg,
        animationSpec = tween(260),
        label = "AlbumHighlightFlash"
    )
    val shape = groupedBubbleShape(isOutgoing = isOut, position = position)
    val topGap = if (position == BubblePosition.SINGLE || position == BubblePosition.FIRST) 5.dp else 1.5.dp
    val shown = messages.take(4)
    val overflow = (messages.size - 4).coerceAtLeast(0)

    SwipeToReplyContainer(
        stableKey = lead.id,
        isOutgoing = isOut,
        topGap = topGap,
        isInteractive = true,
        swipeEnabled = true,
        animateEntrance = animateEntrance,
        onReply = { onReplyToMessage(lead) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = if (isOut) Alignment.End else Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 210.dp, max = 284.dp)
                    .clip(shape)
                    .background(bubbleBg)
                    .padding(3.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val rows = shown.chunked(2)
                    rows.forEachIndexed { rowIdx, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            rowItems.forEachIndexed { colIdx, msg ->
                                val img = msg.content as? MessageContent.ImageMedia
                                if (img != null) {
                                    val isLastCell = rowIdx == rows.lastIndex && colIdx == rowItems.lastIndex
                                    AlbumCell(
                                        message = msg,
                                        content = img,
                                        extraCount = if (isLastCell) overflow else 0,
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(if (rowItems.size == 1) 1.45f else 1f),
                                        onClick = {
                                            haptics.tap()
                                            onOpenImage(msg, img.imageBytes, img.filename)
                                        },
                                        onLongClick = {
                                            haptics.heavy()
                                            onLongPressMenu(msg)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                FloatingMediaTimestampPill(
                    message = tailMsg,
                    nowMs = nowMs,
                    isOut = isOut,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(7.dp)
                )
            }
            if (reactions.isNotEmpty()) {
                ReactionChipsRow(
                    reactions = reactions,
                    isOutgoing = isOut,
                    isInteractive = true,
                    onToggleReaction = onToggleReaction,
                    modifier = Modifier.padding(top = 4.dp, bottom = 3.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReactionChipsRow(
    reactions: List<ReactionGroup>,
    isOutgoing: Boolean,
    isInteractive: Boolean,
    onToggleReaction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    FlowRow(
        modifier = modifier.widthIn(max = 284.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, if (isOutgoing) Alignment.End else Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        reactions.forEach { reaction ->
            val bg = if (reaction.reactedByMe) {
                palette.accentSoft.compositeOver(palette.surfaceElevated)
            } else {
                palette.surfaceElevated
            }
            val border = if (reaction.reactedByMe) palette.accent else palette.divider
            val countColor = if (reaction.reactedByMe) palette.accent else palette.textSecondary
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = bg,
                border = androidx.compose.foundation.BorderStroke(
                    width = if (reaction.reactedByMe) 1.dp else 0.75.dp,
                    color = border
                ),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (isInteractive) {
                            Modifier.clickable {
                                haptics.tick()
                                onToggleReaction(reaction.emoji)
                            }
                        } else Modifier
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(text = reaction.emoji, fontSize = 13.sp)
                    Text(
                        text = reaction.count.toString(),
                        color = countColor,
                        fontSize = 11.5.sp,
                        fontWeight = if (reaction.reactedByMe) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCell(
    message: ChatMessage,
    content: MessageContent.ImageMedia,
    extraCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val meta by rememberAsyncImageMeta(message.id, content.imageBytes)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        if (meta != null) {
            Image(
                bitmap = meta!!.bitmap,
                contentDescription = content.filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().ghostShimmer())
        }
        if (extraCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$extraCount",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun groupedBubbleShape(
    isOutgoing: Boolean,
    position: BubblePosition,
    outerDp: Float = 19f,
    innerDp: Float = 6f
): RoundedCornerShape = if (isOutgoing) {
    when (position) {
        BubblePosition.SINGLE -> RoundedCornerShape(outerDp.dp, outerDp.dp, innerDp.dp, outerDp.dp)
        BubblePosition.FIRST -> RoundedCornerShape(outerDp.dp, outerDp.dp, innerDp.dp, outerDp.dp)
        BubblePosition.MIDDLE -> RoundedCornerShape(outerDp.dp, innerDp.dp, innerDp.dp, outerDp.dp)
        BubblePosition.LAST -> RoundedCornerShape(outerDp.dp, innerDp.dp, innerDp.dp, outerDp.dp)
    }
} else {
    when (position) {
        BubblePosition.SINGLE -> RoundedCornerShape(outerDp.dp, outerDp.dp, outerDp.dp, innerDp.dp)
        BubblePosition.FIRST -> RoundedCornerShape(outerDp.dp, outerDp.dp, outerDp.dp, innerDp.dp)
        BubblePosition.MIDDLE -> RoundedCornerShape(innerDp.dp, outerDp.dp, outerDp.dp, innerDp.dp)
        BubblePosition.LAST -> RoundedCornerShape(innerDp.dp, outerDp.dp, outerDp.dp, innerDp.dp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AsyncImageBubbleContent(
    message: ChatMessage,
    content: MessageContent.ImageMedia,
    isPureMedia: Boolean,
    isOut: Boolean,
    nowMs: Long,
    isInteractive: Boolean,
    onOpenImage: (bytes: ByteArray, title: String) -> Unit,
    onLongClick: () -> Unit = {}
) {
    val haptics = rememberGhostHaptics()
    val imageMeta by rememberAsyncImageMeta(message.id, content.imageBytes)
    val aspect = imageMeta?.aspectRatio ?: if (content.width > 0 && content.height > 0) {
        (content.width.toFloat() / content.height.toFloat()).coerceIn(0.68f, 1.85f)
    } else 1.35f

    val imgInteraction = remember { MutableInteractionSource() }
    val mediaShape = if (isPureMedia) {
        if (isOut) RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomStart = 17.dp, bottomEnd = 5.dp)
        else RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomStart = 5.dp, bottomEnd = 17.dp)
    } else RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .widthIn(min = 190.dp, max = 276.dp)
            .aspectRatio(aspect)
            .pressBounce(imgInteraction, pressedScale = 0.97f)
            .clip(mediaShape)
            .then(
                if (isInteractive) {
                    Modifier.combinedClickable(
                        interactionSource = imgInteraction,
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onOpenImage(content.imageBytes, content.filename)
                        },
                        onLongClick = onLongClick
                    )
                } else Modifier
            )
    ) {
        val meta = imageMeta
        if (meta != null) {
            Image(
                bitmap = meta.bitmap,
                contentDescription = content.filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().ghostShimmer())
        }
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
        if (!isOut && !content.allowSave) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Shield,
                    contentDescription = GhostTheme.strings.mediaProtectedRamOnlyChip,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun rememberAsyncImageMeta(messageId: String, bytes: ByteArray) =
    produceState<ImageBubbleMeta?>(
        initialValue = GhostBitmapCache.get("img_$messageId")?.let { bmp ->
            val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.68f, 1.85f)
            ImageBubbleMeta(bmp, ratio)
        },
        messageId,
        bytes.size
    ) {
        val cacheKey = "img_$messageId"
        val cached = GhostBitmapCache.get(cacheKey)
        if (cached != null) {
            val ratio = (cached.width.toFloat() / cached.height.coerceAtLeast(1).toFloat()).coerceIn(0.68f, 1.85f)
            value = ImageBubbleMeta(cached, ratio)
            return@produceState
        }
        val decoded = withContext(Dispatchers.Default) { decodeImageMeta(bytes) }
        if (decoded != null) GhostBitmapCache.put(cacheKey, decoded.bitmap)
        value = decoded
    }

@Composable
private fun ReplyQuotePreview(
    target: ChatMessage,
    isOutgoing: Boolean,
    onClick: (() -> Unit)?
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val textColor = if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText
    val subColor = if (palette.isDark) {
        textColor.copy(alpha = 0.86f)
    } else if (isOutgoing) {
        palette.bubbleOutgoingSubtext
    } else {
        palette.bubbleIncomingSubtext
    }
    val senderLabel = if (target.isOutgoing) strings.youLabel else (target.senderAlias ?: strings.peerLabel)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(textColor.copy(alpha = 0.08f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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
                text = target.previewText(strings.attachmentFallbackLabel),
                color = subColor,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DeliveryStateIcon(state: DeliveryState, tint: Color) {
    val palette = GhostTheme.colors
    when (state) {
        DeliveryState.FAILED -> Icon(
            Icons.Default.Warning,
            contentDescription = null,
            tint = palette.error,
            modifier = Modifier.size(13.dp)
        )
        DeliveryState.QUEUED -> {
            // Subtle folded Owly feather (waiting to take flight)
            androidx.compose.foundation.Canvas(modifier = Modifier.size(13.dp)) {
                val w = size.width
                val h = size.height
                val feather = Path().apply {
                    moveTo(w * 0.22f, h * 0.82f)
                    quadraticBezierTo(w * 0.30f, h * 0.30f, w * 0.82f, h * 0.16f)
                    quadraticBezierTo(w * 0.72f, h * 0.65f, w * 0.22f, h * 0.82f)
                    close()
                }
                drawPath(
                    path = feather,
                    color = tint.copy(alpha = 0.72f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.3.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawLine(
                    color = tint.copy(alpha = 0.72f),
                    start = Offset(w * 0.16f, h * 0.88f),
                    end = Offset(w * 0.68f, h * 0.32f),
                    strokeWidth = 1.1.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }
        DeliveryState.DELIVERED_E2EE -> {
            // Cryptographically verified E2EE delivery receipt (double check in verified green)
            androidx.compose.foundation.Canvas(modifier = Modifier.size(width = 18.dp, height = 13.dp)) {
                val w = size.width
                val h = size.height
                val doubleCheck = Path().apply {
                    moveTo(w * 0.06f, h * 0.56f)
                    lineTo(w * 0.28f, h * 0.78f)
                    lineTo(w * 0.64f, h * 0.20f)
                    moveTo(w * 0.36f, h * 0.58f)
                    lineTo(w * 0.56f, h * 0.78f)
                    lineTo(w * 0.94f, h * 0.20f)
                }
                drawPath(
                    path = doubleCheck,
                    color = if (palette.isDark) Color(0xFF5EEAD4) else palette.connected,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.55.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
        }
        DeliveryState.DELIVERED_LAN,
        DeliveryState.RELAYED_BLE_MESH -> {
            // Owly open guardian eye (delivered / seen)
            androidx.compose.foundation.Canvas(modifier = Modifier.size(width = 16.dp, height = 13.dp)) {
                val w = size.width
                val h = size.height
                val eyeOutline = Path().apply {
                    moveTo(w * 0.08f, h * 0.52f)
                    quadraticBezierTo(w * 0.50f, h * 0.04f, w * 0.92f, h * 0.52f)
                    quadraticBezierTo(w * 0.50f, h * 0.96f, w * 0.08f, h * 0.52f)
                    close()
                }
                drawPath(
                    path = eyeOutline,
                    color = palette.accent,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.35.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawCircle(
                    color = palette.owlyAmber,
                    radius = h * 0.24f,
                    center = Offset(w * 0.50f, h * 0.52f)
                )
                drawCircle(
                    color = Color(0xFF020E1C),
                    radius = h * 0.11f,
                    center = Offset(w * 0.50f, h * 0.52f)
                )
            }
        }
        DeliveryState.SENT_RELAY,
        DeliveryState.NONE -> {
            // Single check mark (relay accepted, awaiting peer E2EE delivery receipt)
            androidx.compose.foundation.Canvas(modifier = Modifier.size(width = 13.dp, height = 13.dp)) {
                val w = size.width
                val h = size.height
                val singleCheck = Path().apply {
                    moveTo(w * 0.14f, h * 0.56f)
                    lineTo(w * 0.42f, h * 0.80f)
                    lineTo(w * 0.88f, h * 0.22f)
                }
                drawPath(
                    path = singleCheck,
                    color = tint.copy(alpha = 0.85f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.5.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
        }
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
        Row(verticalAlignment = Alignment.Top) {
            Icon(AppIcons.PollChart, contentDescription = null, tint = palette.accent, modifier = Modifier.padding(top = 1.dp).size(19.dp))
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
                        lineHeight = 16.sp,
                        fontWeight = if (isMyChoice) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                    if (showResults) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "$percent% · $count",
                            color = if (isMyChoice) palette.accent else textColor.copy(alpha = 0.78f),
                            maxLines = 1,
                            softWrap = false,
                            style = TabularMonoStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = if (isMyChoice) FontWeight.Bold else FontWeight.Medium
                            )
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
        val voteUnit = if (result.totalVotes == 1) strings.pollVoteCountSingular else strings.pollVoteCount
        val pollMetaColor = (if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText).copy(alpha = 0.72f)
        Text(
            text = if (hasVoted) {
                "${strings.pollVoted} · ${result.totalVotes} $voteUnit"
            } else if (showResults) {
                "${result.totalVotes} $voteUnit"
            } else {
                strings.pollSelectPrompt
            },
            color = pollMetaColor,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
        Text(
            strings.pollPrivacyNote,
            color = pollMetaColor,
            fontSize = 10.sp,
            lineHeight = 13.5.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

private data class ImageBubbleMeta(val bitmap: ImageBitmap, val aspectRatio: Float)

private data class VideoBubbleMeta(
    val thumbnail: ImageBitmap?,
    val aspectRatio: Float,
    val durationMs: Long
)

private fun decodeImageMeta(bytes: ByteArray): ImageBubbleMeta? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val orientation = runCatching {
        ByteArrayInputStream(bytes).use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    val orientedW = if (degrees == 90f || degrees == 270f) bounds.outHeight else bounds.outWidth
    val orientedH = if (degrees == 90f || degrees == 270f) bounds.outWidth else bounds.outHeight
    val aspect = (orientedW.toFloat() / orientedH.toFloat()).coerceIn(0.68f, 1.85f)
    val opts = BitmapFactory.Options().apply {
        inSampleSize = GhostKeyUtils.calculateInSampleSize(bounds.outWidth, bounds.outHeight, 1024)
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
    val finalBmp = if (degrees == 0f) {
        decoded
    } else {
        val m = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
    }
    ImageBubbleMeta(finalBmp.asImageBitmap(), aspect)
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
            .background(Color.Black.copy(alpha = 0.52f))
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
    val strings = GhostTheme.strings
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (message.expiresAt != null) {
            val rem = message.remainingSeconds(nowMs)
            val remText = rem?.let {
                when {
                    it >= 86400 -> "${it / 86400}${strings.unitDaysShort}"
                    it >= 3600 -> "${it / 3600}${strings.unitHoursShort}"
                    it >= 60 -> "${it / 60}${strings.unitMinutesShort}"
                    else -> "${it}${strings.unitSecondsShort}"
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
                    style = TabularMonoStyle.copy(fontSize = 10.sp),
                    color = accentColor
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoAttachmentCard(
    messageId: String,
    bytes: ByteArray?,
    filename: String,
    isOutgoing: Boolean,
    shape: RoundedCornerShape,
    showFloatingTimestamp: Boolean,
    message: ChatMessage,
    nowMs: Long,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val haptics = rememberGhostHaptics()
    val videoInteraction = remember { MutableInteractionSource() }
    val cachedThumb = remember(messageId) { GhostBitmapCache.get("vid_$messageId") }
    var meta by remember(messageId, bytes?.size) {
        mutableStateOf(
            if (cachedThumb != null) {
                val ratio = (cachedThumb.width.toFloat() / cachedThumb.height.coerceAtLeast(1).toFloat()).coerceIn(0.68f, 1.85f)
                VideoBubbleMeta(cachedThumb, ratio, 0L)
            } else {
                VideoBubbleMeta(null, 16f / 10f, 0L)
            }
        )
    }

    LaunchedEffect(messageId, bytes?.size) {
        if (bytes != null && meta.durationMs == 0L) {
            val decoded = withContext(Dispatchers.IO) { decodeVideoMeta(bytes) }
            decoded.thumbnail?.let { GhostBitmapCache.put("vid_$messageId", it) }
            meta = decoded
        }
    }

    Box(
        modifier = Modifier
            .widthIn(min = 190.dp, max = 276.dp)
            .aspectRatio(meta.aspectRatio)
            .pressBounce(videoInteraction, pressedScale = 0.97f)
            .clip(shape)
            .combinedClickable(
                enabled = enabled,
                interactionSource = videoInteraction,
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                },
                onLongClick = onLongClick
            )
            .background(Color.Black)
    ) {
        val currentThumbnail = meta.thumbnail
        if (currentThumbnail != null) {
            Image(
                bitmap = currentThumbnail,
                contentDescription = filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().ghostShimmer())
        }

        if (meta.durationMs > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = GhostKeyUtils.formatDurationMmSs(meta.durationMs),
                    color = Color.White,
                    style = TabularMonoStyle.copy(fontSize = 11.sp)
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
        VideoBubbleMeta(thumb?.asImageBitmap(), aspect, durationMs)
    } catch (_: Exception) {
        VideoBubbleMeta(null, 16f / 10f, 0L)
    } finally {
        retriever.release()
        source.close()
    }
}

private data class AttachmentVisualMeta(
    val typeLabel: String,
    val badgeCode: String,
    val badgeColor: Color
)

private fun resolveAttachmentVisualMeta(
    filename: String,
    mimeType: String,
    fallbackAccent: Color
): AttachmentVisualMeta {
    val lowerName = filename.lowercase()
    val lowerMime = mimeType.lowercase()
    return when {
        lowerMime == "application/pdf" || lowerName.endsWith(".pdf") ->
            AttachmentVisualMeta("PDF", "PDF", Color(0xFFEF4B4B))
        lowerMime.contains("presentation") || lowerName.endsWith(".pptx") || lowerName.endsWith(".ppt") ->
            AttachmentVisualMeta("PowerPoint", "PPT", Color(0xFFFF8A3D))
        lowerMime.contains("wordprocessing") || lowerMime.contains("msword") || lowerName.endsWith(".docx") || lowerName.endsWith(".doc") ->
            AttachmentVisualMeta("Word", "DOC", Color(0xFF1E88E5))
        lowerMime.contains("spreadsheet") || lowerMime.contains("excel") || lowerName.endsWith(".xlsx") || lowerName.endsWith(".xls") ->
            AttachmentVisualMeta("Excel", "XLS", Color(0xFF2E7D32))
        lowerMime.startsWith("text/") || lowerName.endsWith(".txt") || lowerName.endsWith(".md") ->
            AttachmentVisualMeta("Text", "TXT", Color(0xFF546E7A))
        lowerMime.contains("zip") || lowerMime.contains("archive") || lowerName.endsWith(".zip") ->
            AttachmentVisualMeta("Archive", "ZIP", Color(0xFF8E24AA))
        else -> {
            val ext = lowerName.substringAfterLast('.', "").take(4).uppercase()
            AttachmentVisualMeta(
                typeLabel = if (ext.isNotEmpty()) "$ext File" else "File",
                badgeCode = ext.ifEmpty { "FILE" },
                badgeColor = fallbackAccent
            )
        }
    }
}

/** Splits a filename into base name and short extension (including dot). */
private fun splitAttachmentFilename(raw: String): Pair<String, String> {
    if (raw.isEmpty()) return "" to ""
    val dot = raw.lastIndexOf('.')
    return if (dot in 1 until raw.length - 1 && raw.length - dot <= 8) {
        raw.substring(0, dot) to raw.substring(dot)
    } else {
        raw to ""
    }
}

private fun isolateBidiSegment(raw: String): String =
    if (raw.isEmpty()) raw else "\u2068$raw\u2069"

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileAttachmentChip(
    filename: String,
    mimeType: String,
    sizeBytes: Int,
    isOutgoing: Boolean,
    isProtectedRamOnly: Boolean = false,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val textColor = if (isOutgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText
    val subColor = textColor.copy(alpha = 0.76f)
    val visual = resolveAttachmentVisualMeta(filename, mimeType, palette.accent)
    val sizePart = if (sizeBytes > 0) {
        when {
            sizeBytes >= 1_048_576 -> String.format(java.util.Locale.US, "%.1f %s", sizeBytes / 1_048_576f, strings.unitMegabytes)
            sizeBytes >= 1024 -> "${sizeBytes / 1024} ${strings.unitKilobytes}"
            else -> "$sizeBytes ${strings.unitBytes}"
        }
    } else ""
    val metaLine = if (sizePart.isNotEmpty()) {
        "${isolateBidiSegment(visual.typeLabel)} · ${isolateBidiSegment(sizePart)}"
    } else {
        isolateBidiSegment(visual.typeLabel)
    }
    val cardBg = when {
        isOutgoing && palette.isDark -> Color.Black.copy(alpha = 0.20f)
        isOutgoing && !palette.isDark -> Color.White.copy(alpha = 0.72f)
        !isOutgoing && palette.isDark -> Color.White.copy(alpha = 0.06f)
        else -> palette.surfaceVariant
    }
    val cardBorder = textColor.copy(alpha = if (palette.isDark) 0.14f else 0.18f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cardBg)
            .border(0.75.dp, cardBorder, RoundedCornerShape(10.dp))
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick
                    )
                } else Modifier
            )
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(visual.badgeColor.copy(alpha = if (palette.isDark) 0.34f else 0.20f))
                .border(1.dp, visual.badgeColor.copy(alpha = 0.75f), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = visual.badgeCode,
                color = if (palette.isDark) Color.White.copy(alpha = 0.95f) else visual.badgeColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            val resolvedName = filename.ifEmpty { strings.attachmentFallbackLabel }
            val (baseName, ext) = remember(resolvedName) { splitAttachmentFilename(resolvedName) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = baseName,
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (ext.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalLayoutDirection provides LayoutDirection.Ltr
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(textColor.copy(alpha = 0.09f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = ext,
                                color = subColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                style = TextStyle(textDirection = TextDirection.Ltr)
                            )
                        }
                    }
                }
            }
            Text(
                text = metaLine,
                color = subColor,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isProtectedRamOnly) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = AppIcons.Shield,
                contentDescription = strings.mediaProtectedRamOnlyChip,
                tint = palette.connected,
                modifier = Modifier.size(14.dp)
            )
        }
        if (onClick != null) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = subColor.copy(alpha = 0.75f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
