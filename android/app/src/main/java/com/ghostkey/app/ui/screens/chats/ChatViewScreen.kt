package com.ghostkey.app.ui.screens.chats

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.ghostkey.app.MainActivity
import com.ghostkey.app.audio.PlaybackState
import com.ghostkey.app.data.ChatMessage
import com.ghostkey.app.data.Contact
import com.ghostkey.app.data.PollResult
import com.ghostkey.app.data.calculatePollResults
import com.ghostkey.app.data.localPollVoteOptionId
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.AvatarView
import com.ghostkey.app.ui.components.MessageBubble
import com.ghostkey.app.ui.dialogs.IntroduceContactDialog
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rememberPulseProgress
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils
import kotlinx.coroutines.delay
import java.util.Base64

/**
 * Minimal, quiet 1-to-1 / Group Chat view:
 * - Clean header with avatar, title, and overflow menu (no connection strip inside chat)
 * - Black outgoing & light-gray incoming bubbles with reply preview and waveform audio notes
 * - Merged Mic / Send button in the bottom input pill
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatViewScreen(
    chatId: String,
    chatTitle: String,
    chatSubtitle: String,
    avatarBase64: String? = null,
    isGroup: Boolean = false,
    isSelfChat: Boolean = false,
    isMessageRequest: Boolean = false,
    canReplyToMessageRequest: Boolean = false,
    isOutgoingRequestPending: Boolean = false,
    canSendUnverified: Boolean = false,
    keyChangedWarning: Boolean = false,
    messages: List<ChatMessage>,
    playbackState: PlaybackState,
    isRecordingAudio: Boolean,
    recordElapsedMs: Long,
    disappearingTtlSeconds: Long? = null,
    availableContacts: List<Contact> = emptyList(),
    onBack: () -> Unit,
    onSendMessage: (text: String, replyToId: String?) -> Unit,
    onSendMedia: (List<Uri>) -> Unit,
    onSendPoll: (question: String, options: List<String>) -> Unit,
    onPollVote: (pollId: String, optionId: String) -> Unit,
    onMicClick: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onAudioPlayPause: (ChatMessage) -> Unit,
    onAudioSeek: (ChatMessage, Float) -> Unit,
    onManualDecrypt: (ChatMessage) -> Unit,
    onOpenSafetyCode: () -> Unit,
    onAcceptMessageRequest: () -> Unit = {},
    onDeclineMessageRequest: () -> Unit = {},
    onDismissKeyWarning: () -> Unit = {},
    onSetDisappearingTimer: (Long?) -> Unit,
    onIntroduceContact: (Contact) -> Unit,
    onAcceptIntroduction: (alias: String, dropId: String, armoredKey: String, safetyCode: String?) -> Unit,
    onClearHistory: () -> Unit,
    onClearForBoth: () -> Unit = {},
    onDeleteOrLeaveChat: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    var inputText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var showOverflow by remember { mutableStateOf(false) }
    var showTtlSheet by remember { mutableStateOf(false) }
    var showIntroduceDialog by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showClearBothConfirm by remember { mutableStateOf(false) }
    var mediaViewer by remember { mutableStateOf<MediaViewerContent?>(null) }
    val listState = rememberLazyListState()

    val messagesById = remember(messages) { messages.associateBy { it.id } }
    val visibleMessages = remember(messages) { messages.filterNot(ChatMessage::isPollVote) }
    val pollResults = remember(messages) { calculatePollResults(messages) }

    val hasExpiring = remember(messages) { messages.any { it.expiresAt != null } }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(hasExpiring) {
        if (hasExpiring) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.size - 1)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) onSendMedia(uris)
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val dismissThresholdPx = with(density) { 92.dp.toPx() }
    val edgeDragOffset = remember(chatId) { Animatable(0f) }

    BackHandler(
        enabled = mediaViewer == null && !showAttachmentSheet && !showPollDialog && !showIntroduceDialog && !showTtlSheet
    ) { onBack() }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = palette.chatBackground,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = if (isRtl) -edgeDragOffset.value else edgeDragOffset.value
                },
            topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backBtn, tint = palette.textPrimary)
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarView(
                            title = chatTitle,
                            seed = chatId,
                            avatarBase64 = avatarBase64,
                            isGroup = isGroup,
                            size = 38.dp,
                            modifier = Modifier.clickable(enabled = !avatarBase64.isNullOrBlank()) {
                                haptics.tap()
                                avatarBase64?.let { encoded ->
                                    runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()?.let { bytes ->
                                        mediaViewer = MediaViewerContent.Image(bytes, chatTitle, chatSubtitle)
                                    }
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = chatTitle,
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = chatSubtitle,
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More", tint = palette.textPrimary)
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false },
                            modifier = Modifier.background(palette.surface)
                        ) {
                            if (!isGroup && !isSelfChat) {
                                DropdownMenuItem(
                                    text = { Text(strings.safetyCodeAction, color = palette.textPrimary) },
                                    leadingIcon = { Icon(AppIcons.VerifiedUser, contentDescription = null, tint = palette.connected) },
                                    onClick = { showOverflow = false; onOpenSafetyCode() }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.disappearingTimerAction, color = palette.textPrimary) },
                                    leadingIcon = { Icon(AppIcons.Hourglass, contentDescription = null, tint = palette.accent) },
                                    onClick = { showOverflow = false; showTtlSheet = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.introduceContactAction, color = palette.textPrimary) },
                                    leadingIcon = { Icon(AppIcons.Handshake, contentDescription = null, tint = palette.accent) },
                                    onClick = { showOverflow = false; showIntroduceDialog = true }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(strings.clearHistory, color = palette.textPrimary) },
                                onClick = { showOverflow = false; onClearHistory() }
                            )
                            if (!isGroup && !isSelfChat && !isMessageRequest && !isOutgoingRequestPending) {
                                DropdownMenuItem(
                                    text = { Text(strings.clearForBothAction, color = palette.error) },
                                    onClick = { showOverflow = false; showClearBothConfirm = true }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isGroup) strings.leaveGroupAction else strings.deleteContactAction,
                                        color = palette.error
                                    )
                                },
                                onClick = { showOverflow = false; onDeleteOrLeaveChat() }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.chatBackground)
                .padding(innerPadding)
                .imePadding()
        ) {
            HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
            AnimatedVisibility(
                visible = keyChangedWarning && !isGroup,
                enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
            ) {
                Surface(
                    color = palette.error.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = palette.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.keyChangedWarningText,
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { haptics.tap(); onOpenSafetyCode() }) {
                            Text(strings.verifyNowBtn, color = palette.error, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        TextButton(onClick = { haptics.tick(); onDismissKeyWarning() }) {
                            Text(strings.dismissBtn, color = palette.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isMessageRequest,
                enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
            ) {
                Surface(
                    color = palette.error.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(
                            text = strings.unverifiedRequestNotice,
                            color = palette.textPrimary,
                            fontSize = 12.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { haptics.reject(); onDeclineMessageRequest() }) {
                                Text(strings.declineRequestBtn, color = palette.error)
                            }
                            TextButton(onClick = { haptics.confirm(); onAcceptMessageRequest() }) {
                                Text(strings.acceptRequestBtn, color = palette.accent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (visibleMessages.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = strings.emptyChatMessagesTitle,
                            color = palette.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.emptyChatMessagesSubtitle,
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(visibleMessages, key = { it.id }) { msg ->
                            MessageBubble(
                                message = msg,
                                replyTargetMessage = msg.replyToId?.let { messagesById[it] },
                                playbackState = playbackState,
                                nowMs = nowMs,
                                onManualDecrypt = { onManualDecrypt(msg) },
                                onAudioPlayPause = onAudioPlayPause,
                                onAudioSeek = onAudioSeek,
                                onReplyToMessage = { replyingTo = it },
                                onAcceptIntroduction = onAcceptIntroduction,
                                pollResult = pollResults[msg.id] ?: PollResult(emptyMap(), 0),
                                votedOptionId = localPollVoteOptionId(messages, msg.id),
                                onPollVote = onPollVote,
                                onOpenImage = { bytes, title ->
                                    val time = GhostKeyUtils.formatClockTime(msg.timestamp)
                                    val sender = if (msg.isOutgoing) "You" else (msg.senderAlias ?: chatTitle)
                                    mediaViewer = MediaViewerContent.Image(bytes, title, "$sender · $time")
                                },
                                onOpenVideo = { bytes, title ->
                                    val time = GhostKeyUtils.formatClockTime(msg.timestamp)
                                    val sender = if (msg.isOutgoing) "You" else (msg.senderAlias ?: chatTitle)
                                    mediaViewer = MediaViewerContent.Video(bytes, title, "$sender · $time")
                                }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = replyingTo != null,
                enter = expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(150)) + fadeOut(tween(120))
            ) {
                replyingTo?.let { target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.replyPrefix} ${if (target.isOutgoing) "You" else (target.senderAlias ?: chatTitle)}",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = target.previewText(""),
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            haptics.tick()
                            replyingTo = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = strings.cancelBtn, tint = palette.textSecondary)
                        }
                    }
                }
            }

            val canCompose = (!isMessageRequest || canReplyToMessageRequest) &&
                (!isOutgoingRequestPending || canSendUnverified)
            if (canCompose) {
                ChatComposerBar(
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    isRecordingAudio = isRecordingAudio,
                    recordElapsedMs = recordElapsedMs,
                    onAttachClick = { showAttachmentSheet = true },
                    onMicClick = onMicClick,
                    onSendClick = {
                        val toSend = inputText
                        val replyId = replyingTo?.id
                        inputText = ""
                        replyingTo = null
                        onSendMessage(toSend, replyId)
                    },
                    onStopRecording = onStopRecording,
                    onCancelRecording = onCancelRecording
                )
            } else {
                Text(
                    text = if (isOutgoingRequestPending) strings.waitingForContactAcceptance else strings.requestReplyDisabled,
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }

        // Telegram-style interactive edge swipe-back strip on screen start edge
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(24.dp)
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = mediaViewer == null && !showAttachmentSheet && !showPollDialog && !showIntroduceDialog && !showTtlSheet,
                    state = rememberDraggableState { delta ->
                        val directional = if (isRtl) -delta else delta
                        val next = (edgeDragOffset.value + directional).coerceIn(0f, screenWidthPx)
                        scope.launch { edgeDragOffset.snapTo(next) }
                    },
                    onDragStopped = { velocity ->
                        val directionalVel = if (isRtl) -velocity else velocity
                        scope.launch {
                            if (edgeDragOffset.value >= dismissThresholdPx || directionalVel > 650f) {
                                haptics.tap()
                                edgeDragOffset.animateTo(screenWidthPx, tween(170))
                                onBack()
                            } else {
                                edgeDragOffset.animateTo(0f, GhostSprings.Bouncy)
                            }
                        }
                    }
                )
        )
    }

    mediaViewer?.let { content ->
        MediaViewerDialog(
            content = content,
            onDismiss = { mediaViewer = null }
        )
    }

    if (showAttachmentSheet) {
        AttachmentPickerSheet(
            onDismiss = { showAttachmentSheet = false },
            onSendMedia = onSendMedia,
            canShareContacts = !isGroup && !isMessageRequest && !isOutgoingRequestPending,
            canCreatePoll = !isMessageRequest && !isOutgoingRequestPending,
            onOpenFiles = {
                showAttachmentSheet = false
                MainActivity.isExternalPickerActive = true
                filePicker.launch("*/*")
            },
            onOpenContacts = {
                showAttachmentSheet = false
                if (!isGroup) showIntroduceDialog = true
            },
            onOpenVoice = {
                showAttachmentSheet = false
                onMicClick()
            },
            onOpenPoll = {
                showAttachmentSheet = false
                showPollDialog = true
            }
        )
    }

    if (showPollDialog) {
        PollCreateDialog(
            onDismiss = { showPollDialog = false },
            onCreate = { question, options ->
                showPollDialog = false
                onSendPoll(question, options)
            }
        )
    }

    if (showTtlSheet) {
        DisappearingTimerDialog(
            currentTtl = disappearingTtlSeconds,
            onSelect = { sec ->
                onSetDisappearingTimer(sec)
                showTtlSheet = false
            },
            onDismiss = { showTtlSheet = false }
        )
    }

    if (showIntroduceDialog) {
        IntroduceContactDialog(
            currentContactAlias = chatTitle,
            availableContacts = availableContacts,
            onDismiss = { showIntroduceDialog = false },
            onIntroduce = { contact ->
                showIntroduceDialog = false
                onIntroduceContact(contact)
            }
        )
    }

    if (showClearBothConfirm) {
        AlertDialog(
            onDismissRequest = { showClearBothConfirm = false },
            containerColor = palette.surface,
            title = { Text(strings.clearForBothConfirmTitle, color = palette.error, fontWeight = FontWeight.Bold) },
            text = { Text(strings.clearForBothConfirmBody, color = palette.textPrimary, fontSize = 14.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearBothConfirm = false
                        onClearForBoth()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.error, contentColor = Color.White)
                ) {
                    Text(strings.clearForBothAction, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearBothConfirm = false }) {
                    Text(strings.cancelBtn, color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun ChatComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    isRecordingAudio: Boolean,
    recordElapsedMs: Long,
    onAttachClick: () -> Unit,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val recDotScale = rememberPulseProgress(
        enabled = isRecordingAudio,
        min = 0.72f,
        max = 1.28f,
        durationMs = 550,
        label = "VoiceRecordDot"
    )
    val attachInteraction = remember { MutableInteractionSource() }
    val sendMicInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.background)
            .padding(horizontal = 12.dp, vertical = 8.dp)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(palette.surface)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .graphicsLayer {
                                    scaleX = recDotScale
                                    scaleY = recDotScale
                                }
                                .clip(CircleShape)
                                .background(palette.error)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${strings.recordingPrefix}: ${GhostKeyUtils.formatDurationMmSs(recordElapsedMs)}",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            haptics.tick()
                            onCancelRecording()
                        }) {
                            Text(strings.cancelBtn, color = palette.error, fontSize = 13.sp)
                        }
                        IconButton(
                            onClick = {
                                haptics.confirm()
                                onStopRecording()
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send audio",
                                tint = palette.accentText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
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
                            .size(42.dp)
                            .pressBounce(attachInteraction, pressedScale = 0.88f)
                    ) {
                        Icon(AppIcons.AttachFile, contentDescription = "Attach", tint = palette.textSecondary)
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            textDirection = TextDirection.Content
                        ),
                        placeholder = {
                            Text(
                                text = strings.messageInputPlaceholder,
                                color = palette.textTertiary,
                                fontSize = 14.sp,
                                style = TextStyle(textDirection = TextDirection.Content)
                            )
                        },
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(autoCorrect = false),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.surface,
                            unfocusedContainerColor = palette.surface,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    val isTextEmpty = inputText.isBlank()
                    val actionBg by animateColorAsState(
                        targetValue = if (isTextEmpty) palette.surfaceVariant else palette.accent,
                        animationSpec = tween(200),
                        label = "SendMicBg"
                    )
                    IconButton(
                        onClick = {
                            if (isTextEmpty) {
                                haptics.heavy()
                                onMicClick()
                            } else {
                                haptics.tap()
                                onSendClick()
                            }
                        },
                        interactionSource = sendMicInteraction,
                        modifier = Modifier
                            .size(44.dp)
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
                                contentDescription = if (empty) "Record" else "Send",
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
private fun DisappearingTimerDialog(
    currentTtl: Long?,
    onSelect: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val options = listOf(
        null to strings.timerOff,
        30L to "30s",
        300L to "5m",
        3600L to "1h",
        86400L to "24h",
        604800L to "7d"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text(strings.timerTitle, color = palette.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                options.forEach { (sec, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.tick()
                                onSelect(sec)
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentTtl == sec,
                            onClick = {
                                haptics.tick()
                                onSelect(sec)
                            },
                            colors = RadioButtonDefaults.colors(selectedColor = palette.accent)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, color = palette.textPrimary, fontSize = 15.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelBtn, color = palette.textSecondary)
            }
        }
    )
}
