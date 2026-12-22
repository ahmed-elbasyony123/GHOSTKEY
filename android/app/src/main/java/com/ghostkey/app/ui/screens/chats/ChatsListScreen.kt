package com.ghostkey.app.ui.screens.chats

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.data.ChatFolder
import com.ghostkey.app.data.ChatFolderCodec
import com.ghostkey.app.data.ChatSummary
import com.ghostkey.app.data.ContactRequest
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.AvatarView
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.OwlyMascot
import com.ghostkey.app.ui.components.OwlyMood
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.components.SegmentedPillToggle
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.staggeredEntrance
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.statusColor
import com.ghostkey.app.util.GhostKeyUtils
import kotlinx.coroutines.launch
import kotlin.math.abs

private sealed interface ChatFolderSelection {
    data object All : ChatFolderSelection
    data object Private : ChatFolderSelection
    data object Groups : ChatFolderSelection
    data class Custom(val folderId: String) : ChatFolderSelection
}

/**
 * Telegram-authentic Chats Home:
 * - Calm brand header + live interactive Tor/Arti status pill
 * - Morphing inline search bar (zero vertical list jump)
 * - Folder tabs with unread badge counters
 * - Compact 1-line Contact Requests banner opening a dedicated review sheet
 * - Swipeable chat rows (Pin/Mute on start swipe, Archive/Unarchive on end swipe) with detent haptics
 * - Staggered FAB Speed-Dial overlay
 */
