package com.ghostkey.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ghostkey.app.AppNavScreen
import com.ghostkey.app.MainViewModel
import com.ghostkey.app.crypto.StandalonePgpEngine
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.components.AchievementOverlayHost
import com.ghostkey.app.ui.components.GhostToastHost
import com.ghostkey.app.ui.components.NavigationIsland
import com.ghostkey.app.ui.components.rememberGhostToastState
import com.ghostkey.app.ui.dialogs.*
import com.ghostkey.app.ui.motion.GhostBitmapCache
import com.ghostkey.app.ui.motion.rtlSlideSign
import com.ghostkey.app.ui.screens.chats.ChatViewScreen
import com.ghostkey.app.ui.screens.chats.ChatsListScreen
import com.ghostkey.app.ui.screens.profile.ProfileScreen
import com.ghostkey.app.ui.screens.settings.SettingsScreen
import com.ghostkey.app.ui.screens.share.ShareTargetScreen
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Root authenticated UI shell hosting Chats, Chat View, Profile, Settings,
 * frosted NavigationIsland, GhostToastHost, and modal security sheets/dialogs.
 */
@Composable
internal fun MainApp(
    viewModel: MainViewModel,
    onMicClick: () -> Unit,
    onEmergencyPanic: () -> Unit
) {
    val strings = GhostTheme.strings
    val state by viewModel.uiState.collectAsState()
    val summaries by viewModel.chatSummaries.collectAsState()
    val activeMessages by viewModel.activeChatMessages.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val easterEggAchievement by viewModel.easterEggAchievement.collectAsState()
    val toastState = rememberGhostToastState()
    val slideSign = rtlSlideSign()

    var showAddDirectChatDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showSafetyCodeDialog by remember { mutableStateOf(false) }
    var showNewIdentityConfirm by remember { mutableStateOf(false) }
    var showOfflineShareDialog by remember { mutableStateOf(false) }
    var isSettingsSubPage by remember { mutableStateOf(false) }

    LaunchedEffect(state.navScreen) {
        if (state.navScreen != AppNavScreen.SETTINGS) {
            isSettingsSubPage = false
        }
    }

    val unreadChatsCount = remember(summaries) {
        summaries.filterNot { it.isArchived || it.isMuted }.sumOf { it.unreadCount }
    }
    val torAlertDot = state.relayStatus == RelayStatus.ORBOT_NOT_RUNNING ||
        state.relayStatus == RelayStatus.TIMED_OUT ||
        state.relayStatus == RelayStatus.AUTH_FAILED

    BackHandler(enabled = state.navScreen != AppNavScreen.CHATS_LIST) {
        viewModel.navigateTo(AppNavScreen.CHATS_LIST)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.navScreen,
            transitionSpec = {
                when {
                    targetState == AppNavScreen.CHAT_VIEW && initialState != AppNavScreen.CHAT_VIEW -> {
                        (slideInHorizontally(tween(260)) { slideSign * it } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(260)) { -slideSign * (it / 4) } + fadeOut(tween(180)))
                    }
                    initialState == AppNavScreen.CHAT_VIEW && targetState != AppNavScreen.CHAT_VIEW -> {
                        (slideInHorizontally(tween(260)) { -slideSign * (it / 4) } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(260)) { slideSign * it } + fadeOut(tween(180)))
                    }
                    else -> {
                        (fadeIn(tween(200)) + scaleIn(initialScale = 0.985f, animationSpec = tween(200))) togetherWith
                            fadeOut(tween(150))
                    }
                }
            },
            label = "MainNavScreen"
        ) { screen ->
            when (screen) {
                AppNavScreen.CHATS_LIST -> {
                    ChatsListScreen(
                        chats = summaries,
                        relayStatus = state.relayStatus,
                        contactRequests = state.contactRequests,
                        chatFolders = state.chatFolders,
                        onSelectChat = { summary -> viewModel.selectChat(summary.chatId) },
                        onNewDirectChat = { showAddDirectChatDialog = true },
                        onQuickPairClick = { viewModel.openQuickPairDialog(0) },
                        onPairContactQr = { viewModel.setShowPairContactDialog(true) },
                        onNewGroupChat = { showCreateGroupDialog = true },
                        onAcceptContactRequest = viewModel::acceptContactRequest,
                        onDeclineContactRequest = viewModel::declineContactRequest,
                        onOpenContactRequest = viewModel::selectContactRequest,
                        onOpenSecurityDiagnostics = { viewModel.setShowSecurityDiagnostics(true) },
                        onTogglePinChats = viewModel::togglePinChats,
                        onToggleMuteChats = viewModel::toggleMuteChats,
                        onToggleArchiveChats = viewModel::toggleArchiveChats,
                        onClearChatsHistory = viewModel::clearChatsHistory,
                        onDeleteChats = viewModel::deleteChats,
                        onCreateFolder = viewModel::createChatFolder,
                        onUpdateFolder = viewModel::updateChatFolder,
                        onDeleteFolder = viewModel::deleteChatFolder,
                        onToggleChatsInFolder = viewModel::toggleChatsInFolder
                    )
                }
                AppNavScreen.CHAT_VIEW -> {
                    val activeGroup = state.activeChatGroup
                    val activeContact = state.activeChatContact
                    val activeChatId = activeGroup?.id ?: activeContact?.dropId ?: ""
                    val title = if (activeContact?.isSelfChat == true) {
                        strings.savedMessagesTitle
                    } else {
                        activeGroup?.name ?: activeContact?.alias ?: strings.encryptedChatDefaultTitle
                    }
                    val subtitle = if (activeGroup != null) {
                        "${activeGroup.members.size} ${strings.membersSuffix} · ${strings.groupSessionSubtitle}"
                    } else if (activeContact?.isSelfChat == true) {
                        strings.savedMessagesSubtitle
                    } else if (state.activeChatIsRequest) {
                        strings.unverifiedRequestNotice
                    } else if (activeContact?.outgoingRequestPending == true) {
                        strings.waitingForContactAcceptance
                    } else if (activeContact?.isVerified == true) {
                        "${strings.peerVerifiedBadge} · ${strings.directSessionSubtitle}"
                    } else {
                        strings.directSessionSubtitle
                    }
                    val otherContacts = remember(state.contacts, activeContact) {
                        state.contacts.filter { it.dropId != activeContact?.dropId && !it.isSelfChat }
                    }

                    val chatScheduled = remember(state.scheduledMessages, activeChatId) {
                        state.scheduledMessages.filter { it.chatId == activeChatId }
                    }

                    ChatViewScreen(
                        chatId = activeChatId,
                        chatTitle = title,
                        chatSubtitle = subtitle,
                        avatarBase64 = activeContact?.avatarBase64,
                        isGroup = activeGroup != null,
                        isSelfChat = activeContact?.isSelfChat == true,
                        isVerified = activeContact?.isVerified == true,
                        peerDropId = activeContact?.dropId.orEmpty(),
                        peerFingerprint = activeContact?.fingerprint.orEmpty(),
                        isMessageRequest = state.activeChatIsRequest,
                        canReplyToMessageRequest = state.allowUnverifiedMessages,
                        isOutgoingRequestPending = activeContact?.outgoingRequestPending == true,
                        canSendUnverified = activeContact?.remoteAllowsUnverifiedMessages == true,
                        keyChangedWarning = activeContact?.keyChangedWarning == true,
                        messages = activeMessages,
                        playbackState = playbackState,
                        isRecordingAudio = state.isRecordingAudio,
                        recordElapsedMs = state.recordElapsedMs,
                        isRecordingPaused = state.isRecordingPaused,
                        disappearingTtlSeconds = activeContact?.disappearingTtlSeconds,
                        availableContacts = otherContacts,
                        scheduledMessages = chatScheduled,
                        persistScheduledMessages = state.persistScheduledMessages,
                        ephemeralMode = state.ephemeralMode,
                        quickReactions = state.quickReactions,
                        isVerifyBannerDismissed = activeChatId in state.dismissedVerifyBannerChatIds,
                        onBack = { viewModel.navigateTo(AppNavScreen.CHATS_LIST) },
                        onSendMessage = viewModel::sendMessageToActiveChat,
                        onSendMedia = viewModel::sendMediaToActiveChat,
                        onScheduleMessage = viewModel::scheduleMessageForActiveChat,
                        onCancelScheduledMessage = viewModel::cancelScheduledMessage,
                        onSendScheduledMessageNow = viewModel::sendScheduledMessageNow,
                        onUpdateQuickReactions = viewModel::setQuickReactions,
                        onResetQuickReactions = viewModel::resetQuickReactions,
                        onDismissVerifyBanner = { viewModel.dismissVerifyBannerForChat(activeChatId) },
                        onSendPoll = viewModel::sendPollToActiveChat,
                        onPollVote = viewModel::voteInActivePoll,
                        onReactMessage = viewModel::reactToMessage,
                        onMicClick = onMicClick,
                        onStopRecording = viewModel::onStopAudioRecording,
                        onCancelRecording = viewModel::onCancelAudioRecording,
                        onPauseRecording = viewModel::onPauseAudioRecording,
                        onResumeRecording = viewModel::onResumeAudioRecording,
                        onAudioPlayPause = viewModel::toggleAudioPlayback,
                        onAudioSeek = viewModel::seekAudio,
                        onManualDecrypt = { msg ->
                            viewModel.decryptMessage(msg, msg.chatId.ifBlank { state.myPgpKeys?.dropId.orEmpty() })
                        },
                        onOpenSafetyCode = { showSafetyCodeDialog = true },
                        onAcceptMessageRequest = { activeContact?.dropId?.let(viewModel::acceptContactRequest) },
                        onDeclineMessageRequest = {
                            activeContact?.dropId?.let(viewModel::declineContactRequest)
                            viewModel.navigateTo(AppNavScreen.CHATS_LIST)
                        },
                        onDismissKeyWarning = {
                            activeContact?.dropId?.let(viewModel::clearKeyChangedWarning)
                        },
                        onSetDisappearingTimer = viewModel::setDisappearingTimerForActiveContact,
                        onIntroduceContact = { target ->
                            activeContact?.let { current -> viewModel.sendContactIntroduction(current, target) }
                        },
                        onAcceptIntroduction = viewModel::addIntroducedContact,
                        onDeleteMessage = viewModel::deleteMessage,
                        onCopyText = viewModel::copyToClipboard,
                        onShowToast = { msg -> toastState.show(msg) },
                        onClearHistory = {
                            if (activeChatId.isNotBlank()) viewModel.clearChatHistory(activeChatId)
                        },
                        onClearForBoth = {
                            activeContact?.let(viewModel::clearChatForBoth)
                        },
                        onDeleteOrLeaveChat = {
                            if (activeGroup != null) {
                                viewModel.leaveAndDeleteGroup(activeGroup.id)
                            } else if (activeContact != null && !activeContact.isSelfChat) {
                                // Saved Messages is a self-chat: deleting it would clear the notes
                                // under a "Delete Contact" label. Its own action is turn-off.
                                viewModel.deleteContact(activeContact.dropId)
                            }
                        },
                        onTurnOffSavedMessages = { viewModel.setSavedMessagesEnabled(false) }
                    )
                }
                AppNavScreen.SETTINGS -> {
                    SettingsScreen(
                        initialRelayUrl = state.relayServerUrl,
                        initialUseTorSocks = state.useTorSocks,
                        initialKeepAlive = state.keepAlive,
                        initialEphemeralMode = state.ephemeralMode,
                        initialLockEnabled = state.lockEnabled,
                        userAlias = state.userAlias,
                        myPgpKeys = state.myPgpKeys,
                        appPinConfigured = state.appPinConfigured,
                        duressPinConfigured = state.duressPinConfigured,
                        offlineBleMeshEnabled = state.offlineBleMeshEnabled,
                        offlineWifiDirectEnabled = state.offlineWifiDirectEnabled,
                        lanPeersCount = state.lanPeersCount,
                        blePeersCount = state.blePeersCount,
                        wifiDirectPeersCount = state.wifiDirectPeersCount,
                        allowContactRequests = state.allowContactRequests,
                        allowUnverifiedMessages = state.allowUnverifiedMessages,
                        scrambleKeypad = state.scrambleKeypad,
                        biometricUnlockEnabled = state.biometricUnlockEnabled,
                        backupRelayUrl = state.backupRelayUrl,
                        splitRoutingEnabled = state.splitRoutingEnabled,
                        e2eeReceiptsEnabled = state.e2eeReceiptsEnabled,
                        activeRelayUrl = state.activeRelayUrl,
                        relayInfo = state.relayInfo,
                        relayInfoLoading = state.relayInfoLoading,
                        language = state.language,
                        themeMode = state.themeMode,
                        relayStatus = state.relayStatus,
                        relayErrorDetail = state.relayErrorDetail,
                        relayFailureCategory = state.relayFailureCategory,
                        artiState = state.artiState,
                        persistScheduledMessages = state.persistScheduledMessages,
                        avatarPrivacy = state.avatarPrivacy,
                        contacts = state.contacts,
                        fontScale = state.fontScale,
                        useSystemFont = state.useSystemFont,
                        quickReactions = state.quickReactions,
                        savedMessagesEnabled = state.savedMessagesEnabled,
                        onLanguageChange = viewModel::setLanguage,
                        onThemeModeChange = viewModel::setThemeMode,
                        onFontScaleChange = viewModel::setFontScale,
                        onUseSystemFontChange = viewModel::setUseSystemFont,
                        onUpdateQuickReactions = viewModel::setQuickReactions,
                        onResetQuickReactions = viewModel::resetQuickReactions,
                        onToggleSavedMessages = viewModel::setSavedMessagesEnabled,
                        onToggleAllowContactRequests = viewModel::setAllowContactRequests,
                        onToggleAllowUnverifiedMessages = viewModel::setAllowUnverifiedMessages,
                        onToggleScrambleKeypad = viewModel::setScrambleKeypad,
                        onToggleBiometricUnlock = viewModel::setBiometricUnlockEnabled,
                        onTogglePersistScheduledMessages = viewModel::setPersistScheduledMessages,
                        onUpdateAvatarPrivacy = viewModel::updateAvatarPrivacy,
                        onBackupRelayUrlChange = viewModel::setBackupRelayUrl,
                        onToggleSplitRouting = viewModel::setSplitRoutingEnabled,
                        onToggleE2eeReceipts = viewModel::setE2eeReceiptsEnabled,
                        onRefreshRelayInfo = viewModel::refreshRelayInfo,
                        onOpenImportRelay = { viewModel.openImportRelayDialog() },
                        onOpenSecurityDiagnostics = {
                            viewModel.setShowSecurityDiagnostics(true)
                        },
                        onReconnectNow = viewModel::reconnectRelayNow,
                        onShowToast = { msg, isErr -> toastState.show(msg, isErr) },
                        onSaveSettings = viewModel::saveAllSettings,
                        onAutoSave = viewModel::onAutoSaveSettings,
                        onSetAppPin = viewModel::setAppPin,
                        onSetDuressPin = viewModel::setDuressPin,
                        onCopyKey = {
                            state.myPgpKeys?.let {
                                viewModel.copyToClipboard("Public Key", it.publicKeyArmored)
                                toastState.show(strings.copiedNotice)
                            }
                        },
                        onCopyText = { label, value ->
                            viewModel.copyToClipboard(label, value)
                            toastState.show(strings.copiedNotice)
                        },
                        onGenerateNewKey = { showNewIdentityConfirm = true },
                        onExportBackup = viewModel::exportEncryptedBackup,
                        onImportBackup = viewModel::importEncryptedBackup,
                        onToggleBleMesh = viewModel::setOfflineBleMeshEnabled,
                        onToggleWifiDirect = viewModel::setOfflineWifiDirectEnabled,
                        onOpenOfflineShare = { showOfflineShareDialog = true },
                        onSubPageActiveChange = { isSettingsSubPage = it }
                    )
                }
                AppNavScreen.PROFILE -> {
                    ProfileScreen(
                        userAlias = state.userAlias,
                        myAvatarBase64 = state.myAvatarBase64,
                        myPgpKeys = state.myPgpKeys,
                        avatarPrivacy = state.avatarPrivacy,
                        contacts = state.contacts,
                        onUpdateAvatarPrivacy = viewModel::updateAvatarPrivacy,
                        onShowToast = { msg -> toastState.show(msg) },
                        onSaveAlias = { newAlias -> viewModel.onAutoSaveSettings(state.relayServerUrl, newAlias) },
                        onPickAvatarUri = viewModel::setProfilePictureFromUri,
                        onCopyDropId = {
                            state.myPgpKeys?.dropId?.let {
                                viewModel.copyToClipboard("Drop ID", it)
                                toastState.show(strings.copiedNotice)
                            }
                        },
                        onCopyFingerprint = {
                            state.myPgpKeys?.fingerprint?.let {
                                viewModel.copyToClipboard("Fingerprint", it)
                                toastState.show(strings.copiedNotice)
                            }
                        },
                        onCopyPublicKey = {
                            state.myPgpKeys?.publicKeyArmored?.let {
                                viewModel.copyToClipboard("Public Key", it)
                                toastState.show(strings.copiedNotice)
                            }
                        },
                        onShowMyQr = { viewModel.setShowMyQrDialog(true) },
                        onQuickPair = { viewModel.openQuickPairDialog(0) },
                        onPairContactQr = { viewModel.setShowPairContactDialog(true) },
                        onEmergencyPanic = {
                            GhostBitmapCache.clear()
                            onEmergencyPanic()
                        }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = state.navScreen != AppNavScreen.CHAT_VIEW &&
                !(state.navScreen == AppNavScreen.SETTINGS && isSettingsSubPage),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val bg = GhostTheme.colors.background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to androidx.compose.ui.graphics.Color.Transparent,
                                0.35f to bg.copy(alpha = 0.84f),
                                0.72f to bg.copy(alpha = 0.98f),
                                1.0f to bg
                            )
                        )
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                NavigationIsland(
                    currentScreen = state.navScreen,
                    onSelect = viewModel::navigateTo,
                    unreadChatsCount = unreadChatsCount,
                    torAlertDot = torAlertDot
                )
            }
        }

        GhostToastHost(
            state = toastState,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        AchievementOverlayHost(
            event = easterEggAchievement,
            onConsumed = viewModel::consumeEasterEggAchievement
        )
    }

    if (showAddDirectChatDialog) {
        AddDirectChatDialog(
            onDismiss = { showAddDirectChatDialog = false },
            onAddContact = { contact ->
                showAddDirectChatDialog = false
                viewModel.addOrOpenContact(contact)
            }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            contacts = state.contacts.filterNot { it.isSelfChat },
            onDismiss = { showCreateGroupDialog = false },
            onCreateGroup = { group ->
                showCreateGroupDialog = false
                viewModel.createGroup(group)
            }
        )
    }

    if (showSafetyCodeDialog) {
        val myKeys = state.myPgpKeys
        val activeContact = state.activeChatContact
        val peerFp = activeContact?.fingerprint.orEmpty()
        SafetyCodeDialog(
            safetyNumber = if (myKeys != null && peerFp.isNotBlank()) {
                StandalonePgpEngine.generateSafetyCode(myKeys.fingerprint, peerFp)
            } else {
                strings.noPeerSelected
            },
            recipientFingerprint = peerFp,
            isPeerVerified = activeContact?.isVerified ?: false,
            onVerificationChanged = { verified ->
                activeContact?.let { viewModel.setContactVerified(it.dropId, verified) }
            },
            onDismiss = { showSafetyCodeDialog = false }
        )
    }

    if (state.showSecurityDiagnostics) {
        SecurityStatusDialog(
            relayStatus = state.relayStatus,
            artiState = state.artiState,
            lanPeersCount = state.lanPeersCount,
            blePeersCount = state.blePeersCount,
            wifiDirectPeersCount = state.wifiDirectPeersCount,
            isEphemeral = state.ephemeralMode,
            hasDuressPin = state.duressPinConfigured,
            myFingerprint = state.myPgpKeys?.fingerprint.orEmpty(),
            myDropId = state.myPgpKeys?.dropId.orEmpty(),
            relayErrorDetail = state.relayErrorDetail,
            activeRelayUrl = state.activeRelayUrl.ifBlank { state.relayServerUrl },
            backupRelayUrl = state.backupRelayUrl,
            relayInfo = state.relayInfo,
            relayInfoLoading = state.relayInfoLoading,
            onRefreshRelayInfo = viewModel::refreshRelayInfo,
            onDismiss = { viewModel.setShowSecurityDiagnostics(false) }
        )
    }

    if (showNewIdentityConfirm) {
        NewIdentityConfirmDialog(
            onDismiss = { showNewIdentityConfirm = false },
            onConfirm = {
                showNewIdentityConfirm = false
                viewModel.generateFreshKeys()
            }
        )
    }

    val myKeysForQr = state.myPgpKeys
    if (state.showMyQrDialog && myKeysForQr != null) {
        MyQrCodeDialog(
            myAlias = state.userAlias,
            myDropId = myKeysForQr.dropId,
            myFingerprint = myKeysForQr.fingerprint,
            myPublicKeyArmored = myKeysForQr.publicKeyArmored,
            onCopyText = { label, value ->
                viewModel.copyToClipboard(label, value)
                toastState.show(strings.copiedNotice)
            },
            onDismiss = { viewModel.setShowMyQrDialog(false) }
        )
    }

    val myKeysForPair = state.myPgpKeys
    if (state.showPairContactDialog && myKeysForPair != null) {
        PairContactDialog(
            myAlias = state.userAlias,
            myDropId = myKeysForPair.dropId,
            myFingerprint = myKeysForPair.fingerprint,
            myPublicKeyArmored = myKeysForPair.publicKeyArmored,
            onDismiss = { viewModel.setShowPairContactDialog(false) },
            onContactVerified = { contact ->
                viewModel.setShowPairContactDialog(false)
                viewModel.pairVerifiedContact(contact)
                toastState.show("${strings.peerDetectedTitle}: ${contact.alias}")
            },
            onRelayConfigScanned = { config ->
                viewModel.setShowPairContactDialog(false)
                viewModel.openImportRelayDialog(config)
            }
        )
    }

    if (state.showImportRelayDialog) {
        ImportRelayDialog(
            pendingConfig = state.pendingRelayImport,
            probeState = state.relayProbeState,
            artiState = state.artiState,
            showSaveAsBackup = true,
            onRelayParsed = viewModel::stageRelayImport,
            onClearStaged = viewModel::clearStagedRelayImport,
            onProbeRelay = viewModel::probeRelay,
            onConfirmImport = { config, asBackup ->
                viewModel.confirmRelayImport(config, asBackup)
                toastState.show(
                    if (asBackup) strings.importRelayBackupSavedNotice
                    else strings.importRelayConnectedNotice
                )
            },
            onDismiss = viewModel::closeImportRelayDialog
        )
    }

    if (state.quickPairState.isOpen) {
        QuickPairDialog(
            state = state.quickPairState,
            myFingerprint = state.myPgpKeys?.fingerprint.orEmpty(),
            onSelectTab = viewModel::selectQuickPairTab,
            onGenerateInvite = viewModel::generateRendezvousInvite,
            onRedeemInput = viewModel::redeemRendezvousInput,
            onConfirmPreview = viewModel::confirmRendezvousPreview,
            onCopyText = { label, value ->
                viewModel.copyToClipboard(label, value)
                toastState.show(strings.copiedNotice)
            },
            onDismiss = viewModel::closeQuickPairDialog
        )
    }

    val sharePayload = state.pendingShare
    if (sharePayload != null) {
        ShareTargetScreen(
            payload = sharePayload,
            contacts = state.contacts,
            groups = state.groups,
            savedMessagesEnabled = state.savedMessagesEnabled,
            isSending = state.isSendingShare,
            onDismiss = viewModel::dismissIncomingShare,
            onSend = viewModel::sendIncomingShare
        )
    }

    if (showOfflineShareDialog) {
        OfflineShareDialog(
            state = state.offlineShareState,
            onStartSharing = viewModel::startOfflineApkSharing,
            onStopSharing = viewModel::stopOfflineApkSharing,
            onCopyText = { label, value ->
                viewModel.copyToClipboard(label, value)
                toastState.show(strings.copiedNotice)
            },
            onDismiss = { showOfflineShareDialog = false }
        )
    }
}
