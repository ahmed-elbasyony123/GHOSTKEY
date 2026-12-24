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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.MainActivity
import com.ghostkey.app.audio.PlaybackState
import com.ghostkey.app.crypto.SignatureStatus
import com.ghostkey.app.data.ChatMessage
import com.ghostkey.app.data.Contact
import com.ghostkey.app.data.DEFAULT_QUICK_REACTIONS
import com.ghostkey.app.data.DeliveryState
import com.ghostkey.app.data.MessageContent
import com.ghostkey.app.data.PollResult
import com.ghostkey.app.data.ScheduledMessage
import com.ghostkey.app.data.calculateMessageReactions
import com.ghostkey.app.data.calculatePollResults
import com.ghostkey.app.data.localPollVoteOptionId
import com.ghostkey.app.data.localReactionEmoji
import com.ghostkey.app.data.resolvedPollId
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.AvatarView
import com.ghostkey.app.ui.components.BubblePosition
import com.ghostkey.app.ui.components.GhostDialogCard
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.MediaAlbumBubble
import com.ghostkey.app.ui.components.MessageBubble
import com.ghostkey.app.ui.components.OwlyMascot
import com.ghostkey.app.ui.components.OwlyMood
import com.ghostkey.app.ui.components.SettingsActionRow
import com.ghostkey.app.ui.components.SettingsDivider
import com.ghostkey.app.ui.dialogs.IntroduceContactDialog
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rememberPulseProgress
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.ScheduleTimeParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Base64
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

private sealed interface ChatRenderItem {
    val stableKey: String
    val dayLabel: String

    data class DateSeparator(
        override val stableKey: String,
        override val dayLabel: String
    ) : ChatRenderItem

    data class SingleBubble(
        val message: ChatMessage,
        val position: BubblePosition,
        override val dayLabel: String
    ) : ChatRenderItem {
        override val stableKey: String = message.id
    }

    data class AlbumCluster(
        val messages: List<ChatMessage>,
        val position: BubblePosition,
        override val dayLabel: String
    ) : ChatRenderItem {
        override val stableKey: String = "album_${messages.first().id}"
    }
}

private sealed interface RawEntry {
    val lead: ChatMessage

    data class One(override val lead: ChatMessage) : RawEntry

    data class Album(val msgs: List<ChatMessage>) : RawEntry {
        override val lead: ChatMessage get() = msgs.first()
    }
}