@Composable
fun ChatsListScreen(
    chats: List<ChatSummary>,
    relayStatus: RelayStatus,
    contactRequests: List<ContactRequest> = emptyList(),
    chatFolders: List<ChatFolder> = emptyList(),
    onSelectChat: (ChatSummary) -> Unit,
    onNewDirectChat: () -> Unit,
    onQuickPairClick: () -> Unit = {},
    onPairContactQr: () -> Unit,
    onNewGroupChat: () -> Unit,
    onAcceptContactRequest: (String) -> Unit = {},
    onDeclineContactRequest: (String) -> Unit = {},
    onOpenContactRequest: (String) -> Unit = {},
    onOpenSecurityDiagnostics: () -> Unit,
    onTogglePinChats: (Set<String>) -> Unit,
    onToggleMuteChats: (Set<String>) -> Unit,
    onToggleArchiveChats: (Set<String>) -> Unit,
    onClearChatsHistory: (Set<String>) -> Unit,
    onDeleteChats: (Set<String>) -> Unit,
    onCreateFolder: (name: String, chatIds: Set<String>) -> Unit = { _, _ -> },
    onUpdateFolder: (folderId: String, name: String, chatIds: Set<String>) -> Unit = { _, _, _ -> },
    onDeleteFolder: (folderId: String) -> Unit = {},
    onToggleChatsInFolder: (folderId: String, chatIds: Set<String>, include: Boolean) -> Unit = { _, _, _ -> }
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val fabInteraction = remember { MutableInteractionSource() }

    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<ChatFolderSelection>(ChatFolderSelection.All) }
    var viewingArchived by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showSelectionMenu by remember { mutableStateOf(false) }
    var showFabMenu by remember { mutableStateOf(false) }
    var showRequestsSheet by remember { mutableStateOf(false) }
    var showManageFoldersSheet by remember { mutableStateOf(false) }
    var editingFolderTarget by remember { mutableStateOf<ChatFolder?>(null) }
    var showCreateFolderSheet by remember { mutableStateOf(false) }
    var preselectedFolderChatIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAddToFolderSheet by remember { mutableStateOf(false) }

    val inSelectionMode = selectedIds.isNotEmpty()

    BackHandler(enabled = showFabMenu || inSelectionMode || viewingArchived || searchActive) {
        when {
            showFabMenu -> showFabMenu = false
            inSelectionMode -> selectedIds = emptySet()
            searchActive -> {
                searchActive = false
                searchQuery = ""
            }
            viewingArchived -> viewingArchived = false
        }
    }

    val archivedChats = remember(chats) { chats.filter { it.isArchived } }
    val activeChats = remember(chats) { chats.filterNot { it.isArchived } }
    val hasPrivate = remember(activeChats) { activeChats.any { !it.isGroup } }
    val hasGroups = remember(activeChats) { activeChats.any { it.isGroup } }
    val showTypeFilters = hasPrivate && hasGroups
    val showFolderStrip = !viewingArchived && activeChats.isNotEmpty()

    val foldersById = remember(chatFolders) { chatFolders.associateBy { it.id } }

    LaunchedEffect(showTypeFilters, chatFolders) {
        when (val cur = selectedFolder) {
            ChatFolderSelection.Private, ChatFolderSelection.Groups -> {
                if (!showTypeFilters) selectedFolder = ChatFolderSelection.All
            }
            is ChatFolderSelection.Custom -> {
                if (cur.folderId !in foldersById) selectedFolder = ChatFolderSelection.All
            }
            ChatFolderSelection.All -> Unit
        }
    }

    LaunchedEffect(archivedChats.isEmpty(), viewingArchived) {
        if (viewingArchived && archivedChats.isEmpty()) {
            viewingArchived = false
        }
    }

    val baseList = if (viewingArchived) archivedChats else activeChats
    val visibleChats = remember(baseList, selectedFolder, foldersById, searchQuery, viewingArchived) {
        baseList.filter { chat ->
            val matchesFilter = if (viewingArchived) true else when (val cur = selectedFolder) {
                ChatFolderSelection.All -> true
                ChatFolderSelection.Private -> !chat.isGroup
                ChatFolderSelection.Groups -> chat.isGroup
                is ChatFolderSelection.Custom -> chat.chatId in (foldersById[cur.folderId]?.chatIds ?: emptySet())
            }
            val matchesSearch = if (searchQuery.isBlank()) true else {
                chat.title.contains(searchQuery, ignoreCase = true) ||
                    chat.lastMessageText.contains(searchQuery, ignoreCase = true)
            }
            matchesFilter && matchesSearch
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Scaffold(
            containerColor = palette.background,
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.navigationBars)
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                AnimatedContent(
                    targetState = inSelectionMode,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "ChatsTopBar"
                ) { selecting ->
                    if (selecting) {
                        SelectionTopBar(
                            selectedCount = selectedIds.size,
                            showMenu = showSelectionMenu,
                            onToggleMenu = { showSelectionMenu = it },
                            onClearSelection = { haptics.tick(); selectedIds = emptySet() },
                            onPin = {
                                haptics.confirm()
                                onTogglePinChats(selectedIds)
                                selectedIds = emptySet()
                            },
                            onMute = {
                                haptics.tick()
                                onToggleMuteChats(selectedIds)
                                selectedIds = emptySet()
                            },
                            onAddToFolder = {
                                haptics.tap()
                                showAddToFolderSheet = true
                            },
                            onArchive = {
                                haptics.tick()
                                onToggleArchiveChats(selectedIds)
                                selectedIds = emptySet()
                            },
                            onClearHistory = {
                                haptics.heavy()
                                onClearChatsHistory(selectedIds)
                                selectedIds = emptySet()
                            },
                            onDelete = {
                                haptics.heavy()
                                onDeleteChats(selectedIds)
                                selectedIds = emptySet()
                            },
                            onSelectAll = {
                                haptics.tap()
                                selectedIds = visibleChats.map { it.chatId }.toSet()
                            }
                        )
                    } else {
                        HomeTopBar(
                            relayStatus = relayStatus,
                            viewingArchived = viewingArchived,
                            archivedCount = archivedChats.size,
                            showSearchButton = chats.isNotEmpty(),
                            searchActive = searchActive,
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            onBackFromArchive = { haptics.tap(); viewingArchived = false },
                            onStatusPillClick = { haptics.tap(); onOpenSecurityDiagnostics() },
                            onToggleSearch = {
                                haptics.tap()
                                searchActive = !searchActive
                                if (!searchActive) searchQuery = ""
                            }
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showFolderStrip && !inSelectionMode && !searchActive,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                ) {
                    ChatFoldersStrip(
                        activeChats = activeChats,
                        showTypeFilters = showTypeFilters,
                        chatFolders = chatFolders,
                        selected = selectedFolder,
                        onSelect = {
                            haptics.tick()
                            selectedFolder = it
                        },
                        onLongPressFolder = { folder ->
                            haptics.heavy()
                            editingFolderTarget = folder
                        },
                        onManageFolders = {
                            haptics.tap()
                            if (chatFolders.isEmpty()) {
                                preselectedFolderChatIds = emptySet()
                                showCreateFolderSheet = true
                            } else {
                                showManageFoldersSheet = true
                            }
                        }
                    )
                }

                AnimatedVisibility(
                    visible = contactRequests.isNotEmpty() && !inSelectionMode && !viewingArchived,
                    enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                ) {
                    CompactContactRequestsPill(
                        requests = contactRequests,
                        onClick = {
                            haptics.tap()
                            showRequestsSheet = true
                        }
                    )
                }

                AnimatedVisibility(
                    visible = !viewingArchived && archivedChats.isNotEmpty() && !inSelectionMode && !searchActive,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                ) {
                    ArchivedFolderRow(
                        archivedChats = archivedChats,
                        onClick = {
                            haptics.tap()
                            viewingArchived = true
                        }
                    )
                }

                val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                if (!viewingArchived && !searchActive && activeChats.isEmpty()) {
                    EmptyChatsState(
                        onQuickPair = onQuickPairClick,
                        onScanQr = onPairContactQr,
                        onAddContact = onNewDirectChat
                    )
                } else if (visibleChats.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp)
                            .padding(bottom = navBottomPad + 120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchActive) strings.noSearchResultsTitle else strings.noChatsInFilterTitle,
                            color = palette.textSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = navBottomPad + 164.dp)
                    ) {
                        items(visibleChats, key = { it.chatId }) { chat ->
                            val isSelected = chat.chatId in selectedIds
                            SwipeableChatRow(
                                chat = chat,
                                isSelected = isSelected,
                                swipeEnabled = !inSelectionMode,
                                onPinOrMute = {
                                    haptics.confirm()
                                    onTogglePinChats(setOf(chat.chatId))
                                },
                                onArchiveToggle = {
                                    haptics.confirm()
                                    onToggleArchiveChats(setOf(chat.chatId))
                                },
                                onClick = {
                                    if (inSelectionMode) {
                                        haptics.tick()
                                        selectedIds = if (isSelected) selectedIds - chat.chatId else selectedIds + chat.chatId
                                    } else {
                                        haptics.tap()
                                        onSelectChat(chat)
                                    }
                                },
                                onLongClick = {
                                    haptics.heavy()
                                    selectedIds = if (isSelected) selectedIds - chat.chatId else selectedIds + chat.chatId
                                }
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = palette.divider.copy(alpha = 0.45f),
                                modifier = Modifier.padding(start = 76.dp, end = 16.dp)
                            )
                        }
                        if (!viewingArchived && !searchActive && visibleChats.all { it.isSelfChat }) {
                            item(key = "owly_quickstart_card") {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = palette.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 18.dp)
                                        .border(0.75.dp, palette.divider.copy(alpha = 0.8f), RoundedCornerShape(22.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        OwlyMascot(
                                            mood = OwlyMood.WAVING,
                                            size = 92.dp
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = strings.emptyChatsTitle,
                                            color = palette.textPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = strings.emptyChatsSubtitle,
                                            color = palette.textSecondary,
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    haptics.confirm()
                                                    onQuickPairClick()
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = palette.accent,
                                                    contentColor = palette.accentText
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 46.dp)
                                            ) {
                                                Icon(AppIcons.Handshake, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(strings.quickPairAction, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    haptics.tap()
                                                    onPairContactQr()
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 46.dp)
                                            ) {
                                                Icon(AppIcons.QrCodeScanner, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(strings.scanQrButton, color = palette.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Subtle dismiss backdrop when FAB action sheet is open
        androidx.compose.animation.AnimatedVisibility(
            visible = showFabMenu,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showFabMenu = false }
                    )
            )
        }

        // Bottom-End FAB + Compact Elevated Action Card above NavigationIsland
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 92.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showFabMenu,
                    enter = scaleIn(initialScale = 0.88f, animationSpec = GhostSprings.snappy()) + fadeIn(tween(150)),
                    exit = scaleOut(targetScale = 0.90f) + fadeOut(tween(110))
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.surfaceElevated,
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .widthIn(min = 215.dp, max = 265.dp)
                            .border(0.75.dp, palette.divider, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            FabMenuRow(
                                label = strings.newDirectChat,
                                icon = AppIcons.PersonAdd,
                                iconTint = palette.accent,
                                onClick = { haptics.tap(); showFabMenu = false; onNewDirectChat() }
                            )
                            FabMenuRow(
                                label = strings.quickPairAction,
                                icon = AppIcons.Handshake,
                                iconTint = palette.accent,
                                onClick = { haptics.tap(); showFabMenu = false; onQuickPairClick() }
                            )
                            FabMenuRow(
                                label = strings.scanQrPair,
                                icon = AppIcons.QrCodeScanner,
                                iconTint = palette.connected,
                                onClick = { haptics.tap(); showFabMenu = false; onPairContactQr() }
                            )
                            FabMenuRow(
                                label = strings.newEncryptedGroup,
                                icon = AppIcons.GroupAdd,
                                iconTint = palette.textSecondary,
                                onClick = { haptics.tap(); showFabMenu = false; onNewGroupChat() }
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !inSelectionMode && !viewingArchived && chats.isNotEmpty(),
                    enter = scaleIn(initialScale = 0.6f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(180)),
                    exit = scaleOut(targetScale = 0.6f) + fadeOut(tween(140))
                ) {
                    val fabRotation by animateFloatAsState(
                        targetValue = if (showFabMenu) 45f else 0f,
                        animationSpec = GhostSprings.Bouncy,
                        label = "FabRotation"
                    )
                    FloatingActionButton(
                        onClick = {
                            haptics.tap()
                            showFabMenu = !showFabMenu
                        },
                        interactionSource = fabInteraction,
                        containerColor = palette.accent,
                        contentColor = palette.accentText,
                        shape = CircleShape,
                        modifier = Modifier.pressBounce(fabInteraction, pressedScale = 0.90f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = strings.addContactBtn,
                            modifier = Modifier.graphicsLayer { rotationZ = fabRotation }
                        )
                    }
                }
            }
        }
    }

    if (showRequestsSheet) {
        ContactRequestsSheet(
            requests = contactRequests,
            onOpen = {
                showRequestsSheet = false
                onOpenContactRequest(it)
            },
            onAccept = {
                onAcceptContactRequest(it)
                if (contactRequests.size <= 1) showRequestsSheet = false
            },
            onDecline = {
                onDeclineContactRequest(it)
                if (contactRequests.size <= 1) showRequestsSheet = false
            },
            onDismiss = { showRequestsSheet = false }
        )
    }

    if (showManageFoldersSheet) {
        ManageChatFoldersSheet(
            folders = chatFolders,
            onCreateNew = {
                showManageFoldersSheet = false
                preselectedFolderChatIds = emptySet()
                showCreateFolderSheet = true
            },
            onEditFolder = { folder ->
                showManageFoldersSheet = false
                editingFolderTarget = folder
            },
            onDeleteFolder = { folderId ->
                onDeleteFolder(folderId)
            },
            onDismiss = { showManageFoldersSheet = false }
        )
    }

    if (showCreateFolderSheet) {
        ChatFolderEditorSheet(
            existingFolder = null,
            allChats = activeChats,
            initialSelectedIds = preselectedFolderChatIds,
            onSave = { name, chatIds ->
                onCreateFolder(name, chatIds)
                preselectedFolderChatIds = emptySet()
                selectedIds = emptySet()
            },
            onDismiss = {
                showCreateFolderSheet = false
                preselectedFolderChatIds = emptySet()
            }
        )
    }

    editingFolderTarget?.let { target ->
        ChatFolderEditorSheet(
            existingFolder = target,
            allChats = activeChats,
            onSave = { name, chatIds ->
                onUpdateFolder(target.id, name, chatIds)
            },
            onDelete = {
                onDeleteFolder(target.id)
            },
            onDismiss = { editingFolderTarget = null }
        )
    }

    if (showAddToFolderSheet && selectedIds.isNotEmpty()) {
        AddToFolderSheet(
            folders = chatFolders,
            selectedChatIds = selectedIds,
            onToggleFolder = { folderId, include ->
                onToggleChatsInFolder(folderId, selectedIds, include)
                showAddToFolderSheet = false
                selectedIds = emptySet()
            },
            onCreateFolderWithSelected = {
                showAddToFolderSheet = false
                preselectedFolderChatIds = selectedIds
                showCreateFolderSheet = true
            },
            onDismiss = { showAddToFolderSheet = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatFoldersStrip(
    activeChats: List<ChatSummary>,
    showTypeFilters: Boolean,
    chatFolders: List<ChatFolder>,
    selected: ChatFolderSelection,
    onSelect: (ChatFolderSelection) -> Unit,
    onLongPressFolder: (ChatFolder) -> Unit,
    onManageFolders: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings

    val allUnread = remember(activeChats) { activeChats.sumOf { it.unreadCount } }
    val privateUnread = remember(activeChats) { activeChats.filter { !it.isGroup }.sumOf { it.unreadCount } }
    val groupUnread = remember(activeChats) { activeChats.filter { it.isGroup }.sumOf { it.unreadCount } }
    val unreadByChatId = remember(activeChats) { activeChats.associate { it.chatId to it.unreadCount } }

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 24.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "folder_all") {
                FolderTabPill(
                    label = strings.segmentAll,
                    unreadCount = allUnread,
                    isSelected = selected == ChatFolderSelection.All,
                    onClick = { onSelect(ChatFolderSelection.All) }
                )
            }
            if (showTypeFilters) {
                item(key = "folder_private") {
                    FolderTabPill(
                        label = strings.segmentPrivate,
                        unreadCount = privateUnread,
                        isSelected = selected == ChatFolderSelection.Private,
                        onClick = { onSelect(ChatFolderSelection.Private) }
                    )
                }
                item(key = "folder_groups") {
                    FolderTabPill(
                        label = strings.segmentGroup,
                        unreadCount = groupUnread,
                        isSelected = selected == ChatFolderSelection.Groups,
                        onClick = { onSelect(ChatFolderSelection.Groups) }
                    )
                }
            }
            items(chatFolders, key = { "custom_${it.id}" }) { folder ->
                val folderUnread = folder.chatIds.sumOf { unreadByChatId[it] ?: 0 }
                FolderTabPill(
                    label = folder.name,
                    unreadCount = folderUnread,
                    isSelected = selected == ChatFolderSelection.Custom(folder.id),
                    onClick = { onSelect(ChatFolderSelection.Custom(folder.id)) },
                    onLongClick = { onLongPressFolder(folder) }
                )
            }
            if (chatFolders.size < ChatFolderCodec.MAX_CHAT_FOLDERS || chatFolders.isNotEmpty()) {
                item(key = "folder_manage_btn") {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceVariant)
                            .then(
                                if (!palette.isDark) Modifier.border(0.75.dp, palette.divider, CircleShape)
                                else Modifier
                            )
                            .clickable(onClick = onManageFolders),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (chatFolders.isEmpty()) Icons.Default.Add else ExtraIcons.Folder,
                            contentDescription = strings.chatFoldersManageAction,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(32.dp)
                .height(44.dp)
                .background(
                    Brush.horizontalGradient(
                        if (isRtl) listOf(palette.background, Color.Transparent)
                        else listOf(Color.Transparent, palette.background)
                    )
                )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderTabPill(
    label: String,
    unreadCount: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val palette = GhostTheme.colors
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) palette.accent else palette.surfaceVariant,
        animationSpec = tween(180),
        label = "FolderTabBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) palette.accentText else palette.textSecondary,
        animationSpec = tween(180),
        label = "FolderTabFg"
    )

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .then(
                if (!isSelected && !palette.isDark) {
                    Modifier.border(0.75.dp, palette.divider, RoundedCornerShape(18.dp))
                } else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (unreadCount > 0) {
            val badgeBg = if (isSelected) {
                if (palette.isDark) Color(0xFF0C1829) else Color.White.copy(alpha = 0.24f)
            } else {
                palette.textSecondary.copy(alpha = 0.14f)
            }
            val badgeText = if (isSelected) Color.White else palette.textSecondary
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeBg)
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                    color = badgeText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                )
            }
        }
    }
}

@Composable
private fun FabMenuRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun HomeTopBar(
    relayStatus: RelayStatus,
    viewingArchived: Boolean,
    archivedCount: Int,
    showSearchButton: Boolean,
    searchActive: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onBackFromArchive: () -> Unit,
    onStatusPillClick: () -> Unit,
    onToggleSearch: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val focusRequester = remember { FocusRequester() }
    val titleColor by animateColorAsState(
        targetValue = if (viewingArchived) palette.textPrimary else relayStatus.statusColor(palette),
        animationSpec = tween(300),
        label = "RelayTitleColor"
    )

    LaunchedEffect(searchActive) {
        if (searchActive) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    AnimatedContent(
        targetState = searchActive,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "HomeHeaderMorph"
    ) { searching ->
        if (searching) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.surface)
                    .border(0.75.dp, palette.divider, RoundedCornerShape(24.dp))
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleSearch, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backBtn, tint = palette.textPrimary)
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text(strings.searchPlaceholder, color = palette.textTertiary, fontSize = 14.5.sp)
                        }
                        inner()
                    }
                )
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancelBtn, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (viewingArchived) {
                    IconButton(onClick = onBackFromArchive) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backBtn, tint = palette.textPrimary)
                    }
                    Text(
                        text = "${strings.archivedHeader} ($archivedCount)",
                        color = palette.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    val statusTint = relayStatus.statusColor(palette)
                    val isRtl = GhostTheme.isRtl
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.chatsTitle,
                            color = palette.textPrimary,
                            fontSize = 29.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            onClick = onStatusPillClick,
                            shape = RoundedCornerShape(14.dp),
                            color = statusTint.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                            border = androidx.compose.foundation.BorderStroke(
                                0.75.dp,
                                statusTint.copy(alpha = if (palette.isDark) 0.42f else 0.35f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusTint)
                                )
                                Text(
                                    text = when (relayStatus) {
                                        RelayStatus.CONNECTED -> if (isRtl) "متصل" else "Tor"
                                        RelayStatus.BUILDING_CIRCUIT -> if (isRtl) "اتصال…" else "Sync…"
                                        else -> if (isRtl) "غير متصل" else "Offline"
                                    },
                                    color = statusTint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (showSearchButton) {
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = strings.searchPlaceholder,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionTopBar(
    selectedCount: Int,
    showMenu: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onPin: () -> Unit,
    onMute: () -> Unit,
    onAddToFolder: () -> Unit,
    onArchive: () -> Unit,
    onClearHistory: () -> Unit,
    onDelete: () -> Unit,
    onSelectAll: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClearSelection) {
            Icon(Icons.Default.Close, contentDescription = strings.cancelBtn, tint = palette.textPrimary)
        }
        Text(
            text = "$selectedCount ${strings.selectedCountSuffix}",
            color = palette.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onPin) {
            Icon(ExtraIcons.Pin, contentDescription = strings.pinAction, tint = palette.textPrimary)
        }
        IconButton(onClick = onMute) {
            Icon(ExtraIcons.NotificationsOff, contentDescription = strings.muteAction, tint = palette.textPrimary)
        }
        IconButton(onClick = onAddToFolder) {
            Icon(ExtraIcons.Folder, contentDescription = strings.chatFoldersAddToFolderAction, tint = palette.textPrimary)
        }
        IconButton(onClick = onArchive) {
            Icon(ExtraIcons.Archive, contentDescription = strings.archiveAction, tint = palette.textPrimary)
        }
        Box {
            IconButton(onClick = { haptics.tap(); onToggleMenu(true) }) {
                Icon(Icons.Default.MoreVert, contentDescription = strings.moreOptionsLabel, tint = palette.textPrimary)
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { onToggleMenu(false) },
                modifier = Modifier.background(palette.surfaceElevated)
            ) {
                DropdownMenuItem(
                    text = { Text(strings.selectAll, color = palette.textPrimary) },
                    onClick = { haptics.tap(); onToggleMenu(false); onSelectAll() }
                )
                DropdownMenuItem(
                    text = { Text(strings.clearHistory, color = palette.textPrimary) },
                    onClick = { haptics.tick(); onToggleMenu(false); onClearHistory() }
                )
                DropdownMenuItem(
                    text = { Text(strings.deleteChat, color = palette.error) },
                    onClick = { haptics.heavy(); onToggleMenu(false); onDelete() }
                )
            }
        }
    }
}

@Composable
private fun ArchivedFolderRow(
    archivedChats: List<ChatSummary>,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val previewNames = remember(archivedChats) {
        archivedChats.take(3).joinToString(", ") { it.title }
    }
    val unread = remember(archivedChats) { archivedChats.sumOf { it.unreadCount } }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(ExtraIcons.Archive, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.archivedHeader,
                    color = palette.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (previewNames.isNotBlank()) {
                    Text(
                        text = previewNames,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (unread > 0) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 22.dp, minHeight = 20.dp)
                        .clip(CircleShape)
                        .background(palette.textTertiary)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (unread > 99) "99+" else unread.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Text(
                    text = archivedChats.size.toString(),
                    color = palette.textTertiary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = palette.divider.copy(alpha = 0.45f),
            modifier = Modifier.padding(start = 82.dp)
        )
    }
}

@Composable
private fun CompactContactRequestsPill(
    requests: List<ContactRequest>,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val previewNames = remember(requests) { requests.take(2).joinToString(", ") { it.alias } }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = palette.accentSoft,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .border(0.75.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(AppIcons.PersonAdd, contentDescription = null, tint = palette.accent, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${strings.pendingRequestsChip} (${requests.size})",
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (previewNames.isNotBlank()) {
                    Text(
                        text = previewNames,
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.accent
            )
        }
    }
}

@Composable
private fun SwipeableChatRow(
    chat: ChatSummary,
    isSelected: Boolean,
    swipeEnabled: Boolean,
    onPinOrMute: () -> Unit,
    onArchiveToggle: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thresholdPx = with(density) { 64.dp.toPx() }
    val maxPullPx = with(density) { 86.dp.toPx() }
    val offsetX = remember(chat.chatId) { Animatable(0f) }
    var crossedDetent by remember(chat.chatId) { mutableStateOf(false) }

    val directionalOffset = if (isRtl) -offsetX.value else offsetX.value
    val isPinSwipe = directionalOffset > 0f
    val progress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxWidth()) {
        if (abs(offsetX.value) > 2f) {
            val bgColor = if (isPinSwipe) palette.accent else palette.textSecondary
            val icon = if (isPinSwipe) ExtraIcons.Pin else {
                if (chat.isArchived) ExtraIcons.Unarchive else ExtraIcons.Archive
            }
            val label = if (isPinSwipe) {
                if (chat.isPinned) strings.unpinAction else strings.pinAction
            } else {
                if (chat.isArchived) strings.unarchiveAction else strings.archiveAction
            }
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(bgColor.copy(alpha = 0.88f))
                    .padding(horizontal = 20.dp),
                horizontalArrangement = if (isPinSwipe) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        val s = 0.78f + progress * 0.28f
                        scaleX = s
                        scaleY = s
                    }
                ) {
                    Icon(
                        icon,
                        contentDescription = label,
                        tint = if (isPinSwipe) palette.accentText else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        label,
                        color = if (isPinSwipe) palette.accentText else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .background(palette.background)
                .then(
                    if (swipeEnabled) {
                        Modifier.draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { delta ->
                                val next = (offsetX.value + delta).coerceIn(-maxPullPx, maxPullPx)
                                if (!crossedDetent && abs(next) >= thresholdPx) {
                                    crossedDetent = true
                                    haptics.detent()
                                } else if (crossedDetent && abs(next) < thresholdPx * 0.85f) {
                                    crossedDetent = false
                                }
                                scope.launch { offsetX.snapTo(next) }
                            },
                            onDragStopped = {
                                val currentDirectional = if (isRtl) -offsetX.value else offsetX.value
                                val firePin = currentDirectional >= thresholdPx
                                val fireArchive = currentDirectional <= -thresholdPx
                                crossedDetent = false
                                scope.launch {
                                    if (firePin) onPinOrMute()
                                    else if (fireArchive) onArchiveToggle()
                                    offsetX.animateTo(0f, GhostSprings.Bouncy)
                                }
                            }
                        )
                    } else Modifier
                )
        ) {
            ChatSummaryRow(
                chat = chat,
                isSelected = isSelected,
                onClick = onClick,
                onLongClick = onLongClick
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatSummaryRow(
    chat: ChatSummary,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val rowBg by animateColorAsState(
        targetValue = if (isSelected) palette.selectionHighlight else Color.Transparent,
        animationSpec = tween(180),
        label = "ChatRowSelectionBg"
    )
    val chatTitle = if (chat.isSelfChat) strings.savedMessagesTitle else chat.title
    val preview = if (chat.isSelfChat && chat.lastMessageText == "Private notes") {
        strings.savedMessagesSubtitle
    } else {
        chat.lastMessageText
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            AvatarView(
                title = chatTitle,
                seed = chat.chatId,
                avatarBase64 = chat.avatarBase64,
                isGroup = chat.isGroup,
                isSavedMessages = chat.isSelfChat,
                isVerifiedRing = false,
                size = 52.dp
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = isSelected,
                enter = scaleIn(initialScale = 0.3f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(140)),
                exit = scaleOut(targetScale = 0.3f) + fadeOut(tween(120)),
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .border(1.5.dp, palette.background, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(12.dp))
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = chatTitle,
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (chat.keyChangedWarning) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.errorSoft
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = strings.keyChangedWarningText,
                                    tint = palette.error,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    } else if (!chat.isGroup && !chat.isSelfChat && chat.isVerified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(AppIcons.VerifiedUser, contentDescription = strings.peerVerifiedBadge, tint = palette.connected, modifier = Modifier.size(14.dp))
                    }
                    if (chat.isMuted) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(ExtraIcons.NotificationsOff, contentDescription = strings.muteAction, tint = palette.textTertiary, modifier = Modifier.size(13.dp))
                    }
                }
                if (chat.lastMessageTime > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = GhostKeyUtils.formatChatListTimestamp(
                            chat.lastMessageTime,
                            isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                        ),
                        color = if (chat.unreadCount > 0 && !chat.isMuted) palette.accent else palette.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isAttachmentPreview = preview.startsWith("\uD83D\uDCCE")
                if (isAttachmentPreview) {
                    val cleanName = remember(preview) { preview.removePrefix("\uD83D\uDCCE").trimStart() }
                    val dotIdx = cleanName.lastIndexOf('.')
                    val hasExt = dotIdx in 1 until cleanName.length - 1 && cleanName.length - dotIdx <= 8
                    val baseName = if (hasExt) cleanName.substring(0, dotIdx) else cleanName
                    val ext = if (hasExt) cleanName.substring(dotIdx) else ""
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.AttachFile,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = baseName,
                            color = palette.textSecondary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (ext.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.textSecondary.copy(alpha = 0.12f))
                                        .padding(horizontal = 4.dp, vertical = 0.5.dp)
                                ) {
                                    Text(
                                        text = ext,
                                        color = palette.textSecondary,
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
                } else {
                    Text(
                        text = preview,
                        color = palette.textSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (chat.isOutgoingRequestPending) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = palette.errorSoft
                    ) {
                        Text(
                            text = strings.unverifiedRequestBadge,
                            color = palette.error,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (chat.isPinned) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(ExtraIcons.Pin, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(14.dp))
                }
                if (chat.unreadCount > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (chat.isMuted) palette.textTertiary else palette.accent)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                            color = if (chat.isMuted) Color.White else palette.accentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactRequestsSheet(
    requests: List<ContactRequest>,
    onOpen: (String) -> Unit,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    GhostModalSheet(
        onDismiss = onDismiss,
        title = "${strings.messageRequestsTitle} (${requests.size})",
        headerIcon = AppIcons.Handshake,
        headerIconTint = palette.accent
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            requests.forEach { req ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.surface)
                        .border(0.75.dp, palette.divider, RoundedCornerShape(16.dp))
                        .clickable {
                            haptics.tap()
                            onOpen(req.dropId)
                        }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarView(
                            title = req.alias,
                            seed = req.dropId,
                            avatarBase64 = req.avatarBase64,
                            size = 42.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = req.alias,
                                color = palette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = req.fingerprint.chunked(4).take(4).joinToString(" ") + "...",
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                style = TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                            )
                        }
                        TextButton(onClick = {
                            haptics.tap()
                            onOpen(req.dropId)
                        }) {
                            Text(strings.openRequestBtn, color = palette.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptics.reject()
                                onDecline(req.dropId)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(strings.declineRequestBtn, color = palette.error, fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                haptics.confirm()
                                onAccept(req.dropId)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.connected, contentColor = palette.onConnected)
                        ) {
                            Text(strings.acceptRequestBtn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatsState(
    onQuickPair: () -> Unit,
    onScanQr: () -> Unit,
    onAddContact: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 32.dp)
            .padding(bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        OwlyMascot(
            mood = OwlyMood.WAVING,
            size = 112.dp,
            modifier = Modifier.staggeredEntrance(0)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = strings.emptyChatsTitle,
            color = palette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.staggeredEntrance(1)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.emptyChatsSubtitle,
            color = palette.textSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
            modifier = Modifier.staggeredEntrance(2)
        )
        Spacer(modifier = Modifier.height(24.dp))
        PrimaryActionButton(
            text = strings.quickPairAction,
            onClick = onQuickPair,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .staggeredEntrance(3)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .widthIn(max = 310.dp)
                .staggeredEntrance(3)
        ) {
            EmptySecondaryActionButton(
                icon = AppIcons.QrCodeScanner,
                label = strings.scanQrButton,
                onClick = { haptics.tap(); onScanQr() },
                modifier = Modifier.weight(1f)
            )
            EmptySecondaryActionButton(
                icon = AppIcons.PersonAdd,
                label = strings.addContactBtn,
                onClick = { haptics.tap(); onAddContact() },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EmptySecondaryActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        modifier = modifier
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