/**
 * Telegram-authentic Conversation Screen:
 * - Procedural vector Canvas wallpaper (zero external assets)
 * - Grouped message clusters with curved vector tails + 2..4+ media mosaic albums
 * - Day separator pills + floating sticky date pill while scrolling
 * - Smart auto-scroll + Scroll-to-Bottom FAB with unread badge
 * - Clickable header -> Peer Info & Verification Sheet + active disappearing timer pill
 * - Telegram-style Long-Press Context Menu overlay (Reply, Copy, Info, Delete)
 * - Reply quote tap-to-jump with bubble highlight flash + edge-swipe detent haptic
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
    isVerified: Boolean = false,
    peerDropId: String = "",
    peerFingerprint: String = "",
    isMessageRequest: Boolean = false,
    canReplyToMessageRequest: Boolean = false,
    isOutgoingRequestPending: Boolean = false,
    canSendUnverified: Boolean = false,
    keyChangedWarning: Boolean = false,
    messages: List<ChatMessage>,
    playbackState: PlaybackState,
    isRecordingAudio: Boolean,
    recordElapsedMs: Long,
    isRecordingPaused: Boolean = false,
    disappearingTtlSeconds: Long? = null,
    availableContacts: List<Contact> = emptyList(),
    scheduledMessages: List<ScheduledMessage> = emptyList(),
    persistScheduledMessages: Boolean = false,
    ephemeralMode: Boolean = false,
    quickReactions: List<String> = DEFAULT_QUICK_REACTIONS,
    isVerifyBannerDismissed: Boolean = false,
    onBack: () -> Unit,
    onSendMessage: (text: String, replyToId: String?) -> Unit,
    onSendMedia: (List<Uri>, String, Boolean) -> Unit,
    onScheduleMessage: (text: String, replyToId: String?, scheduledAtMs: Long) -> Unit = { _, _, _ -> },
    onCancelScheduledMessage: (String) -> Unit = {},
    onSendScheduledMessageNow: (String) -> Unit = {},
    onUpdateQuickReactions: (List<String>) -> Unit = {},
    onResetQuickReactions: () -> Unit = {},
    onDismissVerifyBanner: () -> Unit = {},
    onSendPoll: (question: String, options: List<String>) -> Unit,
    onPollVote: (pollId: String, optionId: String) -> Unit,
    onReactMessage: (ChatMessage, String) -> Unit = { _, _ -> },
    onMicClick: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onPauseRecording: () -> Unit = {},
    onResumeRecording: () -> Unit = {},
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
    onDeleteMessage: (String) -> Unit = {},
    onCopyText: (label: String, value: String) -> Unit = { _, _ -> },
    onShowToast: (String) -> Unit = {},
    onClearHistory: () -> Unit,
    onClearForBoth: () -> Unit = {},
    onDeleteOrLeaveChat: () -> Unit,
    onTurnOffSavedMessages: () -> Unit = {}
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val uiHintPrefs = remember(context) {
        context.getSharedPreferences("ghostkey_ui_hints", android.content.Context.MODE_PRIVATE)
    }
    var showScheduleLongPressHint by remember {
        mutableStateOf(!uiHintPrefs.getBoolean("schedule_long_press_hint_seen", false))
    }
    fun dismissScheduleHint() {
        if (showScheduleLongPressHint) {
            showScheduleLongPressHint = false
            uiHintPrefs.edit().putBoolean("schedule_long_press_hint_seen", true).apply()
        }
    }

    var inputText by remember(chatId) { mutableStateOf("") }
    var replyingTo by remember(chatId) { mutableStateOf<ChatMessage?>(null) }
    var prefilledScheduleMs by remember(chatId) { mutableStateOf<Long?>(null) }
    var dismissedSuggestionMatch by remember(chatId) { mutableStateOf<String?>(null) }
    LaunchedEffect(inputText) {
        if (inputText.isBlank()) dismissedSuggestionMatch = null
    }
    val rawDetectedSchedule = remember(inputText) { ScheduleTimeParser.detect(inputText) }
    val activeDetectedSchedule = rawDetectedSchedule?.takeIf { it.matchedText != dismissedSuggestionMatch }
    var showOverflow by remember(chatId) { mutableStateOf(false) }
    var showPeerInfoSheet by remember(chatId) { mutableStateOf(false) }
    var showPeerAvatarViewer by remember(chatId) { mutableStateOf(false) }
    var activeDocument by remember(chatId) { mutableStateOf<InAppDocument?>(null) }
    var inChatSearchOpen by remember(chatId) { mutableStateOf(false) }
    var inChatSearchQuery by remember(chatId) { mutableStateOf("") }
    var inChatMatchCursor by remember(chatId) { mutableIntStateOf(0) }
    var showTtlSheet by remember(chatId) { mutableStateOf(false) }
    var showIntroduceDialog by remember(chatId) { mutableStateOf(false) }
    var showAttachmentSheet by remember(chatId) { mutableStateOf(false) }
    var returnToAttachmentSheet by remember(chatId) { mutableStateOf(false) }
    var showPollDialog by remember(chatId) { mutableStateOf(false) }
    var showScheduleDialog by remember(chatId) { mutableStateOf(false) }
    var showScheduledQueueSheet by remember(chatId) { mutableStateOf(false) }
    var showQuickReactionsSheet by remember(chatId) { mutableStateOf(false) }
    var showClearBothConfirm by remember(chatId) { mutableStateOf(false) }
    var showTurnOffSavedMessagesConfirm by remember(chatId) { mutableStateOf(false) }
    var contextMenuMessage by remember(chatId) { mutableStateOf<ChatMessage?>(null) }
    var messageInfoTarget by remember(chatId) { mutableStateOf<ChatMessage?>(null) }
    var highlightedMessageId by remember(chatId) { mutableStateOf<String?>(null) }
    var mediaViewerItems by remember(chatId) { mutableStateOf<List<MediaViewerContent>>(emptyList()) }
    var mediaViewerStartIndex by remember(chatId) { mutableIntStateOf(0) }
    val visibleMessages = remember(messages) { messages.filterNot(ChatMessage::isAuxiliaryEvent) }

    val chatMediaGallery = remember(visibleMessages, chatTitle, strings.youLabel) {
        visibleMessages.mapNotNull { m ->
            val time = GhostKeyUtils.formatClockTime(m.timestamp)
            val sender = if (m.isOutgoing) strings.youLabel else (m.senderAlias ?: chatTitle)
            when (val c = m.content) {
                is MessageContent.ImageMedia -> m.id to MediaViewerContent.Image(
                    bytes = c.imageBytes,
                    title = c.filename,
                    subtitle = "$sender · $time",
                    mimeType = c.mimeType,
                    allowSave = m.isOutgoing || c.allowSave
                )
                is MessageContent.FileMedia -> if (c.mimeType.startsWith("video/", ignoreCase = true) && c.dataBytes != null) {
                    m.id to MediaViewerContent.Video(
                        bytes = c.dataBytes,
                        title = c.filename,
                        subtitle = "$sender · $time",
                        mimeType = c.mimeType,
                        allowSave = m.isOutgoing || c.allowSave
                    )
                } else null
                else -> null
            }
        }
    }

    fun openMedia(msg: ChatMessage, isVideo: Boolean, bytes: ByteArray, title: String) {
        val time = GhostKeyUtils.formatClockTime(msg.timestamp)
        val sender = if (msg.isOutgoing) strings.youLabel else (msg.senderAlias ?: chatTitle)
        val fallback = when (val c = msg.content) {
            is MessageContent.ImageMedia -> MediaViewerContent.Image(
                bytes = bytes,
                title = title,
                subtitle = "$sender · $time",
                mimeType = c.mimeType,
                allowSave = msg.isOutgoing || c.allowSave
            )
            is MessageContent.FileMedia -> if (isVideo) {
                MediaViewerContent.Video(
                    bytes = bytes,
                    title = title,
                    subtitle = "$sender · $time",
                    mimeType = c.mimeType,
                    allowSave = msg.isOutgoing || c.allowSave
                )
            } else {
                MediaViewerContent.Image(bytes, title, "$sender · $time", allowSave = msg.isOutgoing || c.allowSave)
            }
            else -> if (isVideo) {
                MediaViewerContent.Video(bytes, title, "$sender · $time", allowSave = msg.isOutgoing)
            } else {
                MediaViewerContent.Image(bytes, title, "$sender · $time", allowSave = msg.isOutgoing)
            }
        }
        val idx = chatMediaGallery.indexOfFirst { it.first == msg.id }
        if (idx >= 0) {
            mediaViewerItems = chatMediaGallery.map { it.second }
            mediaViewerStartIndex = idx
        } else {
            mediaViewerItems = listOf(fallback)
            mediaViewerStartIndex = 0
        }
    }

    val messagesById = remember(visibleMessages) {
        buildMap(visibleMessages.size * 2) {
            for (m in visibleMessages) {
                put(m.id, m)
                m.wireMsgId?.takeIf { it.isNotBlank() }?.let { put(it, m) }
            }
        }
    }
    val pollResults = remember(messages) { calculatePollResults(messages) }
    val localPollVotesByPollId = remember(messages) {
        buildMap {
            for (m in messages) {
                val content = m.content
                if (content is MessageContent.PollVote && m.isOutgoing) {
                    put(content.pollId, content.optionId)
                }
            }
        }
    }
    val reactionsByMessageId = remember(messages) { calculateMessageReactions(messages) }
    val inChatSearchMatches = remember(visibleMessages, inChatSearchQuery) {
        val q = inChatSearchQuery.trim()
        if (q.isEmpty()) emptyList()
        else visibleMessages.filter { m ->
            when (val c = m.content) {
                is MessageContent.Text -> c.text.contains(q, ignoreCase = true)
                is MessageContent.ImageMedia -> c.filename.contains(q, ignoreCase = true)
                is MessageContent.FileMedia -> c.filename.contains(q, ignoreCase = true)
                is MessageContent.Poll -> c.question.contains(q, ignoreCase = true) ||
                    c.options.any { it.text.contains(q, ignoreCase = true) }
                else -> false
            }
        }
    }
    val initialKnownIds = remember(chatId) { visibleMessages.mapTo(HashSet()) { it.id } }
    val animatedOnceIds = remember(chatId) { HashSet<String>() }

    val chatIsRtl = GhostTheme.isRtl
    val renderItems = remember(visibleMessages, strings.todayLabel, strings.yesterdayLabel, chatIsRtl) {
        buildChatRenderItems(visibleMessages, strings.todayLabel, strings.yesterdayLabel, chatIsRtl)
    }
    val currentRenderItems by rememberUpdatedState(renderItems)
    val listState = key(chatId) {
        rememberLazyListState(
            initialFirstVisibleItemIndex = (renderItems.size - 1).coerceAtLeast(0)
        )
    }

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

    // Smart auto-scroll + unread count while scrolled up
    var lastSeenCount by remember(chatId) { mutableIntStateOf(visibleMessages.size) }
    var unseenWhileScrolledUp by remember(chatId) { mutableIntStateOf(0) }
    var didInitialAnchor by remember(chatId) { mutableStateOf(false) }

    val isNearBottom by remember(chatId) {
        derivedStateOf {
            val total = currentRenderItems.size
            if (total == 0) true
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 3
            }
        }
    }

    LaunchedEffect(isNearBottom) {
        if (isNearBottom) unseenWhileScrolledUp = 0
    }

    val imeDensity = LocalDensity.current
    val imeInsets = WindowInsets.ime
    LaunchedEffect(chatId, imeInsets, imeDensity) {
        snapshotFlow { imeInsets.getBottom(imeDensity) > 0 }
            .distinctUntilChanged()
            .collect { imeOpen ->
                if (imeOpen && isNearBottom && currentRenderItems.isNotEmpty()) {
                    listState.scrollToItem(currentRenderItems.lastIndex)
                }
            }
    }

    LaunchedEffect(chatId, visibleMessages.size, renderItems.size) {
        if (renderItems.isNotEmpty()) {
            val added = (visibleMessages.size - lastSeenCount).coerceAtLeast(0)
            lastSeenCount = visibleMessages.size
            val latest = visibleMessages.lastOrNull()
            if (!didInitialAnchor) {
                didInitialAnchor = true
                listState.scrollToItem(renderItems.lastIndex)
                unseenWhileScrolledUp = 0
            } else if (isNearBottom || (added > 0 && latest?.isOutgoing == true)) {
                listState.animateScrollToItem(renderItems.lastIndex)
                unseenWhileScrolledUp = 0
            } else if (added > 0) {
                unseenWhileScrolledUp += added
            }
        }
    }

    // Floating sticky date pill visibility while scrolling
    var showFloatingDate by remember(chatId) { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && currentRenderItems.isNotEmpty()) {
            showFloatingDate = true
        } else if (showFloatingDate) {
            delay(1200L)
            showFloatingDate = false
        }
    }
    val topVisibleDayLabel by remember(chatId) {
        derivedStateOf {
            val items = currentRenderItems
            val idx = listState.firstVisibleItemIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            items.getOrNull(idx)?.dayLabel.orEmpty()
        }
    }

    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(1000L)
            highlightedMessageId = null
        }
    }

    fun jumpToMessage(targetId: String) {
        val targetIndex = renderItems.indexOfFirst { item ->
            when (item) {
                is ChatRenderItem.SingleBubble -> item.message.id == targetId
                is ChatRenderItem.AlbumCluster -> item.messages.any { it.id == targetId }
                is ChatRenderItem.DateSeparator -> false
            }
        }
        if (targetIndex >= 0) {
            scope.launch {
                listState.animateScrollToItem(targetIndex)
                highlightedMessageId = targetId
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            returnToAttachmentSheet = false
            onSendMedia(uris, "", false)
        } else if (returnToAttachmentSheet) {
            returnToAttachmentSheet = false
            showAttachmentSheet = true
        }
    }

    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val dismissThresholdPx = with(density) { 92.dp.toPx() }
    val edgeDragOffset = remember(chatId) { Animatable(0f) }
    var crossedBackThreshold by remember(chatId) { mutableStateOf(false) }

    BackHandler(
        enabled = contextMenuMessage != null || inChatSearchOpen || (mediaViewerItems.isEmpty() && !showAttachmentSheet &&
            !showPollDialog && !showScheduleDialog && !showScheduledQueueSheet && !showQuickReactionsSheet &&
            !showIntroduceDialog && !showTtlSheet && !showPeerInfoSheet && messageInfoTarget == null && !showClearBothConfirm)
    ) {
        when {
            contextMenuMessage != null -> contextMenuMessage = null
            inChatSearchOpen -> {
                inChatSearchOpen = false
                inChatSearchQuery = ""
                inChatMatchCursor = 0
            }
            else -> onBack()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = palette.chatBackground,
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.navigationBars),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.tap()
                                    showPeerInfoSheet = true
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = !avatarBase64.isNullOrBlank() && !isSelfChat) {
                                        haptics.tap()
                                        showPeerAvatarViewer = true
                                    }
                            ) {
                                AvatarView(
                                    title = chatTitle,
                                    seed = chatId,
                                    avatarBase64 = avatarBase64,
                                    isGroup = isGroup,
                                    isSavedMessages = isSelfChat,
                                    isVerifiedRing = false,
                                    size = 38.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = chatTitle,
                                        color = palette.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!isGroup && !isSelfChat && isVerified) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = AppIcons.VerifiedUser,
                                            contentDescription = null,
                                            tint = palette.connected,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = chatSubtitle,
                                        color = palette.textSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (disappearingTtlSeconds != null) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(palette.accentSoft)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Icon(
                                                AppIcons.Hourglass,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = formatShortTtl(disappearingTtlSeconds, strings),
                                                color = palette.accent,
                                                style = TabularMonoStyle.copy(fontSize = 10.sp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = {
                                haptics.tap()
                                showOverflow = true
                            }) {
                                Icon(Icons.Default.MoreVert, contentDescription = strings.moreOptionsLabel, tint = palette.textPrimary)
                            }
                            DropdownMenu(
                                expanded = showOverflow,
                                onDismissRequest = { showOverflow = false },
                                modifier = Modifier.background(palette.surfaceElevated)
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.searchInChatAction, color = palette.textPrimary) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.textPrimary) },
                                    onClick = {
                                        haptics.tap()
                                        showOverflow = false
                                        inChatSearchOpen = true
                                    }
                                )
                                if (!isGroup && !isSelfChat) {
                                    DropdownMenuItem(
                                        text = { Text(strings.safetyCodeAction, color = palette.textPrimary) },
                                        leadingIcon = { Icon(AppIcons.VerifiedUser, contentDescription = null, tint = palette.connected) },
                                        onClick = { haptics.tap(); showOverflow = false; onOpenSafetyCode() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.disappearingTimerAction, color = palette.textPrimary) },
                                        leadingIcon = { Icon(AppIcons.Hourglass, contentDescription = null, tint = palette.accent) },
                                        onClick = { haptics.tap(); showOverflow = false; showTtlSheet = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.introduceContactAction, color = palette.textPrimary) },
                                        leadingIcon = { Icon(AppIcons.Handshake, contentDescription = null, tint = palette.accent) },
                                        onClick = { haptics.tap(); showOverflow = false; showIntroduceDialog = true }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(strings.clearHistory, color = palette.textPrimary) },
                                    leadingIcon = { Icon(ExtraIcons.DeleteOutline, contentDescription = null, tint = palette.textSecondary) },
                                    onClick = { haptics.tick(); showOverflow = false; onClearHistory() }
                                )
                                if (!isGroup && !isSelfChat && !isMessageRequest && !isOutgoingRequestPending) {
                                    DropdownMenuItem(
                                        text = { Text(strings.clearForBothAction, color = palette.error) },
                                        onClick = { haptics.heavy(); showOverflow = false; showClearBothConfirm = true }
                                    )
                                }
                                val destructive = destructiveChatAction(isGroup = isGroup, isSelfChat = isSelfChat)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = when (destructive) {
                                                ChatDestructiveAction.LEAVE_GROUP -> strings.leaveGroupAction
                                                ChatDestructiveAction.TURN_OFF_SAVED_MESSAGES -> strings.turnOffSavedMessagesAction
                                                ChatDestructiveAction.DELETE_CONTACT -> strings.deleteContactAction
                                            },
                                            color = palette.error
                                        )
                                    },
                                    onClick = {
                                        haptics.heavy()
                                        showOverflow = false
                                        when (destructive) {
                                            ChatDestructiveAction.TURN_OFF_SAVED_MESSAGES -> showTurnOffSavedMessagesConfirm = true
                                            else -> onDeleteOrLeaveChat()
                                        }
                                    }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = palette.frostedBar
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.chatBackground)
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            ) {
                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)

                // In-Chat Search Bar
                AnimatedVisibility(
                    visible = inChatSearchOpen,
                    enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.frostedBar)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.surface,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .border(0.75.dp, palette.divider, RoundedCornerShape(18.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = inChatSearchQuery,
                                    onValueChange = {
                                        inChatSearchQuery = it
                                        inChatMatchCursor = 0
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        textDirection = TextDirection.Content
                                    ),
                                    cursorBrush = SolidColor(palette.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        if (inChatSearchQuery.isEmpty()) {
                                            Text(strings.searchPlaceholder, color = palette.textTertiary, fontSize = 13.5.sp)
                                        }
                                        inner()
                                    }
                                )
                            }
                        }
                        if (inChatSearchQuery.isNotBlank()) {
                            val total = inChatSearchMatches.size
                            Text(
                                text = if (total == 0) "0/0" else "${(inChatMatchCursor.coerceIn(0, total - 1)) + 1}/$total",
                                color = palette.textSecondary,
                                style = TabularMonoStyle.copy(fontSize = 11.5.sp)
                            )
                            IconButton(
                                onClick = {
                                    if (total > 0) {
                                        haptics.tick()
                                        val nextIdx = (inChatMatchCursor - 1 + total) % total
                                        inChatMatchCursor = nextIdx
                                        jumpToMessage(inChatSearchMatches[nextIdx].id)
                                    }
                                },
                                enabled = total > 0,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = ExtraIcons.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = if (total > 0) palette.textPrimary else palette.textTertiary,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = 180f }
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (total > 0) {
                                        haptics.tick()
                                        val nextIdx = (inChatMatchCursor + 1) % total
                                        inChatMatchCursor = nextIdx
                                        jumpToMessage(inChatSearchMatches[nextIdx].id)
                                    }
                                },
                                enabled = total > 0,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = ExtraIcons.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = if (total > 0) palette.textPrimary else palette.textTertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                inChatSearchOpen = false
                                inChatSearchQuery = ""
                                inChatMatchCursor = 0
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.cancelBtn,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = keyChangedWarning && !isGroup,
                    enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
                ) {
                    Surface(
                        color = palette.errorSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = palette.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.keyChangedWarningText,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { haptics.tick(); onDismissKeyWarning() }) {
                                    Text(strings.dismissBtn, color = palette.textSecondary, fontSize = 12.sp)
                                }
                                TextButton(onClick = { haptics.tap(); onOpenSafetyCode() }) {
                                    Text(strings.verifyNowBtn, color = palette.error, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !isGroup && !isSelfChat && !isVerified && !keyChangedWarning &&
                        !isMessageRequest && !isOutgoingRequestPending && !isVerifyBannerDismissed,
                    enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
                ) {
                    Surface(
                        color = palette.connectingSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    AppIcons.Shield,
                                    contentDescription = null,
                                    tint = palette.connecting,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.unverifiedContactBannerText,
                                    color = palette.textPrimary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { haptics.tick(); onDismissVerifyBanner() }) {
                                    Text(
                                        text = strings.remindMeLaterBtn,
                                        color = palette.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                                TextButton(onClick = { haptics.tap(); onOpenSafetyCode() }) {
                                    Text(
                                        text = strings.verifySafetyNumberBtn,
                                        color = palette.accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    )
                                }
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
                        color = palette.errorSoft,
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
                    // Procedural Telegram-style Canvas Wallpaper
                    ChatWallpaperCanvas(
                        tint = palette.chatPatternTint,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (visibleMessages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = palette.frostedBar,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .widthIn(max = 310.dp)
                                    .border(0.75.dp, palette.divider, RoundedCornerShape(22.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    OwlyMascot(
                                        mood = if (isVerified) OwlyMood.VERIFIED else OwlyMood.LOCKED,
                                        size = 76.dp
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = strings.emptyChatMessagesTitle,
                                        color = palette.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = strings.emptyChatMessagesSubtitle,
                                        color = palette.textSecondary,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    if (!isGroup && !isSelfChat && !isVerified) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        FilledTonalButton(
                                            onClick = {
                                                haptics.tap()
                                                onOpenSafetyCode()
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = palette.accentSoft,
                                                contentColor = palette.accent
                                            )
                                        ) {
                                            Icon(AppIcons.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.safetyCodeAction, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 14.dp, bottom = 10.dp)
                        ) {
                            items(renderItems, key = { it.stableKey }) { item ->
                                when (item) {
                                    is ChatRenderItem.DateSeparator -> {
                                        DatePillRow(label = item.dayLabel)
                                    }
                                    is ChatRenderItem.AlbumCluster -> {
                                        val albumHighlighted = item.messages.any { it.id == highlightedMessageId }
                                        val albumAnimate = item.messages.firstOrNull()?.let {
                                            it.id !in initialKnownIds && animatedOnceIds.add(it.id)
                                        } ?: false
                                        val albumReactionTarget = item.messages.firstOrNull { !reactionsByMessageId[it.id].isNullOrEmpty() }
                                            ?: item.messages.first()
                                        MediaAlbumBubble(
                                            messages = item.messages,
                                            position = item.position,
                                            nowMs = nowMs,
                                            isHighlighted = albumHighlighted,
                                            animateEntrance = albumAnimate,
                                            reactions = reactionsByMessageId[albumReactionTarget.id].orEmpty(),
                                            onToggleReaction = { emoji -> onReactMessage(albumReactionTarget, emoji) },
                                            onReplyToMessage = { replyingTo = it },
                                            onOpenImage = { msg, bytes, title -> openMedia(msg, isVideo = false, bytes, title) },
                                            onLongPressMenu = { msg -> contextMenuMessage = msg }
                                        )
                                    }
                                    is ChatRenderItem.SingleBubble -> {
                                        val msg = item.message
                                        val msgPollId = msg.resolvedPollId()
                                        val shouldAnimate = msg.id !in initialKnownIds && animatedOnceIds.add(msg.id)
                                        val msgPlayback = if (msg.content is MessageContent.AudioNote && playbackState.activeMessageId == msg.id) {
                                            playbackState
                                        } else {
                                            PlaybackState()
                                        }
                                        MessageBubble(
                                            message = msg,
                                            position = item.position,
                                            replyTargetMessage = msg.replyToId?.let { messagesById[it] },
                                            playbackState = msgPlayback,
                                            nowMs = nowMs,
                                            isHighlighted = highlightedMessageId == msg.id,
                                            animateEntrance = shouldAnimate,
                                            onManualDecrypt = { onManualDecrypt(msg) },
                                            onAudioPlayPause = onAudioPlayPause,
                                            onAudioSeek = onAudioSeek,
                                            onReplyToMessage = { replyingTo = it },
                                            onLongPressMenu = { contextMenuMessage = it },
                                            onJumpToMessage = ::jumpToMessage,
                                            onFileClick = { clicked ->
                                                val fileContent = clicked.content as? MessageContent.FileMedia
                                                val doc = fileContent?.let { fc ->
                                                    resolveInAppDocument(
                                                        filename = fc.filename,
                                                        mimeType = fc.mimeType,
                                                        bytes = fc.dataBytes,
                                                        allowSave = clicked.isOutgoing || fc.allowSave
                                                    )
                                                }
                                                if (doc != null) {
                                                    activeDocument = doc
                                                } else {
                                                    messageInfoTarget = clicked
                                                }
                                            },
                                            onAcceptIntroduction = onAcceptIntroduction,
                                            pollResult = msgPollId?.let { pollResults[it] } ?: PollResult(emptyMap(), 0),
                                            votedOptionId = msgPollId?.let { localPollVotesByPollId[it] },
                                            onPollVote = onPollVote,
                                            reactions = reactionsByMessageId[msg.id].orEmpty(),
                                            onToggleReaction = { emoji -> onReactMessage(msg, emoji) },
                                            onOpenImage = { bytes, title -> openMedia(msg, isVideo = false, bytes, title) },
                                            onOpenVideo = { bytes, title -> openMedia(msg, isVideo = true, bytes, title) }
                                        )
                                    }
                                }
                            }
                        }

                        // Floating Sticky Date Pill while scrolling
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showFloatingDate && topVisibleDayLabel.isNotBlank(),
                            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.88f, animationSpec = GhostSprings.snappy()),
                            exit = fadeOut(tween(220)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp)
                        ) {
                            DateHeaderBadge(label = topVisibleDayLabel)
                        }

                        // Scroll-to-Bottom FAB with Unread Badge
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isNearBottom,
                            enter = scaleIn(initialScale = 0.6f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(150)),
                            exit = scaleOut(targetScale = 0.6f) + fadeOut(tween(120)),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(14.dp)
                        ) {
                            Box(contentAlignment = Alignment.TopCenter) {
                                Surface(
                                    onClick = {
                                        haptics.tap()
                                        scope.launch {
                                            if (renderItems.isNotEmpty()) {
                                                listState.animateScrollToItem(renderItems.lastIndex)
                                            }
                                            unseenWhileScrolledUp = 0
                                        }
                                    },
                                    shape = CircleShape,
                                    color = palette.surfaceElevated,
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .padding(top = if (unseenWhileScrolledUp > 0) 8.dp else 0.dp)
                                        .size(44.dp)
                                        .border(0.75.dp, palette.divider, CircleShape)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = ExtraIcons.KeyboardArrowDown,
                                            contentDescription = strings.scrollToBottomLabel,
                                            tint = palette.textPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                if (unseenWhileScrolledUp > 0) {
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                            .padding(horizontal = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (unseenWhileScrolledUp > 99) "99+" else unseenWhileScrolledUp.toString(),
                                            color = palette.accentText,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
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
                                    text = "${strings.replyPrefix} ${if (target.isOutgoing) strings.youLabel else (target.senderAlias ?: chatTitle)}",
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = target.previewText(strings.attachmentFallbackLabel),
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

                if (scheduledMessages.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.accentSoft)
                            .clickable {
                                haptics.tap()
                                showScheduledQueueSheet = true
                            }
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Hourglass,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${strings.scheduleQueueTitle} (${scheduledMessages.size})",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = ExtraIcons.KeyboardArrowDown,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                val canCompose = (!isMessageRequest || canReplyToMessageRequest) &&
                    (!isOutgoingRequestPending || canSendUnverified)
                HorizontalDivider(color = palette.divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                if (canCompose) {
                    ChatComposerBar(
                        inputText = inputText,
                        onInputChange = { inputText = it },
                        isRecordingAudio = isRecordingAudio,
                        recordElapsedMs = recordElapsedMs,
                        isRecordingPaused = isRecordingPaused,
                        onAttachClick = {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            showAttachmentSheet = true
                        },
                        onMicClick = onMicClick,
                        onSendClick = {
                            val toSend = inputText
                            val replyId = replyingTo?.id
                            inputText = ""
                            replyingTo = null
                            onSendMessage(toSend, replyId)
                        },
                        onScheduleClick = {
                            if (inputText.isNotBlank()) {
                                prefilledScheduleMs = activeDetectedSchedule?.targetMs
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                showScheduleDialog = true
                            }
                        },
                        detectedSchedule = activeDetectedSchedule,
                        onAcceptDetectedSchedule = { targetMs ->
                            if (inputText.isNotBlank()) {
                                prefilledScheduleMs = targetMs
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                showScheduleDialog = true
                            }
                        },
                        onDismissDetectedSchedule = {
                            dismissedSuggestionMatch = activeDetectedSchedule?.matchedText
                        },
                        showScheduleHint = showScheduleLongPressHint,
                        onDismissScheduleHint = ::dismissScheduleHint,
                        onStopRecording = onStopRecording,
                        onCancelRecording = onCancelRecording,
                        onPauseRecording = onPauseRecording,
                        onResumeRecording = onResumeRecording
                    )
                } else {
                    Text(
                        text = if (isOutgoingRequestPending) strings.waitingForContactAcceptance else strings.requestReplyDisabled,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.frostedBar)
                            .navigationBarsPadding()
                            .padding(16.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Telegram-style interactive edge swipe-back strip (constrained above composer bar so Attach button is never covered)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .padding(top = 68.dp, bottom = 112.dp)
                .width(24.dp)
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = mediaViewerItems.isEmpty() && contextMenuMessage == null &&
                        !showAttachmentSheet && !showPollDialog && !showScheduleDialog &&
                        !showScheduledQueueSheet && !showIntroduceDialog && !showTtlSheet &&
                        !showPeerInfoSheet && messageInfoTarget == null && !showClearBothConfirm,
                    state = rememberDraggableState { delta ->
                        val directional = if (isRtl) -delta else delta
                        val next = (edgeDragOffset.value + directional).coerceIn(0f, screenWidthPx)
                        if (!crossedBackThreshold && next >= dismissThresholdPx) {
                            crossedBackThreshold = true
                            haptics.detent()
                        } else if (crossedBackThreshold && next < dismissThresholdPx * 0.85f) {
                            crossedBackThreshold = false
                        }
                        scope.launch { edgeDragOffset.snapTo(next) }
                    },
                    onDragStopped = { velocity ->
                        val directionalVel = if (isRtl) -velocity else velocity
                        crossedBackThreshold = false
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

        // Telegram-style Long-Press Bubble Context Menu Overlay
        androidx.compose.animation.AnimatedVisibility(
            visible = contextMenuMessage != null,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(130))
        ) {
            contextMenuMessage?.let { targetMsg ->
                MessageContextMenuOverlay(
                    message = targetMsg,
                    replyTargetMessage = targetMsg.replyToId?.let { messagesById[it] },
                    quickReactions = quickReactions,
                    selectedReaction = localReactionEmoji(messages, targetMsg),
                    playbackState = playbackState,
                    nowMs = nowMs,
                    onDismiss = { contextMenuMessage = null },
                    onReact = { emoji ->
                        contextMenuMessage = null
                        onReactMessage(targetMsg, emoji)
                    },
                    onCustomizeReactions = {
                        contextMenuMessage = null
                        showQuickReactionsSheet = true
                    },
                    onReply = {
                        contextMenuMessage = null
                        replyingTo = targetMsg
                    },
                    onCopy = {
                        val copyable = extractCopyableText(targetMsg)
                        contextMenuMessage = null
                        if (!copyable.isNullOrBlank()) {
                            onCopyText(strings.copyAction, copyable)
                            onShowToast(strings.copiedNotice)
                        }
                    },
                    onInfo = {
                        contextMenuMessage = null
                        messageInfoTarget = targetMsg
                    },
                    onDelete = {
                        contextMenuMessage = null
                        onDeleteMessage(targetMsg.id)
                    }
                )
            }
        }

        if (mediaViewerItems.isNotEmpty()) {
            MediaViewerDialog(
                items = mediaViewerItems,
                initialIndex = mediaViewerStartIndex,
                onShowToast = { msg, _ -> onShowToast(msg) },
                onDismiss = { mediaViewerItems = emptyList() }
            )
        }

        if (showPeerAvatarViewer && !avatarBase64.isNullOrBlank()) {
            com.ghostkey.app.ui.components.AvatarViewerOverlay(
                avatarBase64 = avatarBase64,
                title = chatTitle,
                subtitle = peerFingerprint.takeIf { it.isNotBlank() }?.chunked(4)?.take(5)?.joinToString(" "),
                isVerified = isVerified,
                onDismiss = { showPeerAvatarViewer = false }
            )
        }

        activeDocument?.let { doc ->
            InAppDocumentViewerOverlay(
                document = doc,
                onCopyText = { label, text ->
                    onCopyText(label, text)
                    onShowToast(strings.copiedNotice)
                },
                onShowToast = { msg, _ -> onShowToast(msg) },
                onDismiss = { activeDocument = null }
            )
        }

        if (showScheduleDialog && inputText.isNotBlank()) {
            ScheduleMessageDialog(
                persistEncrypted = persistScheduledMessages,
                ephemeralMode = ephemeralMode,
                initialTargetMs = prefilledScheduleMs,
                onSchedule = { scheduledAtMs ->
                    val toSend = inputText
                    val replyId = replyingTo?.id
                    inputText = ""
                    replyingTo = null
                    prefilledScheduleMs = null
                    showScheduleDialog = false
                    onScheduleMessage(toSend, replyId, scheduledAtMs)
                    onShowToast(strings.scheduledQueuedNotice)
                },
                onDismiss = {
                    prefilledScheduleMs = null
                    showScheduleDialog = false
                }
            )
        }

        if (showScheduledQueueSheet) {
            ScheduledMessagesSheet(
                messages = scheduledMessages,
                onSendNow = { id ->
                    onSendScheduledMessageNow(id)
                    if (scheduledMessages.size <= 1) showScheduledQueueSheet = false
                },
                onCancel = { id ->
                    onCancelScheduledMessage(id)
                    if (scheduledMessages.size <= 1) showScheduledQueueSheet = false
                },
                onDismiss = { showScheduledQueueSheet = false }
            )
        }
    }

    if (showAttachmentSheet) {
        AttachmentPickerSheet(
            onDismiss = { showAttachmentSheet = false },
            onSendMedia = onSendMedia,
            canShareContacts = !isGroup && !isMessageRequest && !isOutgoingRequestPending,
            canCreatePoll = !isMessageRequest && !isOutgoingRequestPending,
            onOpenFiles = {
                returnToAttachmentSheet = true
                showAttachmentSheet = false
                MainActivity.isExternalPickerActive = true
                filePicker.launch("*/*")
            },
            onOpenContacts = {
                showAttachmentSheet = false
                if (!isGroup) {
                    returnToAttachmentSheet = true
                    showIntroduceDialog = true
                }
            },
            onOpenVoice = {
                returnToAttachmentSheet = false
                showAttachmentSheet = false
                onMicClick()
            },
            onOpenPoll = {
                returnToAttachmentSheet = true
                showAttachmentSheet = false
                showPollDialog = true
            }
        )
    }

    if (showPollDialog) {
        PollCreateDialog(
            onDismiss = {
                showPollDialog = false
                if (returnToAttachmentSheet) {
                    returnToAttachmentSheet = false
                    showAttachmentSheet = true
                }
            },
            onCreate = { question, options ->
                returnToAttachmentSheet = false
                showPollDialog = false
                onSendPoll(question, options)
            }
        )
    }

    if (showPeerInfoSheet) {
        PeerInfoSheet(
            chatTitle = chatTitle,
            chatSubtitle = chatSubtitle,
            chatId = chatId,
            avatarBase64 = avatarBase64,
            isGroup = isGroup,
            isSelfChat = isSelfChat,
            isVerified = isVerified,
            peerDropId = peerDropId,
            peerFingerprint = peerFingerprint,
            disappearingTtlSeconds = disappearingTtlSeconds,
            sharedMediaCount = visibleMessages.count {
                it.content is MessageContent.ImageMedia ||
                    (it.content is MessageContent.FileMedia && it.content.mimeType.startsWith("video/", ignoreCase = true))
            },
            sharedDocsCount = visibleMessages.count {
                it.content is MessageContent.FileMedia && !it.content.mimeType.startsWith("video/", ignoreCase = true)
            },
            sharedAudioCount = visibleMessages.count { it.content is MessageContent.AudioNote },
            onOpenSafetyCode = {
                showPeerInfoSheet = false
                onOpenSafetyCode()
            },
            onOpenTimer = {
                showPeerInfoSheet = false
                showTtlSheet = true
            },
            onIntroduce = {
                showPeerInfoSheet = false
                showIntroduceDialog = true
            },
            onClearHistory = {
                showPeerInfoSheet = false
                onClearHistory()
            },
            onCopyText = { label, value ->
                onCopyText(label, value)
                onShowToast(strings.copiedNotice)
            },
            onOpenAvatar = {
                if (!avatarBase64.isNullOrBlank()) {
                    showPeerInfoSheet = false
                    showPeerAvatarViewer = true
                }
            },
            onDismiss = { showPeerInfoSheet = false }
        )
    }

    messageInfoTarget?.let { msg ->
        MessageDetailsSheet(
            message = msg,
            onDismiss = { messageInfoTarget = null }
        )
    }

    if (showTtlSheet) {
        DisappearingTimerSheet(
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
            onDismiss = {
                showIntroduceDialog = false
                if (returnToAttachmentSheet) {
                    returnToAttachmentSheet = false
                    showAttachmentSheet = true
                }
            },
            onIntroduce = { contact ->
                returnToAttachmentSheet = false
                showIntroduceDialog = false
                onIntroduceContact(contact)
            }
        )
    }

    if (showClearBothConfirm) {
        GhostDialogCard(
            onDismiss = { showClearBothConfirm = false },
            title = strings.clearForBothConfirmTitle,
            body = strings.clearForBothConfirmBody,
            confirmText = strings.clearForBothAction,
            cancelText = strings.cancelBtn,
            onConfirm = {
                showClearBothConfirm = false
                onClearForBoth()
            },
            isDestructive = true
        )
    }

    if (showTurnOffSavedMessagesConfirm) {
        GhostDialogCard(
            onDismiss = { showTurnOffSavedMessagesConfirm = false },
            title = strings.turnOffSavedMessagesConfirmTitle,
            body = strings.turnOffSavedMessagesConfirmBody,
            confirmText = strings.turnOffSavedMessagesAction,
            cancelText = strings.cancelBtn,
            onConfirm = {
                showTurnOffSavedMessagesConfirm = false
                onTurnOffSavedMessages()
            },
            isDestructive = false
        )
    }

    if (showQuickReactionsSheet) {
        QuickReactionsEditorSheet(
            currentReactions = quickReactions,
            onSave = { updated ->
                onUpdateQuickReactions(updated)
                onShowToast(strings.quickReactionsSavedNotice)
            },
            onReset = {
                onResetQuickReactions()
                onShowToast(strings.quickReactionsSavedNotice)
            },
            onDismiss = { showQuickReactionsSheet = false }
        )
    }
}

@Composable
private fun ChatWallpaperCanvas(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clipToBounds()
            .drawWithCache {
            val step = 88.dp.toPx()
            val stroke = Stroke(width = 1.dp.toPx())
            onDrawBehind {
                val cols = (size.width / step).toInt() + 2
                val rows = (size.height / step).toInt() + 2
                for (row in 0..rows) {
                    val rowOffset = if (row % 2 == 0) 0f else step * 0.5f
                    for (col in -1..cols) {
                        val cx = col * step + rowOffset
                        val cy = row * step
                        when ((row * 3 + col).mod(4)) {
                            0 -> {
                                drawCircle(tint, radius = 9.dp.toPx(), center = Offset(cx, cy), style = stroke)
                                drawCircle(tint, radius = 4.8.dp.toPx(), center = Offset(cx, cy), style = stroke)
                            }
                            1 -> {
                                val w = 10.dp.toPx()
                                val h = 7.8.dp.toPx()
                                drawArc(
                                    color = tint,
                                    startAngle = 180f,
                                    sweepAngle = 180f,
                                    useCenter = false,
                                    topLeft = Offset(cx - w * 0.3f, cy - h * 0.9f),
                                    size = Size(w * 0.6f, h * 0.9f),
                                    style = stroke
                                )
                                drawRoundRect(
                                    color = tint,
                                    topLeft = Offset(cx - w / 2f, cy - h * 0.35f),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                                    style = stroke
                                )
                            }
                            2 -> {
                                drawCircle(tint, radius = 4.dp.toPx(), center = Offset(cx - 4.5.dp.toPx(), cy), style = stroke)
                                drawLine(tint, Offset(cx - 0.5.dp.toPx(), cy), Offset(cx + 7.dp.toPx(), cy), strokeWidth = stroke.width)
                                drawLine(tint, Offset(cx + 4.5.dp.toPx(), cy), Offset(cx + 4.5.dp.toPx(), cy + 2.5.dp.toPx()), strokeWidth = stroke.width)
                            }
                            else -> {
                                drawCircle(tint, radius = 3.8.dp.toPx(), center = Offset(cx - 3.8.dp.toPx(), cy), style = stroke)
                                drawCircle(tint, radius = 3.8.dp.toPx(), center = Offset(cx + 3.8.dp.toPx(), cy), style = stroke)
                            }
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun DatePillRow(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        DateHeaderBadge(label = label)
    }
}

@Composable
private fun DateHeaderBadge(label: String) {
    val palette = GhostTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.surfaceElevated,
        shadowElevation = 2.dp,
        modifier = Modifier.border(0.75.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun MessageContextMenuOverlay(
    message: ChatMessage,
    replyTargetMessage: ChatMessage?,
    quickReactions: List<String>,
    selectedReaction: String?,
    playbackState: PlaybackState,
    nowMs: Long,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onCustomizeReactions: () -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val copyableText = remember(message) { extractCopyableText(message) }
    val isOut = message.isOutgoing

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = if (isOut) Alignment.End else Alignment.Start
        ) {
            if (message.isDecrypted) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = palette.surfaceElevated,
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .border(0.75.dp, palette.divider, RoundedCornerShape(28.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        quickReactions.forEach { emoji ->
                            val isSelected = selectedReaction == emoji
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) palette.accent.copy(alpha = 0.18f) else Color.Transparent
                                    )
                                    .then(
                                        if (isSelected) Modifier.border(1.dp, palette.accent, CircleShape) else Modifier
                                    )
                                    .clickable {
                                        haptics.confirm()
                                        onReact(emoji)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceVariant)
                                .clickable {
                                    haptics.tap()
                                    onCustomizeReactions()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = strings.customizeReactionsAction,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Non-interactive preview of the selected bubble
            MessageBubble(
                message = message,
                position = BubblePosition.SINGLE,
                replyTargetMessage = replyTargetMessage,
                playbackState = playbackState,
                nowMs = nowMs,
                isInteractive = false,
                onManualDecrypt = {}
            )

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.surfaceElevated,
                shadowElevation = 14.dp,
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 250.dp)
                    .border(0.75.dp, palette.divider, RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    ContextMenuActionRow(
                        icon = ExtraIcons.Reply,
                        label = strings.replyPrefix,
                        tint = palette.textPrimary,
                        onClick = { haptics.tap(); onReply() }
                    )
                    if (!copyableText.isNullOrBlank()) {
                        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                        ContextMenuActionRow(
                            icon = AppIcons.ContentCopy,
                            label = strings.copyAction,
                            tint = palette.textPrimary,
                            onClick = { haptics.confirm(); onCopy() }
                        )
                    }
                    HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                    ContextMenuActionRow(
                        icon = ExtraIcons.InfoOutline,
                        label = strings.messageInfoAction,
                        tint = palette.accent,
                        onClick = { haptics.tap(); onInfo() }
                    )
                    HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                    ContextMenuActionRow(
                        icon = ExtraIcons.DeleteOutline,
                        label = strings.deleteMessageAction,
                        tint = palette.error,
                        onClick = { haptics.heavy(); onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = label, color = tint, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PeerInfoSheet(
    chatTitle: String,
    chatSubtitle: String,
    chatId: String,
    avatarBase64: String?,
    isGroup: Boolean,
    isSelfChat: Boolean,
    isVerified: Boolean,
    peerDropId: String,
    peerFingerprint: String,
    disappearingTtlSeconds: Long?,
    sharedMediaCount: Int = 0,
    sharedDocsCount: Int = 0,
    sharedAudioCount: Int = 0,
    onOpenSafetyCode: () -> Unit,
    onOpenTimer: () -> Unit,
    onIntroduce: () -> Unit,
    onClearHistory: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onOpenAvatar: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.peerInfoTitle,
        headerIcon = AppIcons.VerifiedUser,
        headerIconTint = if (isVerified) palette.connected else palette.accent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surfaceVariant.copy(alpha = 0.6f))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !avatarBase64.isNullOrBlank() && !isSelfChat) {
                        haptics.tap()
                        onOpenAvatar()
                    }
            ) {
                AvatarView(
                    title = chatTitle,
                    seed = chatId,
                    avatarBase64 = avatarBase64,
                    isGroup = isGroup,
                    isSavedMessages = isSelfChat,
                    isVerifiedRing = false,
                    size = 58.dp
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chatTitle,
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = chatSubtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                if (!isGroup && !isSelfChat) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isVerified) palette.connectedSoft else palette.connectingSoft
                    ) {
                        Text(
                            text = if (isVerified) strings.peerVerifiedBadge else strings.peerUnverifiedBadge,
                            color = if (isVerified) palette.connected else palette.connecting,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        if (sharedMediaCount > 0 || sharedDocsCount > 0 || sharedAudioCount > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(strings.attachmentGallery, sharedMediaCount, palette.accent),
                    Triple(strings.fileFilterDocs, sharedDocsCount, palette.connected),
                    Triple(strings.fileFilterAudio, sharedAudioCount, palette.owlyAmber)
                ).forEach { (label, count, tint) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surface)
                            .border(0.75.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = count.toString(),
                            color = if (count > 0) tint else palette.textTertiary,
                            style = TabularMonoStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (peerFingerprint.isNotBlank() || peerDropId.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (peerDropId.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.confirm()
                                onCopyText(strings.dropIdLabel, peerDropId)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.dropIdLabel, color = palette.textSecondary, fontSize = 11.sp)
                            Text(peerDropId, color = palette.textPrimary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(AppIcons.ContentCopy, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    }
                }
                if (peerFingerprint.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.confirm()
                                onCopyText(strings.fingerprintLabel, peerFingerprint)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.fingerprintLabel, color = palette.textSecondary, fontSize = 11.sp)
                            Text(peerFingerprint.chunked(4).joinToString(" "), color = palette.textPrimary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, maxLines = 2)
                        }
                        Icon(AppIcons.ContentCopy, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (!isGroup && !isSelfChat) {
            SettingsActionRow(
                icon = AppIcons.VerifiedUser,
                title = strings.safetyCodeAction,
                onClick = onOpenSafetyCode,
                iconTint = palette.connected
            )
            SettingsDivider()
            SettingsActionRow(
                icon = AppIcons.Hourglass,
                title = strings.disappearingTimerAction,
                subtitle = disappearingTtlSeconds?.let { formatShortTtl(it, strings) } ?: strings.timerOff,
                onClick = onOpenTimer,
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsActionRow(
                icon = AppIcons.Handshake,
                title = strings.introduceContactAction,
                onClick = onIntroduce,
                iconTint = palette.accent
            )
            SettingsDivider()
        }
        SettingsActionRow(
            icon = ExtraIcons.DeleteOutline,
            title = strings.clearHistory,
            onClick = onClearHistory,
            iconTint = palette.error,
            titleColor = palette.error
        )
    }
}

@Composable
private fun MessageDetailsSheet(
    message: ChatMessage,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings

    val sigLabel = when (message.signatureStatus) {
        SignatureStatus.VERIFIED -> strings.signatureVerified
        else -> strings.signatureUnverified
    }
    val sigColor = if (message.signatureStatus == SignatureStatus.VERIFIED) palette.connected else palette.textSecondary
    val transportLabel = when (message.deliveryState) {
        DeliveryState.DELIVERED_E2EE -> strings.transportDeliveredE2ee
        DeliveryState.DELIVERED_LAN -> strings.transportLanMesh
        DeliveryState.RELAYED_BLE_MESH -> strings.transportBleMesh
        DeliveryState.QUEUED -> strings.transportQueued
        DeliveryState.FAILED -> strings.transportFailed
        DeliveryState.SENT_RELAY, DeliveryState.NONE -> strings.transportTorRelay
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.messageDetailsTitle,
        headerIcon = ExtraIcons.InfoOutline,
        headerIconTint = palette.accent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DetailRow(strings.signatureLabel, sigLabel, sigColor)
            if (!message.signerFingerprint.isNullOrBlank()) {
                DetailRow(strings.fingerprintLabel, message.signerFingerprint.chunked(4).joinToString(" "), palette.textPrimary)
            }
            DetailRow(strings.transportLabel, transportLabel, palette.accent)
            val content = message.content
            if (content is MessageContent.FileMedia) {
                DetailRow(strings.attachmentFiles, content.filename.ifBlank { strings.attachmentFallbackLabel }, palette.textPrimary)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color) {
    val palette = GhostTheme.colors
    Column {
        Text(text = label, color = palette.textSecondary, fontSize = 11.5.sp)
        Text(text = value, color = valueColor, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    }
}

private fun buildChatRenderItems(
    messages: List<ChatMessage>,
    todayLabel: String,
    yesterdayLabel: String,
    isRtl: Boolean
): List<ChatRenderItem> {
    if (messages.isEmpty()) return emptyList()
    val out = ArrayList<ChatRenderItem>(messages.size + 4)
    val todayCal = Calendar.getInstance()
    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val msgCal = Calendar.getInstance()

    val todayKey = todayCal.get(Calendar.YEAR) * 1000 + todayCal.get(Calendar.DAY_OF_YEAR)
    val yesterdayKey = yesterdayCal.get(Calendar.YEAR) * 1000 + yesterdayCal.get(Calendar.DAY_OF_YEAR)

    fun dayKeyAndLabel(ts: Long): Pair<Int, String> {
        msgCal.timeInMillis = ts
        val key = msgCal.get(Calendar.YEAR) * 1000 + msgCal.get(Calendar.DAY_OF_YEAR)
        val label = when (key) {
            todayKey -> todayLabel
            yesterdayKey -> yesterdayLabel
            else -> GhostKeyUtils.formatLocalizedDateSeparator(ts, isRtl)
        }
        return key to label
    }

    fun sameSenderCluster(a: ChatMessage, b: ChatMessage): Boolean {
        if (a.isOutgoing != b.isOutgoing) return false
        if (a.senderAlias != b.senderAlias || a.signerFingerprint != b.signerFingerprint) return false
        if (abs(a.timestamp - b.timestamp) > 180_000L) return false
        return dayKeyAndLabel(a.timestamp).first == dayKeyAndLabel(b.timestamp).first
    }

    // Group consecutive pure ImageMedia from the same sender within 90s on the same day into albums
    val rawEntries = mutableListOf<RawEntry>()
    var i = 0
    while (i < messages.size) {
        val m = messages[i]
        if (m.content is MessageContent.ImageMedia && m.replyToId == null) {
            val batch = mutableListOf(m)
            var j = i + 1
            while (j < messages.size && batch.size < 10) {
                val next = messages[j]
                if (next.content is MessageContent.ImageMedia &&
                    next.replyToId == null &&
                    next.isOutgoing == m.isOutgoing &&
                    next.senderAlias == m.senderAlias &&
                    next.signerFingerprint == m.signerFingerprint &&
                    abs(next.timestamp - m.timestamp) <= 90_000L &&
                    dayKeyAndLabel(next.timestamp).first == dayKeyAndLabel(m.timestamp).first
                ) {
                    batch.add(next)
                    j++
                } else break
            }
            if (batch.size >= 2) {
                rawEntries += RawEntry.Album(batch)
                i = j
                continue
            }
        }
        rawEntries += RawEntry.One(m)
        i++
    }

    var prevDayKey = Int.MIN_VALUE
    for (idx in rawEntries.indices) {
        val entry = rawEntries[idx]
        val (dayKey, dayLabel) = dayKeyAndLabel(entry.lead.timestamp)
        if (dayKey != prevDayKey) {
            prevDayKey = dayKey
            out += ChatRenderItem.DateSeparator("day_$dayKey", dayLabel)
        }
        val prevSame = idx > 0 && sameSenderCluster(rawEntries[idx - 1].lead, entry.lead)
        val nextSame = idx < rawEntries.lastIndex && sameSenderCluster(entry.lead, rawEntries[idx + 1].lead)
        val pos = when {
            !prevSame && !nextSame -> BubblePosition.SINGLE
            !prevSame && nextSame -> BubblePosition.FIRST
            prevSame && nextSame -> BubblePosition.MIDDLE
            else -> BubblePosition.LAST
        }
        when (entry) {
            is RawEntry.One -> out += ChatRenderItem.SingleBubble(entry.lead, pos, dayLabel)
            is RawEntry.Album -> out += ChatRenderItem.AlbumCluster(entry.msgs, pos, dayLabel)
        }
    }
    return out
}

private fun extractCopyableText(message: ChatMessage): String? = when (val c = message.content) {
    is MessageContent.Text -> c.text
    is MessageContent.Poll -> c.question
    is MessageContent.ContactIntro -> "${c.alias} (${c.dropId})"
    else -> null
}
