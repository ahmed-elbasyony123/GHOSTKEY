package com.ghostkey.app.ui.strings

import androidx.compose.runtime.Immutable

@Immutable
class AppStrings(values: Map<String, String>) {
    private val values = values.toMap()

    // App & Nav
    val appName: String get() = values.getValue("appName")
    val navChats: String get() = values.getValue("navChats")
    val navSettings: String get() = values.getValue("navSettings")
    val navProfile: String get() = values.getValue("navProfile")

    // Connection Status
    val statusConnected: String get() = values.getValue("statusConnected")
    val statusConnecting: String get() = values.getValue("statusConnecting")
    val statusTorNotRunning: String get() = values.getValue("statusTorNotRunning")
    val statusTimedOut: String get() = values.getValue("statusTimedOut")
    val statusAuthFailed: String get() = values.getValue("statusAuthFailed")
    val statusDisconnected: String get() = values.getValue("statusDisconnected")

    // Onboarding
    val welcomeSubtitle: String get() = values.getValue("welcomeSubtitle")
    val welcomeStart: String get() = values.getValue("welcomeStart")
    val identityTitle: String get() = values.getValue("identityTitle")
    val identitySubtitle: String get() = values.getValue("identitySubtitle")
    val displayNameLabel: String get() = values.getValue("displayNameLabel")
    val displayNamePlaceholder: String get() = values.getValue("displayNamePlaceholder")
    val relayUrlLabel: String get() = values.getValue("relayUrlLabel")
    val relayUrlPlaceholder: String get() = values.getValue("relayUrlPlaceholder")
    val testConnection: String get() = values.getValue("testConnection")
    val testingConnection: String get() = values.getValue("testingConnection")
    val connectionOkPrefix: String get() = values.getValue("connectionOkPrefix")
    val connectionFailedPrefix: String get() = values.getValue("connectionFailedPrefix")
    val ephemeralToggleTitle: String get() = values.getValue("ephemeralToggleTitle")
    val ephemeralToggleSubtitle: String get() = values.getValue("ephemeralToggleSubtitle")
    val continueBtn: String get() = values.getValue("continueBtn")
    val backBtn: String get() = values.getValue("backBtn")
    val skipBtn: String get() = values.getValue("skipBtn")
    val pinTitle: String get() = values.getValue("pinTitle")
    val pinSubtitle: String get() = values.getValue("pinSubtitle")
    val pinConfirmTitle: String get() = values.getValue("pinConfirmTitle")
    val pinConfirmSubtitle: String get() = values.getValue("pinConfirmSubtitle")
    val pinMismatchError: String get() = values.getValue("pinMismatchError")
    val pinSecurityNote: String get() = values.getValue("pinSecurityNote")
    val keygenTitle: String get() = values.getValue("keygenTitle")
    val keygenSubtitle: String get() = values.getValue("keygenSubtitle")

    // Chats List
    val chatsTitle: String get() = values.getValue("chatsTitle")
    val searchPlaceholder: String get() = values.getValue("searchPlaceholder")
    val segmentAll: String get() = values.getValue("segmentAll")
    val segmentPrivate: String get() = values.getValue("segmentPrivate")
    val segmentGroup: String get() = values.getValue("segmentGroup")
    val archivedHeader: String get() = values.getValue("archivedHeader")
    val emptyChatsTitle: String get() = values.getValue("emptyChatsTitle")
    val emptyChatsSubtitle: String get() = values.getValue("emptyChatsSubtitle")
    val addContactBtn: String get() = values.getValue("addContactBtn")
    val newDirectChat: String get() = values.getValue("newDirectChat")
    val scanQrPair: String get() = values.getValue("scanQrPair")
    val newEncryptedGroup: String get() = values.getValue("newEncryptedGroup")
    val clearHistory: String get() = values.getValue("clearHistory")
    val clearForBothAction: String get() = values.getValue("clearForBothAction")
    val clearForBothConfirmTitle: String get() = values.getValue("clearForBothConfirmTitle")
    val clearForBothConfirmBody: String get() = values.getValue("clearForBothConfirmBody")
    val deleteChat: String get() = values.getValue("deleteChat")
    val pauseRecordingAction: String get() = values.getValue("pauseRecordingAction")
    val resumeRecordingAction: String get() = values.getValue("resumeRecordingAction")
    val deleteContactAction: String get() = values.getValue("deleteContactAction")
    val turnOffSavedMessagesAction: String get() = values.getValue("turnOffSavedMessagesAction")
    val turnOffSavedMessagesConfirmTitle: String get() = values.getValue("turnOffSavedMessagesConfirmTitle")
    val turnOffSavedMessagesConfirmBody: String get() = values.getValue("turnOffSavedMessagesConfirmBody")
    val leaveGroupAction: String get() = values.getValue("leaveGroupAction")
    val selectAll: String get() = values.getValue("selectAll")
    val selectedCountSuffix: String get() = values.getValue("selectedCountSuffix")

    // Chat View
    val encryptedChatDefaultTitle: String get() = values.getValue("encryptedChatDefaultTitle")
    val membersSuffix: String get() = values.getValue("membersSuffix")
    val directSessionSubtitle: String get() = values.getValue("directSessionSubtitle")
    val groupSessionSubtitle: String get() = values.getValue("groupSessionSubtitle")
    val messageInputPlaceholder: String get() = values.getValue("messageInputPlaceholder")
    val cancelBtn: String get() = values.getValue("cancelBtn")
    val replyPrefix: String get() = values.getValue("replyPrefix")
    val encryptedPlaceholderTitle: String get() = values.getValue("encryptedPlaceholderTitle")
    val encryptedPlaceholderSubtitle: String get() = values.getValue("encryptedPlaceholderSubtitle")
    val emptyChatMessagesTitle: String get() = values.getValue("emptyChatMessagesTitle")
    val emptyChatMessagesSubtitle: String get() = values.getValue("emptyChatMessagesSubtitle")
    val safetyCodeAction: String get() = values.getValue("safetyCodeAction")
    val disappearingTimerAction: String get() = values.getValue("disappearingTimerAction")
    val introduceContactAction: String get() = values.getValue("introduceContactAction")
    val keyChangedWarningText: String get() = values.getValue("keyChangedWarningText")
    val verifyNowBtn: String get() = values.getValue("verifyNowBtn")
    val dismissBtn: String get() = values.getValue("dismissBtn")
    val timerTitle: String get() = values.getValue("timerTitle")
    val timerOff: String get() = values.getValue("timerOff")

    // Voice / Media / Intro
    val voiceNoteLabel: String get() = values.getValue("voiceNoteLabel")
    val contactIntroTitle: String get() = values.getValue("contactIntroTitle")
    val addIntroducedContact: String get() = values.getValue("addIntroducedContact")

    // Settings
    val settingsTitle: String get() = values.getValue("settingsTitle")
    val saveBtn: String get() = values.getValue("saveBtn")
    val appearanceSection: String get() = values.getValue("appearanceSection")
    val languageTitle: String get() = values.getValue("languageTitle")
    val themeTitle: String get() = values.getValue("themeTitle")
    val themeLight: String get() = values.getValue("themeLight")
    val themeDark: String get() = values.getValue("themeDark")
    val themeSystem: String get() = values.getValue("themeSystem")
    val networkSection: String get() = values.getValue("networkSection")
    val routeViaTorTitle: String get() = values.getValue("routeViaTorTitle")
    val routeViaTorSubtitle: String get() = values.getValue("routeViaTorSubtitle")
    val relayAutoConnectHint: String get() = values.getValue("relayAutoConnectHint")
    val relayInvalidUrlHint: String get() = values.getValue("relayInvalidUrlHint")
    val backupRelayExplanation: String get() = values.getValue("backupRelayExplanation")
    val backupSameAsPrimaryHint: String get() = values.getValue("backupSameAsPrimaryHint")
    val reconnectNowBtn: String get() = values.getValue("reconnectNowBtn")
    val copyDiagnosticsBtn: String get() = values.getValue("copyDiagnosticsBtn")
    val notificationsSection: String get() = values.getValue("notificationsSection")
    val keepTorAliveTitle: String get() = values.getValue("keepTorAliveTitle")
    val keepTorAliveSubtitle: String get() = values.getValue("keepTorAliveSubtitle")
    val lockScreenStealthTitle: String get() = values.getValue("lockScreenStealthTitle")
    val lockScreenStealthSubtitle: String get() = values.getValue("lockScreenStealthSubtitle")
    val privacySection: String get() = values.getValue("privacySection")
    val deviceLockTitle: String get() = values.getValue("deviceLockTitle")
    val deviceLockSubtitle: String get() = values.getValue("deviceLockSubtitle")
    val biometricUnlockTitle: String get() = values.getValue("biometricUnlockTitle")
    val biometricUnlockSubtitle: String get() = values.getValue("biometricUnlockSubtitle")
    val appPinTitle: String get() = values.getValue("appPinTitle")
    val appPinActiveSubtitle: String get() = values.getValue("appPinActiveSubtitle")
    val appPinDisabledSubtitle: String get() = values.getValue("appPinDisabledSubtitle")
    val duressPinTitle: String get() = values.getValue("duressPinTitle")
    val duressPinActiveSubtitle: String get() = values.getValue("duressPinActiveSubtitle")
    val duressPinDisabledSubtitle: String get() = values.getValue("duressPinDisabledSubtitle")
    val cryptoBackupSection: String get() = values.getValue("cryptoBackupSection")
    val exportPublicKeyTitle: String get() = values.getValue("exportPublicKeyTitle")
    val exportPublicKeySubtitle: String get() = values.getValue("exportPublicKeySubtitle")
    val generateNewIdentityTitle: String get() = values.getValue("generateNewIdentityTitle")
    val generateNewIdentitySubtitle: String get() = values.getValue("generateNewIdentitySubtitle")
    val exportBackupTitle: String get() = values.getValue("exportBackupTitle")
    val exportBackupSubtitle: String get() = values.getValue("exportBackupSubtitle")
    val importBackupTitle: String get() = values.getValue("importBackupTitle")
    val importBackupSubtitle: String get() = values.getValue("importBackupSubtitle")
    val offlineMeshSection: String get() = values.getValue("offlineMeshSection")
    val offlineMeshGuide: String get() = values.getValue("offlineMeshGuide")
    val meshPeersShort: String get() = values.getValue("meshPeersShort")
    val meshOffShort: String get() = values.getValue("meshOffShort")
    val meshAutoShort: String get() = values.getValue("meshAutoShort")
    val bleMeshTitle: String get() = values.getValue("bleMeshTitle")
    val bleMeshSubtitle: String get() = values.getValue("bleMeshSubtitle")
    val wifiDirectTitle: String get() = values.getValue("wifiDirectTitle")
    val wifiDirectSubtitle: String get() = values.getValue("wifiDirectSubtitle")
    val offlineShareTitle: String get() = values.getValue("offlineShareTitle")
    val offlineShareSubtitle: String get() = values.getValue("offlineShareSubtitle")

    // Profile
    val profileTitle: String get() = values.getValue("profileTitle")
    val editAvatarHint: String get() = values.getValue("editAvatarHint")
    val changePhotoBtn: String get() = values.getValue("changePhotoBtn")
    val dropIdLabel: String get() = values.getValue("dropIdLabel")
    val fingerprintLabel: String get() = values.getValue("fingerprintLabel")
    val myQrButton: String get() = values.getValue("myQrButton")
    val scanQrButton: String get() = values.getValue("scanQrButton")
    val copyPublicKeyButton: String get() = values.getValue("copyPublicKeyButton")
    val panicWipeButton: String get() = values.getValue("panicWipeButton")
    val panicWipeConfirmTitle: String get() = values.getValue("panicWipeConfirmTitle")
    val panicWipeConfirmBody: String get() = values.getValue("panicWipeConfirmBody")

    // Lock Screen
    val lockScreenHeader: String get() = values.getValue("lockScreenHeader")
    val lockScreenSubtitle: String get() = values.getValue("lockScreenSubtitle")
    val invalidPinError: String get() = values.getValue("invalidPinError")
    val deviceLockFallback: String get() = values.getValue("deviceLockFallback")

    // Quick Pair (5m Rendezvous) & Contact Requests
    val quickPairAction: String get() = values.getValue("quickPairAction")
    val quickPairTitle: String get() = values.getValue("quickPairTitle")
    val quickPairTabCreate: String get() = values.getValue("quickPairTabCreate")
    val quickPairTabRedeem: String get() = values.getValue("quickPairTabRedeem")
    val quickPairGenerateBtn: String get() = values.getValue("quickPairGenerateBtn")
    val quickPairRedeemBtn: String get() = values.getValue("quickPairRedeemBtn")
    val quickPairCopyLink: String get() = values.getValue("quickPairCopyLink")
    val quickPairCopyCode: String get() = values.getValue("quickPairCopyCode")
    val quickPairShareBtn: String get() = values.getValue("quickPairShareBtn")
    val quickPairPreviewTitle: String get() = values.getValue("quickPairPreviewTitle")
    val quickPairAcceptBtn: String get() = values.getValue("quickPairAcceptBtn")
    val quickPairDeclineBtn: String get() = values.getValue("quickPairDeclineBtn")
    val acceptRequestBtn: String get() = values.getValue("acceptRequestBtn")
    val declineRequestBtn: String get() = values.getValue("declineRequestBtn")
    val allowContactRequestsTitle: String get() = values.getValue("allowContactRequestsTitle")
    val allowContactRequestsSubtitle: String get() = values.getValue("allowContactRequestsSubtitle")
    val allowUnverifiedMessagesTitle: String get() = values.getValue("allowUnverifiedMessagesTitle")
    val allowUnverifiedMessagesSubtitle: String get() = values.getValue("allowUnverifiedMessagesSubtitle")
    val messageRequestsTitle: String get() = values.getValue("messageRequestsTitle")
    val openRequestBtn: String get() = values.getValue("openRequestBtn")
    val unverifiedRequestNotice: String get() = values.getValue("unverifiedRequestNotice")
    val unverifiedRequestBadge: String get() = values.getValue("unverifiedRequestBadge")
    val savedMessagesTitle: String get() = values.getValue("savedMessagesTitle")
    val savedMessagesSubtitle: String get() = values.getValue("savedMessagesSubtitle")
    val requestReplyDisabled: String get() = values.getValue("requestReplyDisabled")
    val requestContentRestricted: String get() = values.getValue("requestContentRestricted")
    val waitingForContactAcceptance: String get() = values.getValue("waitingForContactAcceptance")

    // Chat attachments and polls
    val attachmentTitle: String get() = values.getValue("attachmentTitle")
    val attachmentGallery: String get() = values.getValue("attachmentGallery")
    val attachmentFiles: String get() = values.getValue("attachmentFiles")
    val attachmentContacts: String get() = values.getValue("attachmentContacts")
    val attachmentVoice: String get() = values.getValue("attachmentVoice")
    val attachmentPolls: String get() = values.getValue("attachmentPolls")
    val attachmentAllMedia: String get() = values.getValue("attachmentAllMedia")
    val attachmentPhotos: String get() = values.getValue("attachmentPhotos")
    val attachmentVideos: String get() = values.getValue("attachmentVideos")
    val attachmentNoMedia: String get() = values.getValue("attachmentNoMedia")
    val attachmentPermissionRationale: String get() = values.getValue("attachmentPermissionRationale")
    val attachmentUsePhotoPicker: String get() = values.getValue("attachmentUsePhotoPicker")
    val attachmentCameraPermission: String get() = values.getValue("attachmentCameraPermission")
    val attachmentMicrophonePermission: String get() = values.getValue("attachmentMicrophonePermission")
    val attachmentPhotoMode: String get() = values.getValue("attachmentPhotoMode")
    val attachmentVideoMode: String get() = values.getValue("attachmentVideoMode")
    val attachmentTakePhoto: String get() = values.getValue("attachmentTakePhoto")
    val attachmentStartVideo: String get() = values.getValue("attachmentStartVideo")
    val attachmentSend: String get() = values.getValue("attachmentSend")
    val attachmentSelectedSuffix: String get() = values.getValue("attachmentSelectedSuffix")
    val attachmentSelectionLimit: String get() = values.getValue("attachmentSelectionLimit")
    val attachmentMoveEarlier: String get() = values.getValue("attachmentMoveEarlier")
    val attachmentMoveLater: String get() = values.getValue("attachmentMoveLater")
    val attachmentRemove: String get() = values.getValue("attachmentRemove")
    val fileBrowserInternalStorage: String get() = values.getValue("fileBrowserInternalStorage")
    val fileBrowserInternalSubtitle: String get() = values.getValue("fileBrowserInternalSubtitle")
    val fileBrowserAppFolder: String get() = values.getValue("fileBrowserAppFolder")
    val fileBrowserAppSubtitle: String get() = values.getValue("fileBrowserAppSubtitle")
    val fileBrowserGalleryShortcut: String get() = values.getValue("fileBrowserGalleryShortcut")
    val fileBrowserGallerySubtitle: String get() = values.getValue("fileBrowserGallerySubtitle")
    val fileBrowserSystemPicker: String get() = values.getValue("fileBrowserSystemPicker")
    val fileBrowserSystemSubtitle: String get() = values.getValue("fileBrowserSystemSubtitle")
    val fileBrowserRecentFiles: String get() = values.getValue("fileBrowserRecentFiles")
    val fileBrowserNoFiles: String get() = values.getValue("fileBrowserNoFiles")
    val allowAllFilesBtn: String get() = values.getValue("allowAllFilesBtn")
    val allowAllFilesRationale: String get() = values.getValue("allowAllFilesRationale")
    val allowAudioAccessBtn: String get() = values.getValue("allowAudioAccessBtn")
    val allowAudioRationale: String get() = values.getValue("allowAudioRationale")
    val searchFilesPlaceholder: String get() = values.getValue("searchFilesPlaceholder")
    val mediaViewerClose: String get() = values.getValue("mediaViewerClose")
    val mediaViewerPlay: String get() = values.getValue("mediaViewerPlay")
    val mediaViewerPause: String get() = values.getValue("mediaViewerPause")
    val mediaViewerSeek: String get() = values.getValue("mediaViewerSeek")
    val mediaViewerLoading: String get() = values.getValue("mediaViewerLoading")
    val mediaViewerImageError: String get() = values.getValue("mediaViewerImageError")
    val mediaViewerVideoError: String get() = values.getValue("mediaViewerVideoError")
    val pollCreateTitle: String get() = values.getValue("pollCreateTitle")
    val pollQuestion: String get() = values.getValue("pollQuestion")
    val pollOptionPlaceholder: String get() = values.getValue("pollOptionPlaceholder")
    val pollAddOption: String get() = values.getValue("pollAddOption")
    val pollCreateAction: String get() = values.getValue("pollCreateAction")
    val pollVoted: String get() = values.getValue("pollVoted")
    val pollVoteCount: String get() = values.getValue("pollVoteCount")
    val pollVoteCountSingular: String get() = values.getValue("pollVoteCountSingular")
    val pollSelectPrompt: String get() = values.getValue("pollSelectPrompt")
    val pollPrivacyNote: String get() = values.getValue("pollPrivacyNote")

    // Massive UI Overhaul Additions (M1-M5 EN+AR Parity)
    val youLabel: String get() = values.getValue("youLabel")
    val peerLabel: String get() = values.getValue("peerLabel")
    val memberLabel: String get() = values.getValue("memberLabel")
    val attachmentFallbackLabel: String get() = values.getValue("attachmentFallbackLabel")
    val todayLabel: String get() = values.getValue("todayLabel")
    val yesterdayLabel: String get() = values.getValue("yesterdayLabel")
    val copyAction: String get() = values.getValue("copyAction")
    val copiedNotice: String get() = values.getValue("copiedNotice")
    val messageInfoAction: String get() = values.getValue("messageInfoAction")
    val deleteMessageAction: String get() = values.getValue("deleteMessageAction")
    val pinAction: String get() = values.getValue("pinAction")
    val unpinAction: String get() = values.getValue("unpinAction")
    val muteAction: String get() = values.getValue("muteAction")
    val archiveAction: String get() = values.getValue("archiveAction")
    val unarchiveAction: String get() = values.getValue("unarchiveAction")
    val pendingRequestsChip: String get() = values.getValue("pendingRequestsChip")
    val peerInfoTitle: String get() = values.getValue("peerInfoTitle")
    val peerVerifiedBadge: String get() = values.getValue("peerVerifiedBadge")
    val peerUnverifiedBadge: String get() = values.getValue("peerUnverifiedBadge")
    val messageDetailsTitle: String get() = values.getValue("messageDetailsTitle")
    val signatureLabel: String get() = values.getValue("signatureLabel")
    val transportLabel: String get() = values.getValue("transportLabel")
    val signatureVerified: String get() = values.getValue("signatureVerified")
    val signatureUnverified: String get() = values.getValue("signatureUnverified")
    val transportTorRelay: String get() = values.getValue("transportTorRelay")
    val transportLanMesh: String get() = values.getValue("transportLanMesh")
    val transportBleMesh: String get() = values.getValue("transportBleMesh")
    val transportQueued: String get() = values.getValue("transportQueued")
    val transportFailed: String get() = values.getValue("transportFailed")
    val captionPlaceholder: String get() = values.getValue("captionPlaceholder")
    val fileFilterAll: String get() = values.getValue("fileFilterAll")
    val fileFilterDocs: String get() = values.getValue("fileFilterDocs")
    val fileFilterArchives: String get() = values.getValue("fileFilterArchives")
    val fileFilterAudio: String get() = values.getValue("fileFilterAudio")
    val folderLabel: String get() = values.getValue("folderLabel")
    val retakePhotoBtn: String get() = values.getValue("retakePhotoBtn")
    val usePhotoBtn: String get() = values.getValue("usePhotoBtn")
    val scrambleKeypadTitle: String get() = values.getValue("scrambleKeypadTitle")
    val scrambleKeypadSubtitle: String get() = values.getValue("scrambleKeypadSubtitle")
    val stealthSheetBody: String get() = values.getValue("stealthSheetBody")
    val flagSecureStatusTitle: String get() = values.getValue("flagSecureStatusTitle")
    val flagSecureStatusSubtitle: String get() = values.getValue("flagSecureStatusSubtitle")
    val pasteFromClipboardBtn: String get() = values.getValue("pasteFromClipboardBtn")
    val publicKeyBlockLabel: String get() = values.getValue("publicKeyBlockLabel")
    val addContactGuide: String get() = values.getValue("addContactGuide")
    val createGroupGuide: String get() = values.getValue("createGroupGuide")
    val groupNameLabel: String get() = values.getValue("groupNameLabel")
    val membersSectionLabel: String get() = values.getValue("membersSectionLabel")
    val noContactsAvailable: String get() = values.getValue("noContactsAvailable")
    val createAction: String get() = values.getValue("createAction")
    val introduceGuidePrefix: String get() = values.getValue("introduceGuidePrefix")
    val introduceAction: String get() = values.getValue("introduceAction")
    val safetyCodeGuide: String get() = values.getValue("safetyCodeGuide")
    val markPeerVerifiedLabel: String get() = values.getValue("markPeerVerifiedLabel")
    val doneBtn: String get() = values.getValue("doneBtn")
    val closeBtn: String get() = values.getValue("closeBtn")
    val replaceIdentityWarning: String get() = values.getValue("replaceIdentityWarning")
    val replaceIdentityBtn: String get() = values.getValue("replaceIdentityBtn")
    val myQrGuide: String get() = values.getValue("myQrGuide")
    val copyContactCardBtn: String get() = values.getValue("copyContactCardBtn")
    val scanQrFromImageBtn: String get() = values.getValue("scanQrFromImageBtn")
    val yourQrHint: String get() = values.getValue("yourQrHint")
    val peerDetectedTitle: String get() = values.getValue("peerDetectedTitle")
    val safetyCodeCompareHint: String get() = values.getValue("safetyCodeCompareHint")
    val trustAndAddBtn: String get() = values.getValue("trustAndAddBtn")
    val cameraPermissionNeeded: String get() = values.getValue("cameraPermissionNeeded")
    val grantCameraBtn: String get() = values.getValue("grantCameraBtn")
    val securityHealthTitle: String get() = values.getValue("securityHealthTitle")
    val networkMeshGroup: String get() = values.getValue("networkMeshGroup")
    val torRelayLabel: String get() = values.getValue("torRelayLabel")
    val torEngineLabel: String get() = values.getValue("torEngineLabel")
    val localMeshPeersLabel: String get() = values.getValue("localMeshPeersLabel")
    val antiForensicsGroup: String get() = values.getValue("antiForensicsGroup")
    val screenCaptureBlockLabel: String get() = values.getValue("screenCaptureBlockLabel")
    val flagSecureActiveValue: String get() = values.getValue("flagSecureActiveValue")
    val storageModeLabel: String get() = values.getValue("storageModeLabel")
    val storageEphemeralValue: String get() = values.getValue("storageEphemeralValue")
    val storageKeystoreValue: String get() = values.getValue("storageKeystoreValue")
    val duressWipeLabel: String get() = values.getValue("duressWipeLabel")
    val armedValue: String get() = values.getValue("armedValue")
    val notSetValue: String get() = values.getValue("notSetValue")
    val cryptoIdentityGroup: String get() = values.getValue("cryptoIdentityGroup")
    val offlineCreateHotspot: String get() = values.getValue("offlineCreateHotspot")
    val startServerBtn: String get() = values.getValue("startServerBtn")
    val stopSharingBtn: String get() = values.getValue("stopSharingBtn")
    val copyLinkBtn: String get() = values.getValue("copyLinkBtn")
    val disableBtn: String get() = values.getValue("disableBtn")
    val backupPassphraseLabel: String get() = values.getValue("backupPassphraseLabel")
    val backupPassphraseMinError: String get() = values.getValue("backupPassphraseMinError")
    val encryptBtn: String get() = values.getValue("encryptBtn")
    val copyBtn: String get() = values.getValue("copyBtn")
    val restoreBtn: String get() = values.getValue("restoreBtn")
    val encryptedBackupJsonLabel: String get() = values.getValue("encryptedBackupJsonLabel")
    val pasteBackupBtn: String get() = values.getValue("pasteBackupBtn")
    val identityRestoredNotice: String get() = values.getValue("identityRestoredNotice")
    val quickPairTabSwitchHint: String get() = values.getValue("quickPairTabSwitchHint")
    val expiredLabel: String get() = values.getValue("expiredLabel")

    // Extended Localization & Polish Keys
    val noSearchResultsTitle: String get() = values.getValue("noSearchResultsTitle")
    val noChatsInFilterTitle: String get() = values.getValue("noChatsInFilterTitle")
    val backspaceLabel: String get() = values.getValue("backspaceLabel")
    val clearKeyLabel: String get() = values.getValue("clearKeyLabel")
    val clearKeyShort: String get() = values.getValue("clearKeyShort")
    val languageToggleLabel: String get() = values.getValue("languageToggleLabel")
    val latencyMsUnit: String get() = values.getValue("latencyMsUnit")
    val settingsSavedNotice: String get() = values.getValue("settingsSavedNotice")
    val permissionRequiredNotice: String get() = values.getValue("permissionRequiredNotice")
    val backupEncryptError: String get() = values.getValue("backupEncryptError")
    val backupRestoreError: String get() = values.getValue("backupRestoreError")
    val noPeerSelected: String get() = values.getValue("noPeerSelected")
    val flashOnLabel: String get() = values.getValue("flashOnLabel")
    val flashAutoLabel: String get() = values.getValue("flashAutoLabel")
    val flashOffLabel: String get() = values.getValue("flashOffLabel")
    val flipCameraLabel: String get() = values.getValue("flipCameraLabel")
    val unitDaysShort: String get() = values.getValue("unitDaysShort")
    val unitHoursShort: String get() = values.getValue("unitHoursShort")
    val unitMinutesShort: String get() = values.getValue("unitMinutesShort")
    val unitSecondsShort: String get() = values.getValue("unitSecondsShort")
    val unitBytes: String get() = values.getValue("unitBytes")
    val unitKilobytes: String get() = values.getValue("unitKilobytes")
    val unitMegabytes: String get() = values.getValue("unitMegabytes")
    val seekForward5s: String get() = values.getValue("seekForward5s")
    val seekBackward5s: String get() = values.getValue("seekBackward5s")
    val allowMediaAccessBtn: String get() = values.getValue("allowMediaAccessBtn")
    val duplicatePollOptionError: String get() = values.getValue("duplicatePollOptionError")
    val scrollToBottomLabel: String get() = values.getValue("scrollToBottomLabel")
    val muteToggleLabel: String get() = values.getValue("muteToggleLabel")
    val moreOptionsLabel: String get() = values.getValue("moreOptionsLabel")
    val torEngineArtiLabel: String get() = values.getValue("torEngineArtiLabel")
    val torEngineFallbackLabel: String get() = values.getValue("torEngineFallbackLabel")
    val torEngineSocksReadyLabel: String get() = values.getValue("torEngineSocksReadyLabel")
    val meshLanShort: String get() = values.getValue("meshLanShort")
    val meshBleShort: String get() = values.getValue("meshBleShort")
    val meshWifiP2pShort: String get() = values.getValue("meshWifiP2pShort")
    val quickPairOneUseSuffix: String get() = values.getValue("quickPairOneUseSuffix")
    val quickPairInputPlaceholder: String get() = values.getValue("quickPairInputPlaceholder")
    val quickPairShareHeader: String get() = values.getValue("quickPairShareHeader")
    val quickPairShareAppLink: String get() = values.getValue("quickPairShareAppLink")
    val quickPairShareCode: String get() = values.getValue("quickPairShareCode")
    val downloadsServedLabel: String get() = values.getValue("downloadsServedLabel")
    val openPgpProtocolTag: String get() = values.getValue("openPgpProtocolTag")
    val invalidKeyError: String get() = values.getValue("invalidKeyError")
    val groupNameRequiredError: String get() = values.getValue("groupNameRequiredError")
    val qrDecodeError: String get() = values.getValue("qrDecodeError")

    // Phase 1 Relay Threat Hardening
    val unverifiedContactBannerText: String get() = values.getValue("unverifiedContactBannerText")
    val verifySafetyNumberBtn: String get() = values.getValue("verifySafetyNumberBtn")
    val transportDeliveredE2ee: String get() = values.getValue("transportDeliveredE2ee")
    val e2eeReceiptsTitle: String get() = values.getValue("e2eeReceiptsTitle")
    val e2eeReceiptsSubtitle: String get() = values.getValue("e2eeReceiptsSubtitle")
    val backupRelayUrlLabel: String get() = values.getValue("backupRelayUrlLabel")
    val backupRelayPlaceholder: String get() = values.getValue("backupRelayPlaceholder")
    val splitRoutingTitle: String get() = values.getValue("splitRoutingTitle")
    val splitRoutingSubtitle: String get() = values.getValue("splitRoutingSubtitle")
    val relayTrustSectionTitle: String get() = values.getValue("relayTrustSectionTitle")
    val relayTrustSubtitle: String get() = values.getValue("relayTrustSubtitle")
    val activeRelayLabel: String get() = values.getValue("activeRelayLabel")
    val backupRelayDisplayLabel: String get() = values.getValue("backupRelayDisplayLabel")
    val relayBuildHashLabel: String get() = values.getValue("relayBuildHashLabel")
    val relayRamOnlyLabel: String get() = values.getValue("relayRamOnlyLabel")
    val relayRamOnlyYes: String get() = values.getValue("relayRamOnlyYes")
    val relayWebUiServingLabel: String get() = values.getValue("relayWebUiServingLabel")
    val relayWebUiDisabledValue: String get() = values.getValue("relayWebUiDisabledValue")
    val relayWebUiEnabledValue: String get() = values.getValue("relayWebUiEnabledValue")
    val relayCanObserveTitle: String get() = values.getValue("relayCanObserveTitle")
    val relayCanObserveItems: String get() = values.getValue("relayCanObserveItems")
    val relayCannotObserveTitle: String get() = values.getValue("relayCannotObserveTitle")
    val relayCannotObserveItems: String get() = values.getValue("relayCannotObserveItems")
    val refreshBtn: String get() = values.getValue("refreshBtn")
    val noneConfiguredValue: String get() = values.getValue("noneConfiguredValue")
    val unavailableValue: String get() = values.getValue("unavailableValue")

    // Phase 2B Instant Relay Onboarding (QR / Deep-Link Import + Live Handshake)
    val importRelayBtn: String get() = values.getValue("importRelayBtn")
    val importRelayTitle: String get() = values.getValue("importRelayTitle")
    val importRelaySubtitle: String get() = values.getValue("importRelaySubtitle")
    val importRelayTabScan: String get() = values.getValue("importRelayTabScan")
    val importRelayTabPaste: String get() = values.getValue("importRelayTabPaste")
    val importRelayInputPlaceholder: String get() = values.getValue("importRelayInputPlaceholder")
    val importRelayInspectBtn: String get() = values.getValue("importRelayInspectBtn")
    val importRelayInvalidError: String get() = values.getValue("importRelayInvalidError")
    val importRelayOnionBadge: String get() = values.getValue("importRelayOnionBadge")
    val importRelayHttpsBadge: String get() = values.getValue("importRelayHttpsBadge")
    val importRelayLocalBadge: String get() = values.getValue("importRelayLocalBadge")
    val importRelayBackupBadge: String get() = values.getValue("importRelayBackupBadge")
    val importRelayHandshakeTitle: String get() = values.getValue("importRelayHandshakeTitle")
    val importRelayProbing: String get() = values.getValue("importRelayProbing")
    val importRelayTorBootstrapHint: String get() = values.getValue("importRelayTorBootstrapHint")
    val importRelayRetestBtn: String get() = values.getValue("importRelayRetestBtn")
    val importRelayConnectBtn: String get() = values.getValue("importRelayConnectBtn")
    val importRelaySaveBackupBtn: String get() = values.getValue("importRelaySaveBackupBtn")
    val importRelayChangeBtn: String get() = values.getValue("importRelayChangeBtn")
    val importRelayConnectedNotice: String get() = values.getValue("importRelayConnectedNotice")
    val importRelayBackupSavedNotice: String get() = values.getValue("importRelayBackupSavedNotice")
    val shareRelayLinkBtn: String get() = values.getValue("shareRelayLinkBtn")
    val shareRelayQrTitle: String get() = values.getValue("shareRelayQrTitle")
    val shareRelayQrSubtitle: String get() = values.getValue("shareRelayQrSubtitle")

    // Ghost Relay Companion (Zero-Server Phone Mode)
    val ghostRelayTitle: String get() = values.getValue("ghostRelayTitle")
    val ghostRelayInstalledSubtitle: String get() = values.getValue("ghostRelayInstalledSubtitle")
    val ghostRelayGuideSubtitle: String get() = values.getValue("ghostRelayGuideSubtitle")
    val ghostRelaySheetTitle: String get() = values.getValue("ghostRelaySheetTitle")
    val ghostRelaySheetSubtitle: String get() = values.getValue("ghostRelaySheetSubtitle")
    val ghostRelaySheetBody: String get() = values.getValue("ghostRelaySheetBody")
    val ghostRelaySheetSteps: String get() = values.getValue("ghostRelaySheetSteps")
    val ghostRelayOpenBtn: String get() = values.getValue("ghostRelayOpenBtn")

    // Settings Hub & Sub-Pages
    val settingsCategoryCore: String get() = values.getValue("settingsCategoryCore")
    val settingsCategoryPreferences: String get() = values.getValue("settingsCategoryPreferences")
    val settingsNetworkEndpointsGroup: String get() = values.getValue("settingsNetworkEndpointsGroup")
    val settingsRoutingGroup: String get() = values.getValue("settingsRoutingGroup")
    val settingsRelayToolsGroup: String get() = values.getValue("settingsRelayToolsGroup")
    val settingsAppLockGroup: String get() = values.getValue("settingsAppLockGroup")
    val settingsMessagingPrivacyGroup: String get() = values.getValue("settingsMessagingPrivacyGroup")
    val settingsAntiForensicsGroup: String get() = values.getValue("settingsAntiForensicsGroup")
    val settingsDangerZoneGroup: String get() = values.getValue("settingsDangerZoneGroup")
    val settingsAppearanceBgTitle: String get() = values.getValue("settingsAppearanceBgTitle")
    val settingsSummaryProtected: String get() = values.getValue("settingsSummaryProtected")
    val settingsSummaryRamOnly: String get() = values.getValue("settingsSummaryRamOnly")
    val settingsSummaryPinSet: String get() = values.getValue("settingsSummaryPinSet")
    val settingsSummaryActive: String get() = values.getValue("settingsSummaryActive")
    val settingsSummaryNotConfigured: String get() = values.getValue("settingsSummaryNotConfigured")

    // Protected Media (Batch 2)
    val mediaProtectedRamOnlyChip: String get() = values.getValue("mediaProtectedRamOnlyChip")
    val mediaAllowSaveChip: String get() = values.getValue("mediaAllowSaveChip")
    val mediaProtectedHint: String get() = values.getValue("mediaProtectedHint")
    val mediaAllowSaveHint: String get() = values.getValue("mediaAllowSaveHint")
    val mediaSaveBtn: String get() = values.getValue("mediaSaveBtn")
    val mediaShareBtn: String get() = values.getValue("mediaShareBtn")
    val mediaSavedNotice: String get() = values.getValue("mediaSavedNotice")
    val mediaSaveFailedNotice: String get() = values.getValue("mediaSaveFailedNotice")

    // Scheduled Messages (Batch 2)
    val scheduleMessageTitle: String get() = values.getValue("scheduleMessageTitle")
    val schedulePreset15m: String get() = values.getValue("schedulePreset15m")
    val schedulePreset1h: String get() = values.getValue("schedulePreset1h")
    val schedulePreset3h: String get() = values.getValue("schedulePreset3h")
    val schedulePresetTomorrow9: String get() = values.getValue("schedulePresetTomorrow9")
    val scheduleTodayLabel: String get() = values.getValue("scheduleTodayLabel")
    val scheduleTomorrowLabel: String get() = values.getValue("scheduleTomorrowLabel")
    val scheduleConfirmBtn: String get() = values.getValue("scheduleConfirmBtn")
    val scheduleQueueTitle: String get() = values.getValue("scheduleQueueTitle")
    val scheduleSendNowBtn: String get() = values.getValue("scheduleSendNowBtn")
    val scheduleRamOnlyNote: String get() = values.getValue("scheduleRamOnlyNote")
    val scheduleEncryptedNote: String get() = values.getValue("scheduleEncryptedNote")
    val persistScheduledTitle: String get() = values.getValue("persistScheduledTitle")
    val persistScheduledSubtitle: String get() = values.getValue("persistScheduledSubtitle")
    val scheduleMustBeFutureError: String get() = values.getValue("scheduleMustBeFutureError")
    val scheduledQueuedNotice: String get() = values.getValue("scheduledQueuedNotice")
    val scheduleSendLongPressHint: String get() = values.getValue("scheduleSendLongPressHint")
    val scheduleDetectedPrefix: String get() = values.getValue("scheduleDetectedPrefix")

    // Profile Photo Privacy (Batch 2)
    val avatarPrivacyTitle: String get() = values.getValue("avatarPrivacyTitle")
    val avatarPrivacySubtitle: String get() = values.getValue("avatarPrivacySubtitle")
    val avatarPrivacyUnverifiedNote: String get() = values.getValue("avatarPrivacyUnverifiedNote")
    val avatarPrivacyAllVerified: String get() = values.getValue("avatarPrivacyAllVerified")
    val avatarPrivacyAllowList: String get() = values.getValue("avatarPrivacyAllowList")
    val avatarPrivacyBlockList: String get() = values.getValue("avatarPrivacyBlockList")
    val avatarPrivacyNobody: String get() = values.getValue("avatarPrivacyNobody")
    val avatarPrivacyNoVerifiedHint: String get() = values.getValue("avatarPrivacyNoVerifiedHint")
    val avatarPrivacySelectedSuffix: String get() = values.getValue("avatarPrivacySelectedSuffix")
    val avatarPrivacySelectedContactsLabel: String get() = values.getValue("avatarPrivacySelectedContactsLabel")
    val avatarPrivacySavedNotice: String get() = values.getValue("avatarPrivacySavedNotice")

    // Chat UX & Customization (Batch 3)
    val quickReactionsTitle: String get() = values.getValue("quickReactionsTitle")
    val quickReactionsSubtitle: String get() = values.getValue("quickReactionsSubtitle")
    val quickReactionsHint: String get() = values.getValue("quickReactionsHint")
    val quickReactionsCustomPlaceholder: String get() = values.getValue("quickReactionsCustomPlaceholder")
    val quickReactionsAddBtn: String get() = values.getValue("quickReactionsAddBtn")
    val quickReactionsResetBtn: String get() = values.getValue("quickReactionsResetBtn")
    val quickReactionsSavedNotice: String get() = values.getValue("quickReactionsSavedNotice")
    val quickReactionsMaxNotice: String get() = values.getValue("quickReactionsMaxNotice")
    val customizeReactionsAction: String get() = values.getValue("customizeReactionsAction")

    val chatFoldersTitle: String get() = values.getValue("chatFoldersTitle")
    val chatFoldersNewBtn: String get() = values.getValue("chatFoldersNewBtn")
    val chatFoldersEditTitle: String get() = values.getValue("chatFoldersEditTitle")
    val chatFoldersCreateTitle: String get() = values.getValue("chatFoldersCreateTitle")
    val chatFoldersNameLabel: String get() = values.getValue("chatFoldersNameLabel")
    val chatFoldersNamePlaceholder: String get() = values.getValue("chatFoldersNamePlaceholder")
    val chatFoldersSelectChatsLabel: String get() = values.getValue("chatFoldersSelectChatsLabel")
    val chatFoldersEmptyHint: String get() = values.getValue("chatFoldersEmptyHint")
    val chatFoldersDeleteBtn: String get() = values.getValue("chatFoldersDeleteBtn")
    val chatFoldersAddToFolderAction: String get() = values.getValue("chatFoldersAddToFolderAction")
    val chatFoldersManageAction: String get() = values.getValue("chatFoldersManageAction")
    val chatFoldersChatsCountSuffix: String get() = values.getValue("chatFoldersChatsCountSuffix")
    val chatFoldersSavedNotice: String get() = values.getValue("chatFoldersSavedNotice")
    val chatFoldersDeletedNotice: String get() = values.getValue("chatFoldersDeletedNotice")

    val fontSizeTitle: String get() = values.getValue("fontSizeTitle")
    val fontSizeSmall: String get() = values.getValue("fontSizeSmall")
    val fontSizeDefault: String get() = values.getValue("fontSizeDefault")
    val fontSizeLarge: String get() = values.getValue("fontSizeLarge")
    val fontSizeExtraLarge: String get() = values.getValue("fontSizeExtraLarge")
    val useSystemFontTitle: String get() = values.getValue("useSystemFontTitle")
    val useSystemFontSubtitle: String get() = values.getValue("useSystemFontSubtitle")
    val fontPreviewLabel: String get() = values.getValue("fontPreviewLabel")
    val fontPreviewSample: String get() = values.getValue("fontPreviewSample")
    val chatCustomizationSection: String get() = values.getValue("chatCustomizationSection")

    val remindMeLaterBtn: String get() = values.getValue("remindMeLaterBtn")
    val searchInChatAction: String get() = values.getValue("searchInChatAction")

    // Settings, Saved Messages, Onboarding Primer & Relay Wizard (Batch 4)
    val savedMessagesToggleTitle: String get() = values.getValue("savedMessagesToggleTitle")
    val savedMessagesToggleSubtitle: String get() = values.getValue("savedMessagesToggleSubtitle")

    val onboardingPrimerTitle: String get() = values.getValue("onboardingPrimerTitle")
    val onboardingPrimerSubtitle: String get() = values.getValue("onboardingPrimerSubtitle")
    val onboardingZeroTrustTitle: String get() = values.getValue("onboardingZeroTrustTitle")
    val onboardingZeroTrustBody: String get() = values.getValue("onboardingZeroTrustBody")
    val onboardingBackupRelayTitle: String get() = values.getValue("onboardingBackupRelayTitle")
    val onboardingBackupRelayBody: String get() = values.getValue("onboardingBackupRelayBody")
    val onboardingMeshTitle: String get() = values.getValue("onboardingMeshTitle")
    val onboardingMeshBody: String get() = values.getValue("onboardingMeshBody")

    val noRelayYetBtn: String get() = values.getValue("noRelayYetBtn")
    val relayWizardTitle: String get() = values.getValue("relayWizardTitle")
    val relayWizardSubtitle: String get() = values.getValue("relayWizardSubtitle")
    val relayWizardQuestion: String get() = values.getValue("relayWizardQuestion")
    val relayWizardOptPhoneTitle: String get() = values.getValue("relayWizardOptPhoneTitle")
    val relayWizardOptPhoneSub: String get() = values.getValue("relayWizardOptPhoneSub")
    val relayWizardOptServerTitle: String get() = values.getValue("relayWizardOptServerTitle")
    val relayWizardOptServerSub: String get() = values.getValue("relayWizardOptServerSub")
    val relayWizardOptOfflineTitle: String get() = values.getValue("relayWizardOptOfflineTitle")
    val relayWizardOptOfflineSub: String get() = values.getValue("relayWizardOptOfflineSub")
    val relayWizardRecLabel: String get() = values.getValue("relayWizardRecLabel")
    val relayWizardRecGhostRelayTitle: String get() = values.getValue("relayWizardRecGhostRelayTitle")
    val relayWizardRecGhostRelayBody: String get() = values.getValue("relayWizardRecGhostRelayBody")
    val relayWizardRecSelfHostTitle: String get() = values.getValue("relayWizardRecSelfHostTitle")
    val relayWizardRecSelfHostBody: String get() = values.getValue("relayWizardRecSelfHostBody")
    val relayWizardRecOfflineTitle: String get() = values.getValue("relayWizardRecOfflineTitle")
    val relayWizardRecOfflineBody: String get() = values.getValue("relayWizardRecOfflineBody")
    val relayWizardOpenGhostRelayBtn: String get() = values.getValue("relayWizardOpenGhostRelayBtn")
    val relayWizardUseOfflineBtn: String get() = values.getValue("relayWizardUseOfflineBtn")
    val relayWizardImportBtn: String get() = values.getValue("relayWizardImportBtn")
    val relayWizardCopyRepoBtn: String get() = values.getValue("relayWizardCopyRepoBtn")

    // External Android Share Target (WhatsApp-style Share Picker)
    val shareTargetTitle: String get() = values.getValue("shareTargetTitle")
    val shareTargetSubtitle: String get() = values.getValue("shareTargetSubtitle")
    val shareTargetSearchPlaceholder: String get() = values.getValue("shareTargetSearchPlaceholder")
    val shareTargetTabAll: String get() = values.getValue("shareTargetTabAll")
    val shareTargetTabContacts: String get() = values.getValue("shareTargetTabContacts")
    val shareTargetTabGroups: String get() = values.getValue("shareTargetTabGroups")
    val shareTargetEmpty: String get() = values.getValue("shareTargetEmpty")
    val shareTargetItemsAttachedSuffix: String get() = values.getValue("shareTargetItemsAttachedSuffix")
    val shareTargetTextPreviewLabel: String get() = values.getValue("shareTargetTextPreviewLabel")
    val shareTargetCaptionPlaceholder: String get() = values.getValue("shareTargetCaptionPlaceholder")
    val shareTargetSendBtn: String get() = values.getValue("shareTargetSendBtn")
    val shareTargetSentNoticePrefix: String get() = values.getValue("shareTargetSentNoticePrefix")
    val shareTargetChatsSuffix: String get() = values.getValue("shareTargetChatsSuffix")
}

val EnStrings = AppStrings(mapOf(
    "appName" to "GhostKey",
    "navChats" to "Chats",
    "navSettings" to "Settings",
    "navProfile" to "Profile",

    "statusConnected" to "Connected via Tor",
    "statusConnecting" to "Building Tor circuit...",
    "statusTorNotRunning" to "Tor not running",
    "statusTimedOut" to "Connection timed out",
    "statusAuthFailed" to "Mailbox auth failed",
    "statusDisconnected" to "Disconnected",

    "welcomeSubtitle" to "End-to-end encrypted messaging over Tor and Offline Mesh.",
    "welcomeStart" to "Start",
    "identityTitle" to "Your Identity",
    "identitySubtitle" to "Pick a display name. Add a Tor relay now, or skip to use Offline Mesh.",
    "displayNameLabel" to "Display Name",
    "displayNamePlaceholder" to "e.g. Shadow, Cipher",
    "relayUrlLabel" to "Relay URL (optional)",
    "relayUrlPlaceholder" to "https://... or http://...onion:8765",
    "testConnection" to "Test Connection",
    "testingConnection" to "Testing...",
    "connectionOkPrefix" to "Reachable",
    "connectionFailedPrefix" to "Failed",
    "ephemeralToggleTitle" to "Temporary Identity",
    "ephemeralToggleSubtitle" to "Messages always stay in RAM. Enable to also wipe keys & contacts on close.",
    "continueBtn" to "Continue",
    "backBtn" to "Back",
    "skipBtn" to "Skip",
    "pinTitle" to "Set Lock PIN",
    "pinSubtitle" to "Enter a 6-digit PIN to protect your identity.",
    "pinConfirmTitle" to "Confirm PIN",
    "pinConfirmSubtitle" to "Re-enter the 6 digits to verify.",
    "pinMismatchError" to "PINs do not match. Try again.",
    "pinSecurityNote" to "Optional · Locks & protects your stored identity on this device. Cannot be recovered if forgotten.",
    "keygenTitle" to "Generating Encryption Keys",
    "keygenSubtitle" to "Creating Ed25519 & X25519 keys locally in memory...",

    "chatsTitle" to "GhostKey",
    "searchPlaceholder" to "Search chats...",
    "segmentAll" to "All",
    "segmentPrivate" to "Private",
    "segmentGroup" to "Groups",
    "archivedHeader" to "Archived Chats",
    "emptyChatsTitle" to "No chats yet",
    "emptyChatsSubtitle" to "Add a friend's public key or scan their QR code in person to start chatting.",
    "addContactBtn" to "Add Contact",
    "newDirectChat" to "New Direct Chat",
    "scanQrPair" to "In-Person QR Pairing",
    "newEncryptedGroup" to "New Encrypted Group",
    "clearHistory" to "Clear History",
    "clearForBothAction" to "Clear for Both",
    "clearForBothConfirmTitle" to "Clear Chat for Both?",
    "clearForBothConfirmBody" to "Clears all messages on your device immediately and sends a signed E2EE request to wipe this chat from your peer's RAM too.",
    "deleteChat" to "Delete",
    "pauseRecordingAction" to "Pause",
    "resumeRecordingAction" to "Resume",
    "deleteContactAction" to "Delete Contact",
    "turnOffSavedMessagesAction" to "Turn Off Saved Messages",
    "turnOffSavedMessagesConfirmTitle" to "Turn Off Saved Messages?",
    "turnOffSavedMessagesConfirmBody" to "Hides the Saved Messages conversation from your chat list. Your notes stay on this device and reappear if you turn it back on. Nothing is deleted.",
    "leaveGroupAction" to "Leave Group",
    "selectAll" to "Select All",
    "selectedCountSuffix" to "selected",

    "encryptedChatDefaultTitle" to "Encrypted Chat",
    "membersSuffix" to "members",
    "directSessionSubtitle" to "E2EE · PGP",
    "groupSessionSubtitle" to "E2EE · Signed PGP",
    "messageInputPlaceholder" to "Encrypted message...",
    "cancelBtn" to "Cancel",
    "replyPrefix" to "Reply",
    "encryptedPlaceholderTitle" to "Encrypted OpenPGP Message",
    "encryptedPlaceholderSubtitle" to "Tap to decrypt with your private key",
    "emptyChatMessagesTitle" to "End-to-End Encrypted",
    "emptyChatMessagesSubtitle" to "Messages live only in volatile RAM and travel over Tor.",
    "safetyCodeAction" to "Safety Code",
    "disappearingTimerAction" to "Disappearing Timer",
    "introduceContactAction" to "Introduce Contact",
    "keyChangedWarningText" to "This contact's encryption key changed. Verify their Safety Code.",
    "verifyNowBtn" to "Verify",
    "dismissBtn" to "Dismiss",
    "timerTitle" to "Disappearing Timer",
    "timerOff" to "Off (Never delete)",

    "voiceNoteLabel" to "Voice note",
    "contactIntroTitle" to "Contact Introduction",
    "addIntroducedContact" to "Add Contact",

    "settingsTitle" to "Settings",
    "saveBtn" to "Save",
    "appearanceSection" to "Display & Language",
    "languageTitle" to "Language",
    "themeTitle" to "Theme",
    "themeLight" to "Light",
    "themeDark" to "Dark",
    "themeSystem" to "System",
    "networkSection" to "Tor Network & Relay",
    "routeViaTorTitle" to "Route Traffic via Tor",
    "routeViaTorSubtitle" to "Embedded Arti engine with Orbot fallback",
    "relayAutoConnectHint" to "Valid http://…onion or https:// relay addresses save and connect automatically.",
    "relayInvalidUrlHint" to "Enter a valid 56-char v3 http://…onion or https:// relay URL.",
    "backupRelayExplanation" to "Shared backup relay for automatic failover when Primary is offline. Set the same backup URL with your contacts.",
    "backupSameAsPrimaryHint" to "Backup relay must be different from Primary relay.",
    "reconnectNowBtn" to "Reconnect Now",
    "copyDiagnosticsBtn" to "Copy Diagnostics Report",
    "notificationsSection" to "BACKGROUND & STEALTH",
    "keepTorAliveTitle" to "Keep Tor Active",
    "keepTorAliveSubtitle" to "Delivers messages without Google Play Services",
    "lockScreenStealthTitle" to "Lock Screen Stealth",
    "lockScreenStealthSubtitle" to "Hide sender & message content on lock screen",
    "privacySection" to "Privacy & Lock",
    "deviceLockTitle" to "Require Device Lock",
    "deviceLockSubtitle" to "Lock app automatically using device security",
    "biometricUnlockTitle" to "Fingerprint / Biometric Unlock",
    "biometricUnlockSubtitle" to "Unlock with fingerprint or face instead of PIN",
    "appPinTitle" to "App Lock PIN",
    "appPinActiveSubtitle" to "Active (Tap to change or disable)",
    "appPinDisabledSubtitle" to "Off (Tap to set a 6-digit PIN)",
    "duressPinTitle" to "Duress PIN (Panic Wipe)",
    "duressPinActiveSubtitle" to "Armed — silently wipes all keys if entered",
    "duressPinDisabledSubtitle" to "Off (Tap to set a decoy wipe PIN)",
    "cryptoBackupSection" to "Keys & Backup",
    "exportPublicKeyTitle" to "Copy Public Key",
    "exportPublicKeySubtitle" to "Copies armored key & Drop ID (auto-clears)",
    "generateNewIdentityTitle" to "Generate New Identity",
    "generateNewIdentitySubtitle" to "Replaces keys and Drop ID cleanly",
    "exportBackupTitle" to "Export Encrypted Backup",
    "exportBackupSubtitle" to "AES-256-GCM encrypted identity backup",
    "importBackupTitle" to "Import Encrypted Backup",
    "importBackupSubtitle" to "Restore keys, contacts & groups from backup",
    "offlineMeshSection" to "Offline Mesh",
    "offlineMeshGuide" to "Keep 'Route via Tor' ON — GhostKey automatically falls back to nearby Wi-Fi/BLE when internet is down.\nSteps: (1) Exchange keys/QR first, (2) turn on Bluetooth & Location on both phones, (3) enable a mesh toggle below and chat normally.",
    "meshPeersShort" to "peers",
    "meshOffShort" to "Off",
    "meshAutoShort" to "Auto",
    "bleMeshTitle" to "Bluetooth Low Energy Mesh",
    "bleMeshSubtitle" to "Needs Bluetooth + Location ON (auto-used when Tor/internet is unreachable)",
    "wifiDirectTitle" to "Wi-Fi Direct & Local Mesh",
    "wifiDirectSubtitle" to "Auto-discovers nearby phones over direct Wi-Fi P2P (no router needed)",
    "offlineShareTitle" to "Offline APK Sharing",
    "offlineShareSubtitle" to "Share the GhostKey APK over local Wi-Fi — no internet needed",

    "profileTitle" to "Profile",
    "editAvatarHint" to "Tap avatar to set photo (EXIF stripped)",
    "changePhotoBtn" to "Change Photo",
    "dropIdLabel" to "Drop ID",
    "fingerprintLabel" to "PGP Fingerprint",
    "myQrButton" to "My QR",
    "scanQrButton" to "Scan QR",
    "copyPublicKeyButton" to "Copy Public Key",
    "panicWipeButton" to "Panic Wipe",
    "panicWipeConfirmTitle" to "Execute Panic Wipe?",
    "panicWipeConfirmBody" to "This immediately erases all cryptographic keys, contacts, groups, and RAM messages. This cannot be undone without an exported backup.",

    "lockScreenHeader" to "GHOSTKEY LOCKED",
    "lockScreenSubtitle" to "Enter your PIN to unlock your session",
    "invalidPinError" to "Incorrect PIN. Try again.",
    "deviceLockFallback" to "Use Device Lock",

    "quickPairAction" to "Quick Pair",
    "quickPairTitle" to "Quick Pair",
    "quickPairTabCreate" to "Share Link",
    "quickPairTabRedeem" to "Enter Code",
    "quickPairGenerateBtn" to "Generate Invite Link & Code",
    "quickPairRedeemBtn" to "Connect & Preview",
    "quickPairCopyLink" to "Copy Link",
    "quickPairCopyCode" to "Copy Code",
    "quickPairShareBtn" to "Share Invite Link",
    "quickPairPreviewTitle" to "Verified Invite",
    "quickPairAcceptBtn" to "Accept & Chat",
    "quickPairDeclineBtn" to "Decline",
    "acceptRequestBtn" to "Accept",
    "declineRequestBtn" to "Decline",
    "allowContactRequestsTitle" to "Allow Contact Requests",
    "allowContactRequestsSubtitle" to "Show Accept/Decline banner for verified quick-pair requests",
    "allowUnverifiedMessagesTitle" to "Allow unverified messages",
    "allowUnverifiedMessagesSubtitle" to "Let people with pending contact requests send text and media before you accept",
    "messageRequestsTitle" to "Message Requests",
    "openRequestBtn" to "Open",
    "unverifiedRequestNotice" to "Unverified contact request. Accept to add this person to your contacts.",
    "unverifiedRequestBadge" to "UNVERIFIED REQUEST",
    "savedMessagesTitle" to "Saved Messages",
    "savedMessagesSubtitle" to "Private notes · This device",
    "requestReplyDisabled" to "Accept this request before replying.",
    "requestContentRestricted" to "Accept this contact to send polls or other special content.",
    "waitingForContactAcceptance" to "Waiting for the recipient to accept or allow unverified messages.",

    "attachmentTitle" to "Attachments",
    "attachmentGallery" to "Gallery",
    "attachmentFiles" to "Files",
    "attachmentContacts" to "Contacts",
    "attachmentVoice" to "Voice",
    "attachmentPolls" to "Poll",
    "attachmentAllMedia" to "Recent",
    "attachmentPhotos" to "Photos",
    "attachmentVideos" to "Videos",
    "attachmentNoMedia" to "No photos or videos found.",
    "attachmentPermissionRationale" to "Allow access to photos and videos to show your gallery here.",
    "attachmentUsePhotoPicker" to "Choose with Android",
    "attachmentCameraPermission" to "Camera permission is needed to take a photo or video.",
    "attachmentMicrophonePermission" to "Microphone permission is needed to record video with sound.",
    "attachmentPhotoMode" to "Photo",
    "attachmentVideoMode" to "Video",
    "attachmentTakePhoto" to "Take photo",
    "attachmentStartVideo" to "Record",
    "attachmentSend" to "Send",
    "attachmentSelectedSuffix" to "selected",
    "attachmentSelectionLimit" to "Select up to 10 items.",
    "attachmentMoveEarlier" to "Move earlier",
    "attachmentMoveLater" to "Move later",
    "attachmentRemove" to "Remove",
    "fileBrowserInternalStorage" to "Internal Storage",
    "fileBrowserInternalSubtitle" to "Browse folders & storage",
    "fileBrowserAppFolder" to "GhostKey",
    "fileBrowserAppSubtitle" to "Browse the app's folder",
    "fileBrowserGalleryShortcut" to "Gallery",
    "fileBrowserGallerySubtitle" to "Send uncompressed photos & videos",
    "fileBrowserSystemPicker" to "Browse system files",
    "fileBrowserSystemSubtitle" to "Open Android document picker",
    "fileBrowserRecentFiles" to "Recent Files",
    "fileBrowserNoFiles" to "No files found in this folder.",
    "allowAllFilesBtn" to "Allow File Access",
    "allowAllFilesRationale" to "Allow file access to list Docs & Archives directly here (Android restricts them by default).",
    "allowAudioAccessBtn" to "Allow Audio Access",
    "allowAudioRationale" to "Allow audio permission to list MP3, M4A, WAV & voice files on your device.",
    "searchFilesPlaceholder" to "Search files by name...",
    "mediaViewerClose" to "Close media preview",
    "mediaViewerPlay" to "Play video",
    "mediaViewerPause" to "Pause video",
    "mediaViewerSeek" to "Seek video",
    "mediaViewerLoading" to "Loading video...",
    "mediaViewerImageError" to "Could not display this image.",
    "mediaViewerVideoError" to "Could not play this video.",
    "pollCreateTitle" to "Create poll",
    "pollQuestion" to "Question",
    "pollOptionPlaceholder" to "Option",
    "pollAddOption" to "Add option",
    "pollCreateAction" to "Create",
    "pollVoted" to "You voted",
    "pollVoteCount" to "votes",
    "pollVoteCountSingular" to "vote",
    "pollSelectPrompt" to "Choose one answer",
    "pollPrivacyNote" to "One vote per person · Totals shown; encrypted votes remain signed by sender.",

    "youLabel" to "You",
    "peerLabel" to "Peer",
    "memberLabel" to "Member",
    "attachmentFallbackLabel" to "Attachment",
    "todayLabel" to "Today",
    "yesterdayLabel" to "Yesterday",
    "copyAction" to "Copy",
    "copiedNotice" to "Copied",
    "messageInfoAction" to "Message Info",
    "deleteMessageAction" to "Delete",
    "pinAction" to "Pin",
    "unpinAction" to "Unpin",
    "muteAction" to "Mute",
    "archiveAction" to "Archive",
    "unarchiveAction" to "Unarchive",
    "pendingRequestsChip" to "Contact Requests",
    "peerInfoTitle" to "Contact Info",
    "peerVerifiedBadge" to "Verified Identity",
    "peerUnverifiedBadge" to "Unverified Safety Code",
    "messageDetailsTitle" to "Encryption & Delivery",
    "signatureLabel" to "PGP Signature",
    "transportLabel" to "Transport",
    "signatureVerified" to "Verified Ed25519 Signature",
    "signatureUnverified" to "Unverified / Unsigned",
    "transportTorRelay" to "Tor Onion Relay",
    "transportLanMesh" to "Local Wi-Fi Mesh",
    "transportBleMesh" to "BLE Mesh Relay",
    "transportQueued" to "Queued in RAM",
    "transportFailed" to "Delivery Failed",
    "captionPlaceholder" to "Add a caption...",
    "fileFilterAll" to "All",
    "fileFilterDocs" to "Docs",
    "fileFilterArchives" to "Archives",
    "fileFilterAudio" to "Audio",
    "folderLabel" to "Folder",
    "retakePhotoBtn" to "Retake",
    "usePhotoBtn" to "Use Photo",
    "scrambleKeypadTitle" to "Scrambled Lock Keypad",
    "scrambleKeypadSubtitle" to "Randomize 0–9 positions on the Lock Screen to prevent shoulder-surfing",
    "stealthSheetBody" to "GhostKey enforces Android FLAG_SECURE across all screens, blocking screenshots, screen recordings, and recents previews. Messages remain in volatile RAM.",
    "flagSecureStatusTitle" to "Screen Capture Protection",
    "flagSecureStatusSubtitle" to "FLAG_SECURE active on all app windows",
    "pasteFromClipboardBtn" to "Paste From Clipboard",
    "publicKeyBlockLabel" to "PGP Public Key Block",
    "addContactGuide" to "Paste the peer's OpenPGP Public Key or Contact Card JSON. Drop ID and fingerprint are verified locally.",
    "createGroupGuide" to "Every group message is individually encrypted and signed for each member.",
    "groupNameLabel" to "Group Name",
    "membersSectionLabel" to "Members",
    "noContactsAvailable" to "No contacts available yet.",
    "createAction" to "Create",
    "introduceGuidePrefix" to "Select a contact to introduce to",
    "introduceAction" to "Introduce",
    "safetyCodeGuide" to "Compare these %d digits with your peer out-of-band. If they match, your keys have not been intercepted:",
    "markPeerVerifiedLabel" to "Mark Peer as Verified",
    "doneBtn" to "Done",
    "closeBtn" to "Close",
    "replaceIdentityWarning" to "This replaces your OpenPGP keypair and Drop ID. Peers will need your new public key to message you.",
    "replaceIdentityBtn" to "Replace Identity",
    "myQrGuide" to "Scan this QR code in person to exchange keys and verify safety codes instantly.",
    "copyContactCardBtn" to "Copy Contact Card",
    "scanQrFromImageBtn" to "Scan QR from Image",
    "yourQrHint" to "Your QR code — let the other person scan this",
    "peerDetectedTitle" to "Peer Detected",
    "safetyCodeCompareHint" to "Safety Code (Compare both screens)",
    "trustAndAddBtn" to "Trust & Add",
    "cameraPermissionNeeded" to "Camera Permission Needed",
    "grantCameraBtn" to "Grant Camera",
    "securityHealthTitle" to "Security & Network Health",
    "networkMeshGroup" to "Network & Mesh",
    "torRelayLabel" to "Tor Relay",
    "torEngineLabel" to "Tor Engine",
    "localMeshPeersLabel" to "Local & Mesh Peers",
    "antiForensicsGroup" to "Anti-Forensics",
    "screenCaptureBlockLabel" to "Screen Capture Block",
    "flagSecureActiveValue" to "Blocked (screenshots & recents)",
    "storageModeLabel" to "Storage Mode",
    "storageEphemeralValue" to "Ephemeral RAM-Only",
    "storageKeystoreValue" to "Hardware KeyStore + Volatile RAM",
    "duressWipeLabel" to "Duress Panic Wipe",
    "armedValue" to "Armed",
    "notSetValue" to "Not Set",
    "cryptoIdentityGroup" to "Cryptographic Identity",
    "offlineCreateHotspot" to "Create Wi-Fi Direct hotspot if offline",
    "startServerBtn" to "Start Server",
    "stopSharingBtn" to "Stop Sharing",
    "copyLinkBtn" to "Copy Link",
    "disableBtn" to "Disable",
    "backupPassphraseLabel" to "Backup Passphrase",
    "backupPassphraseMinError" to "Use at least 12 characters",
    "encryptBtn" to "Encrypt & Export",
    "copyBtn" to "Copy",
    "restoreBtn" to "Restore",
    "encryptedBackupJsonLabel" to "Encrypted Backup JSON",
    "pasteBackupBtn" to "Paste Backup",
    "identityRestoredNotice" to "Identity restored",
    "quickPairTabSwitchHint" to "One-time 5-minute Tor rendezvous",
    "expiredLabel" to "Expired",

    "noSearchResultsTitle" to "No matching chats",
    "noChatsInFilterTitle" to "No chats here yet",
    "backspaceLabel" to "Backspace",
    "clearKeyLabel" to "Clear",
    "clearKeyShort" to "C",
    "languageToggleLabel" to "Switch language",
    "latencyMsUnit" to "ms",
    "settingsSavedNotice" to "Settings saved",
    "permissionRequiredNotice" to "Permission required to enable this feature",
    "backupEncryptError" to "Could not encrypt backup",
    "backupRestoreError" to "Invalid backup or wrong passphrase",
    "noPeerSelected" to "No peer selected",
    "flashOnLabel" to "Flash on",
    "flashAutoLabel" to "Flash auto",
    "flashOffLabel" to "Flash off",
    "flipCameraLabel" to "Switch camera",
    "unitDaysShort" to "d",
    "unitHoursShort" to "h",
    "unitMinutesShort" to "m",
    "unitSecondsShort" to "s",
    "unitBytes" to "B",
    "unitKilobytes" to "KB",
    "unitMegabytes" to "MB",
    "seekForward5s" to "+5s",
    "seekBackward5s" to "-5s",
    "allowMediaAccessBtn" to "Allow access",
    "duplicatePollOptionError" to "Options must be unique",
    "scrollToBottomLabel" to "Scroll to latest",
    "muteToggleLabel" to "Toggle sound",
    "moreOptionsLabel" to "More options",
    "torEngineArtiLabel" to "Embedded Arti",
    "torEngineFallbackLabel" to "Arti Fallback (Orbot)",
    "torEngineSocksReadyLabel" to "Tor SOCKS Ready",
    "meshLanShort" to "LAN",
    "meshBleShort" to "BLE",
    "meshWifiP2pShort" to "Wi-Fi P2P",
    "quickPairOneUseSuffix" to "One-time use",
    "quickPairInputPlaceholder" to "XXXXX-XXXXX / Link",
    "quickPairShareHeader" to "GhostKey 5-min Invite:",
    "quickPairShareAppLink" to "App Link:",
    "quickPairShareCode" to "Code:",
    "downloadsServedLabel" to "downloads",
    "openPgpProtocolTag" to "GhostKey · OpenPGP",
    "invalidKeyError" to "Paste a valid OpenPGP public key or contact card",
    "groupNameRequiredError" to "Enter a group name",
    "qrDecodeError" to "No valid GhostKey QR found",

    "unverifiedContactBannerText" to "Safety Number not verified yet. Compare codes out-of-band before trusting this key.",
    "verifySafetyNumberBtn" to "Verify Safety Number",
    "transportDeliveredE2ee" to "Delivered (Verified E2EE Receipt)",
    "e2eeReceiptsTitle" to "E2EE Delivery Receipts",
    "e2eeReceiptsSubtitle" to "Send and verify signed end-to-end delivery receipts for accepted contacts",
    "backupRelayUrlLabel" to "Backup Relay URL (optional)",
    "backupRelayPlaceholder" to "http://backup...onion:8765",
    "splitRoutingTitle" to "Dual-Send Failover",
    "splitRoutingSubtitle" to "Send outgoing ciphertexts to both primary and backup relays simultaneously",
    "relayTrustSectionTitle" to "Relay Trust Disclosure",
    "relayTrustSubtitle" to "Inspect active endpoints, server build SHA-256 hash, and relay visibility limits",
    "activeRelayLabel" to "Active Relay",
    "backupRelayDisplayLabel" to "Backup Relay",
    "relayBuildHashLabel" to "Reported Build SHA-256",
    "relayRamOnlyLabel" to "RAM-Only Mailboxes",
    "relayRamOnlyYes" to "Yes (Zero Disk)",
    "relayWebUiServingLabel" to "Relay Web UI Serving",
    "relayWebUiDisabledValue" to "Disabled (API-only)",
    "relayWebUiEnabledValue" to "Enabled (Relay-served)",
    "relayCanObserveTitle" to "What a relay CAN observe",
    "relayCanObserveItems" to "• Blind Drop-IDs and 5-minute rendezvous slot IDs\n• Padded ciphertext sizes and Tor/HTTP timing\n• Number of buffered encrypted blobs awaiting ACK",
    "relayCannotObserveTitle" to "What a relay CANNOT observe",
    "relayCannotObserveItems" to "• Plaintext messages, media, polls, or reactions\n• Ed25519 sender identity or signatures (inside PGP)\n• Private keys, mailbox readTokens, or group keys",
    "refreshBtn" to "Refresh",
    "noneConfiguredValue" to "None configured",
    "unavailableValue" to "Unavailable",

    "importRelayBtn" to "Import Relay (QR / Link)",
    "importRelayTitle" to "Import Relay",
    "importRelaySubtitle" to "Scan a self-hosted relay QR code or paste a ghostkey://relay or .onion link",
    "importRelayTabScan" to "Scan QR",
    "importRelayTabPaste" to "Paste Link",
    "importRelayInputPlaceholder" to "ghostkey://relay?url=... or http://...onion",
    "importRelayInspectBtn" to "Inspect & Test Relay",
    "importRelayInvalidError" to "Invalid or insecure relay link. Use a valid v3 .onion address, HTTPS relay, or ghostkey://relay link.",
    "importRelayOnionBadge" to "Tor v3 .onion",
    "importRelayHttpsBadge" to "HTTPS Relay",
    "importRelayLocalBadge" to "Localhost",
    "importRelayBackupBadge" to "Backup Included",
    "importRelayHandshakeTitle" to "Live Handshake Check",
    "importRelayProbing" to "Running live handshake check...",
    "importRelayTorBootstrapHint" to "Bootstrapping Tor circuit for .onion verification...",
    "importRelayRetestBtn" to "Re-test",
    "importRelayConnectBtn" to "Connect & Switch Relay",
    "importRelaySaveBackupBtn" to "Save as Backup Relay",
    "importRelayChangeBtn" to "Scan / Paste Another",
    "importRelayConnectedNotice" to "Relay updated — connecting now",
    "importRelayBackupSavedNotice" to "Backup relay saved",
    "shareRelayLinkBtn" to "Copy Relay Deep Link",
    "shareRelayQrTitle" to "Share Relay Config",
    "shareRelayQrSubtitle" to "Let contacts import your relay in one tap via QR or ghostkey://relay link",

    "ghostRelayTitle" to "Ghost Relay Companion",
    "ghostRelayInstalledSubtitle" to "Ghost Relay installed — tap to open companion relay app",
    "ghostRelayGuideSubtitle" to "Turn a spare Android phone into a private RAM-only Tor v3 relay",
    "ghostRelaySheetTitle" to "Zero-Server Phone Mode",
    "ghostRelaySheetSubtitle" to "Host your own blind Tor v3 relay on a spare Android phone — no VPS or cloud required",
    "ghostRelaySheetBody" to "Ghost Relay (com.ghostkey.relay) runs a 100% RAM-only, zero-inspection dead-drop mailbox on any spare Android phone plugged into Wi-Fi and a charger.",
    "ghostRelaySheetSteps" to "1. Install Ghost Relay on a spare phone (or this phone for ad-hoc testing).\n2. Start the relay to generate a private Tor v3 .onion address and QR code.\n3. Tap Send to GhostKey or scan its QR using Import Relay below.",
    "ghostRelayOpenBtn" to "Open Ghost Relay",

    "settingsCategoryCore" to "General & Privacy",
    "settingsCategoryPreferences" to "Network & Keys",
    "settingsNetworkEndpointsGroup" to "Relay Endpoints",
    "settingsRoutingGroup" to "Tor & Routing",
    "settingsRelayToolsGroup" to "Trust, Sharing & Companion",
    "settingsAppLockGroup" to "App Lock & PIN",
    "settingsMessagingPrivacyGroup" to "Messaging Privacy",
    "settingsAntiForensicsGroup" to "Anti-Forensics & Stealth",
    "settingsDangerZoneGroup" to "Danger Zone",
    "settingsAppearanceBgTitle" to "Appearance & Language",
    "settingsSummaryProtected" to "Protected",
    "settingsSummaryRamOnly" to "RAM-Only",
    "settingsSummaryPinSet" to "PIN",
    "settingsSummaryActive" to "Active",
    "settingsSummaryNotConfigured" to "Not configured",

    "mediaProtectedRamOnlyChip" to "RAM-Only",
    "mediaAllowSaveChip" to "Allow Save",
    "mediaProtectedHint" to "Protected: recipient views in RAM only",
    "mediaAllowSaveHint" to "Recipient can save & share externally",
    "mediaSaveBtn" to "Save to Device",
    "mediaShareBtn" to "Share",
    "mediaSavedNotice" to "Saved to device",
    "mediaSaveFailedNotice" to "Could not save file",

    "scheduleMessageTitle" to "Schedule Message",
    "schedulePreset15m" to "+15 min",
    "schedulePreset1h" to "+1 hour",
    "schedulePreset3h" to "+3 hours",
    "schedulePresetTomorrow9" to "Tomorrow 09:00",
    "scheduleTodayLabel" to "Today",
    "scheduleTomorrowLabel" to "Tomorrow",
    "scheduleConfirmBtn" to "Schedule",
    "scheduleQueueTitle" to "Scheduled Messages",
    "scheduleSendNowBtn" to "Send Now",
    "scheduleRamOnlyNote" to "Queued in volatile RAM only; cleared if app is closed or restarted.",
    "scheduleEncryptedNote" to "Encrypted in Android Keystore until sent, then immediately wiped.",
    "persistScheduledTitle" to "Persist Scheduled Queue",
    "persistScheduledSubtitle" to "Keep scheduled messages encrypted until sent (RAM-only when off)",
    "scheduleMustBeFutureError" to "Choose a time at least 1 minute in the future.",
    "scheduledQueuedNotice" to "Message scheduled",
    "scheduleSendLongPressHint" to "Tip: Hold Send to schedule a message",
    "scheduleDetectedPrefix" to "Schedule for",

    "avatarPrivacyTitle" to "Profile Photo Privacy",
    "avatarPrivacySubtitle" to "Choose who sees your photo",
    "avatarPrivacyUnverifiedNote" to "Unverified contacts are always blocked from seeing your profile photo automatically.",
    "avatarPrivacyAllVerified" to "All Verified Contacts",
    "avatarPrivacyAllowList" to "Only Selected Verified Contacts",
    "avatarPrivacyBlockList" to "All Verified Except...",
    "avatarPrivacyNobody" to "Nobody",
    "avatarPrivacyNoVerifiedHint" to "No verified contacts yet. Verify a contact's safety number first.",
    "avatarPrivacySelectedSuffix" to "selected",
    "avatarPrivacySelectedContactsLabel" to "Verified Contacts",
    "avatarPrivacySavedNotice" to "Profile photo privacy updated",

    "quickReactionsTitle" to "Quick Reactions",
    "quickReactionsSubtitle" to "Customize the emojis shown when long-pressing a message",
    "quickReactionsHint" to "Tap an active emoji to remove it (min 1).",
    "quickReactionsCustomPlaceholder" to "Type or paste any emoji",
    "quickReactionsAddBtn" to "Add",
    "quickReactionsResetBtn" to "Reset Defaults",
    "quickReactionsSavedNotice" to "Quick reactions updated",
    "quickReactionsMaxNotice" to "Maximum 12 quick reactions allowed",
    "customizeReactionsAction" to "Customize Reactions",

    "chatFoldersTitle" to "Chat Folders",
    "chatFoldersNewBtn" to "New Folder",
    "chatFoldersEditTitle" to "Edit Folder",
    "chatFoldersCreateTitle" to "Create Chat Folder",
    "chatFoldersNameLabel" to "Folder Name",
    "chatFoldersNamePlaceholder" to "e.g. Work, Family, Team",
    "chatFoldersSelectChatsLabel" to "Included Chats",
    "chatFoldersEmptyHint" to "Create custom folders to organize your chats into tabs.",
    "chatFoldersDeleteBtn" to "Delete Folder",
    "chatFoldersAddToFolderAction" to "Add to Folder",
    "chatFoldersManageAction" to "Manage Folders",
    "chatFoldersChatsCountSuffix" to "chats",
    "chatFoldersSavedNotice" to "Folder saved",
    "chatFoldersDeletedNotice" to "Folder deleted",

    "fontSizeTitle" to "Font Size",
    "fontSizeSmall" to "Small",
    "fontSizeDefault" to "Default",
    "fontSizeLarge" to "Large",
    "fontSizeExtraLarge" to "XL",
    "useSystemFontTitle" to "Use System Font",
    "useSystemFontSubtitle" to "Switch from GhostKey sans-serif to your device's default system typeface",
    "fontPreviewLabel" to "Preview",
    "fontPreviewSample" to "Messages stay readable across English & العربية at this size.",
    "chatCustomizationSection" to "Chat Customization",

    "remindMeLaterBtn" to "Remind Later",
    "searchInChatAction" to "Search in Chat",

    "savedMessagesToggleTitle" to "Show Saved Messages",
    "savedMessagesToggleSubtitle" to "Off (default). Turn on to pin a private self-chat for volatile in-memory notes (wiped on exit).",

    "onboardingPrimerTitle" to "How GhostKey Protects You",
    "onboardingPrimerSubtitle" to "Zero-trust architecture built so no server or outsider can read your chats.",
    "onboardingZeroTrustTitle" to "Zero-Trust E2EE & Blind Relay",
    "onboardingZeroTrustBody" to "Your keys stay on this device and chats live in RAM only—no accounts, no servers reading your messages.",
    "onboardingBackupRelayTitle" to "Backup Relay Failover",
    "onboardingBackupRelayBody" to "Route chats through a private Tor relay you control, with automatic backup failover if it goes offline.",
    "onboardingMeshTitle" to "Offline Mesh (LAN · BLE · Wi-Fi)",
    "onboardingMeshBody" to "Chat directly with nearby people over Wi-Fi or Bluetooth even without internet.",

    "noRelayYetBtn" to "Don't have a relay yet? Set up now",
    "relayWizardTitle" to "Relay Setup Assistant",
    "relayWizardSubtitle" to "Choose your setup to get the fastest, safest connection path.",
    "relayWizardQuestion" to "What hardware or environment do you have available?",
    "relayWizardOptPhoneTitle" to "Another Android phone (or just this phone)",
    "relayWizardOptPhoneSub" to "No PC or server needed — turn an Android phone into your private .onion relay.",
    "relayWizardOptServerTitle" to "PC, VPS, or Raspberry Pi",
    "relayWizardOptServerSub" to "Run a dedicated 24/7 Docker / Node.js relay with automatic Tor hidden service.",
    "relayWizardOptOfflineTitle" to "No Internet / Nearby devices only",
    "relayWizardOptOfflineSub" to "Chat over local Wi-Fi LAN, Bluetooth Mesh, or Wi-Fi Direct without any relay.",
    "relayWizardRecLabel" to "Recommended for you",
    "relayWizardRecGhostRelayTitle" to "Ghost Relay App",
    "relayWizardRecGhostRelayBody" to "Install or open the Ghost Relay companion app on a spare Android phone (recommended for 24/7 uptime) or in Same-Device Ad-Hoc mode on this phone, then scan its QR code.",
    "relayWizardRecSelfHostTitle" to "Self-Hosted GhostKey Relay (Docker / Node.js)",
    "relayWizardRecSelfHostBody" to "Deploy the official RAM-only Node.js + Tor container on your server or PC. Once it boots, scan its generated QR code or paste the .onion invite link.",
    "relayWizardRecOfflineTitle" to "Offline Mesh Transport",
    "relayWizardRecOfflineBody" to "Skip relay setup for now. You can add contacts via QR code and message nearby peers over LAN, BLE Mesh, or Wi-Fi Direct—and add a relay anytime in Settings.",
    "relayWizardOpenGhostRelayBtn" to "Open Ghost Relay",
    "relayWizardUseOfflineBtn" to "Continue Without Relay (Offline Mesh)",
    "relayWizardImportBtn" to "Import Relay QR / Link",
    "relayWizardCopyRepoBtn" to "Copy Self-Hosting Guide Link",

    "shareTargetTitle" to "Share to GhostKey",
    "shareTargetSubtitle" to "Select contacts or groups",
    "shareTargetSearchPlaceholder" to "Search contacts and groups...",
    "shareTargetTabAll" to "All",
    "shareTargetTabContacts" to "Contacts",
    "shareTargetTabGroups" to "Groups",
    "shareTargetEmpty" to "No contacts or groups available yet. Pair a contact or create a group first.",
    "shareTargetItemsAttachedSuffix" to "item(s) ready to encrypt & send",
    "shareTargetTextPreviewLabel" to "Shared text",
    "shareTargetCaptionPlaceholder" to "Add a caption (optional)...",
    "shareTargetSendBtn" to "Send",
    "shareTargetSentNoticePrefix" to "Encrypted & sent to",
    "shareTargetChatsSuffix" to "chat(s)"
))

val ArStrings = AppStrings(mapOf(
    "appName" to "GhostKey",
    "navChats" to "المحادثات",
    "navSettings" to "الإعدادات",
    "navProfile" to "ملفي",

    "statusConnected" to "متصل عبر Tor",
    "statusConnecting" to "جاري بناء مسار Tor...",
    "statusTorNotRunning" to "Tor غير مشغّل",
    "statusTimedOut" to "انتهت مهلة الاتصال",
    "statusAuthFailed" to "فشل مصادقة الصندوق",
    "statusDisconnected" to "غير متصل",

    "welcomeSubtitle" to "مراسلة مشفّرة بالكامل عبر Tor وشبكة Mesh المحلية.",
    "welcomeStart" to "ابدأ",
    "identityTitle" to "هويتك",
    "identitySubtitle" to "اختر اسماً للعرض. أضف خادم Tor الآن أو تخطَّه لاستخدام شبكة Mesh محلياً.",
    "displayNameLabel" to "الاسم المستعار",
    "displayNamePlaceholder" to "مثال: Shadow, أحمد",
    "relayUrlLabel" to "عنوان الـ Relay (اختياري)",
    "relayUrlPlaceholder" to "https://... أو http://...\u2066\u200E.onion\u200E\u2069:8765",
    "testConnection" to "اختبار الاتصال",
    "testingConnection" to "جاري الاختبار...",
    "connectionOkPrefix" to "متاح",
    "connectionFailedPrefix" to "فشل",
    "ephemeralToggleTitle" to "هوية مؤقتة",
    "ephemeralToggleSubtitle" to "تبقى الرسائل في الذاكرة المؤقتة (RAM) دائماً. فعّل لمسح المفاتيح وجهات الاتصال عند الإغلاق.",
    "continueBtn" to "متابعة",
    "backBtn" to "رجوع",
    "skipBtn" to "تخطي",
    "pinTitle" to "اختر رمز القفل",
    "pinSubtitle" to "أدخل رمز PIN من 6 أرقام لحماية هويتك.",
    "pinConfirmTitle" to "تأكيد الرمز",
    "pinConfirmSubtitle" to "أعد إدخال الأرقام الـ 6 للتحقق.",
    "pinMismatchError" to "الرمزان غير متطابقين. حاول مرة أخرى.",
    "pinSecurityNote" to "اختياري · يقفل ويحمي هويتك المخزنة على هذا الجهاز، ولا يمكن استرجاعه عند نسيانه.",
    "keygenTitle" to "جاري تجهيز المفاتيح",
    "keygenSubtitle" to "توليد مفاتيح Ed25519 و X25519 محلياً في الذاكرة...",

    "chatsTitle" to "GhostKey",
    "searchPlaceholder" to "بحث في المحادثات...",
    "segmentAll" to "الكل",
    "segmentPrivate" to "فردي",
    "segmentGroup" to "مجموعات",
    "archivedHeader" to "المحادثات المؤرشفة",
    "emptyChatsTitle" to "مفيش محادثات لسه",
    "emptyChatsSubtitle" to "أضف المفتاح العام لصاحبك أو امسح رمز QR وجهاً لوجه لبدء المحادثة.",
    "addContactBtn" to "إضافة صاحب",
    "newDirectChat" to "محادثة فردية جديدة",
    "scanQrPair" to "اقتران بالـ QR وجهاً لوجه",
    "newEncryptedGroup" to "إنشاء مجموعة مشفرة",
    "clearHistory" to "مسح السجل",
    "clearForBothAction" to "مسح عند الطرفين",
    "clearForBothConfirmTitle" to "مسح المحادثة عند الطرفين؟",
    "clearForBothConfirmBody" to "سيتم مسح كل الرسائل من جهازك فوراً، وإرسال أمر مشفر وموقّع للطرف التاني لمسح المحادثة من ذاكرته أيضاً.",
    "deleteChat" to "حذف",
    "pauseRecordingAction" to "إيقاف مؤقت",
    "resumeRecordingAction" to "استئناف",
    "deleteContactAction" to "حذف جهة الاتصال",
    "turnOffSavedMessagesAction" to "إيقاف الرسائل المحفوظة",
    "turnOffSavedMessagesConfirmTitle" to "إيقاف الرسائل المحفوظة؟",
    "turnOffSavedMessagesConfirmBody" to "سيتم إخفاء محادثة الرسائل المحفوظة من قائمة المحادثات. ملاحظاتك تبقى على هذا الجهاز وتظهر مرة أخرى عند إعادة التفعيل. لا يتم حذف أي شيء.",
    "leaveGroupAction" to "مغادرة المجموعة",
    "selectAll" to "تحديد الكل",
    "selectedCountSuffix" to "محدد",

    "encryptedChatDefaultTitle" to "محادثة مشفرة",
    "membersSuffix" to "أعضاء",
    "directSessionSubtitle" to "تشفير طرفي · PGP",
    "groupSessionSubtitle" to "تشفير طرفي · PGP موقّع",
    "messageInputPlaceholder" to "رسالة مشفرة...",
    "cancelBtn" to "إلغاء",
    "replyPrefix" to "رد على",
    "encryptedPlaceholderTitle" to "رسالة OpenPGP مشفرة",
    "encryptedPlaceholderSubtitle" to "اضغط لفك التشفير بمفتاحك الخاص",
    "emptyChatMessagesTitle" to "مشفر من الطرف للطرف",
    "emptyChatMessagesSubtitle" to "الرسائل في الذاكرة المؤقتة فقط وتمر عبر Tor.",
    "safetyCodeAction" to "رمز الأمان (Safety Code)",
    "disappearingTimerAction" to "مؤقت اختفاء الرسائل",
    "introduceContactAction" to "تقديم جهة اتصال",
    "keyChangedWarningText" to "تغيّر مفتاح تشفير هذا الشخص. تحقق من رمز الأمان.",
    "verifyNowBtn" to "تحقق",
    "dismissBtn" to "تجاهل",
    "timerTitle" to "مؤقت اختفاء الرسائل",
    "timerOff" to "متوقف (لا تُحذف)",

    "voiceNoteLabel" to "رسالة صوتية",
    "contactIntroTitle" to "توصية جهة اتصال",
    "addIntroducedContact" to "إضافة جهة الاتصال",

    "settingsTitle" to "الإعدادات",
    "saveBtn" to "حفظ",
    "appearanceSection" to "العرض واللغة",
    "languageTitle" to "اللغة",
    "themeTitle" to "الثيم",
    "themeLight" to "فاتح",
    "themeDark" to "داكن",
    "themeSystem" to "النظام",
    "networkSection" to "شبكة Tor والـ Relay",
    "routeViaTorTitle" to "توجيه الاتصال عبر Tor",
    "routeViaTorSubtitle" to "محرك Arti المدمج مع دعم Orbot الاحتياطي",
    "relayAutoConnectHint" to "يتم حفظ العنوان والاتصال تلقائياً فور إدخال رابط \u2066http://…onion\u2069 أو \u2066https://\u2069 صحيح.",
    "relayInvalidUrlHint" to "أدخل عنوان \u2066http://…onion\u2069 (56 حرفاً) أو رابط \u2066https://\u2069 صحيح.",
    "backupRelayExplanation" to "خادم احتياطي مشترك للتحويل التلقائي عند تعطل الأساسي. اضبط نفس العنوان مع جهات اتصالك.",
    "backupSameAsPrimaryHint" to "يجب أن يختلف الـ Relay الاحتياطي عن الخادم الأساسي.",
    "reconnectNowBtn" to "إعادة الاتصال الآن",
    "copyDiagnosticsBtn" to "نسخ تقرير التشخيص",
    "notificationsSection" to "الخلفية والخصوصية",
    "keepTorAliveTitle" to "إبقاء Tor نشطاً بالخلفية",
    "keepTorAliveSubtitle" to "استقبال فوري بدون خدمات جوجل",
    "lockScreenStealthTitle" to "خصوصية شاشة القفل",
    "lockScreenStealthSubtitle" to "إخفاء المرسل والمحتوى من شاشة القفل",
    "privacySection" to "الأمان والقفل",
    "deviceLockTitle" to "طلب قفل الجهاز",
    "deviceLockSubtitle" to "قفل التطبيق تلقائياً بحماية الجهاز",
    "biometricUnlockTitle" to "الفتح بالبصمة",
    "biometricUnlockSubtitle" to "الفتح بالبصمة أو الوجه بدلاً من الرمز السري",
    "appPinTitle" to "رمز قفل التطبيق",
    "appPinActiveSubtitle" to "مفعّل (اضغط للتغيير أو الإلغاء)",
    "appPinDisabledSubtitle" to "معطّل (اضغط لتعيين رمز من 6 أرقام)",
    "duressPinTitle" to "رمز الطوارئ للمسح الفوري",
    "duressPinActiveSubtitle" to "مفعّل — يمسح كل المفاتيح فوراً بصمت",
    "duressPinDisabledSubtitle" to "معطّل (اضغط لتعيين رمز مسح طوارئ)",
    "cryptoBackupSection" to "التشفير والنسخ الاحتياطي",
    "exportPublicKeyTitle" to "نسخ المفتاح العام",
    "exportPublicKeySubtitle" to "ينسخ المفتاح و \u2066Drop ID\u2069 (يُمسح تلقائياً)",
    "generateNewIdentityTitle" to "توليد هوية جديدة",
    "generateNewIdentitySubtitle" to "استبدال المفاتيح و \u2066Drop ID\u2069 بهوية جديدة",
    "exportBackupTitle" to "تصدير نسخة احتياطية مشفرة",
    "exportBackupSubtitle" to "نسخة احتياطية مشفّرة للهوية بـ \u2066AES-256\u2069",
    "importBackupTitle" to "استعادة نسخة احتياطية مشفرة",
    "importBackupSubtitle" to "استرجاع المفاتيح وجهات الاتصال والمجموعات",
    "offlineMeshSection" to "الشبكة المحلية (Mesh)",
    "offlineMeshGuide" to "سيب «الاتصال عبر Tor» مفعّل عادي — التطبيق بيحوّل تلقائياً للشبكة القريبة لو الإنترنت أو Tor مفصول.\nالخطوات: (١) أضيفوا مفاتيح بعض بالباركود أو النسخ أولاً، (٢) فعّل البلوتوث والموقع (Location) على الجهازين، (٣) شغّل خيار الميش وابعت من الشات بشكل طبيعي.",
    "meshPeersShort" to "أجهزة",
    "meshOffShort" to "متوقف",
    "meshAutoShort" to "تلقائي",
    "bleMeshTitle" to "شبكة البلوتوث (BLE Mesh)",
    "bleMeshSubtitle" to "يتطلب تفعيل البلوتوث والموقع (يعمل تلقائياً عند انقطاع الإنترنت/Tor)",
    "wifiDirectTitle" to "شبكة Wi-Fi Direct",
    "wifiDirectSubtitle" to "اتصال واي فاي مباشر بين الهواتف القريبة دون راوتر أو إنترنت",
    "offlineShareTitle" to "مشاركة التطبيق أوفلاين",
    "offlineShareSubtitle" to "مشاركة تطبيق GhostKey عبر شبكة Wi-Fi المحلية بدون إنترنت",

    "profileTitle" to "الملف الشخصي",
    "editAvatarHint" to "اضغط على الصورة لتغييرها (بدون بيانات EXIF)",
    "changePhotoBtn" to "تغيير الصورة",
    "dropIdLabel" to "معرّف الاستقبال (Drop ID)",
    "fingerprintLabel" to "بصمة المفتاح (Fingerprint)",
    "myQrButton" to "رمز QR",
    "scanQrButton" to "مسح QR",
    "copyPublicKeyButton" to "نسخ المفتاح العام",
    "panicWipeButton" to "تدمير فوري",
    "panicWipeConfirmTitle" to "تنفيذ التدمير الفوري؟",
    "panicWipeConfirmBody" to "سيتم مسح جميع مفاتيح التشفير وجهات الاتصال والمجموعات والرسائل من الذاكرة فوراً. لا يمكن التراجع عن هذا الإجراء دون نسخة احتياطية.",

    "lockScreenHeader" to "التطبيق مقفول",
    "lockScreenSubtitle" to "أدخل رمز القفل لفتح جلستك المشفرة",
    "invalidPinError" to "الرمز غير صحيح. حاول مرة أخرى.",
    "deviceLockFallback" to "استخدام قفل الجهاز",

    "quickPairAction" to "ربط سريع",
    "quickPairTitle" to "ربط سريع",
    "quickPairTabCreate" to "إنشاء رابط",
    "quickPairTabRedeem" to "إدخال كود / رابط",
    "quickPairGenerateBtn" to "إنشاء رابط وكود الدعوة",
    "quickPairRedeemBtn" to "فحص ومعاينة",
    "quickPairCopyLink" to "نسخ الرابط",
    "quickPairCopyCode" to "نسخ الكود",
    "quickPairShareBtn" to "مشاركة الرابط",
    "quickPairPreviewTitle" to "دعوة تواصل موثقة",
    "quickPairAcceptBtn" to "قبول وبدء المحادثة",
    "quickPairDeclineBtn" to "رفض",
    "acceptRequestBtn" to "قبول",
    "declineRequestBtn" to "رفض",
    "allowContactRequestsTitle" to "استقبال طلبات الإضافة",
    "allowContactRequestsSubtitle" to "تنبيه لقبول أو رفض طلبات الربط السريع",
    "allowUnverifiedMessagesTitle" to "السماح برسائل غير موثقة",
    "allowUnverifiedMessagesSubtitle" to "السماح لأصحاب طلبات الإضافة بإرسال النصوص والوسائط قبل قبولهم",
    "messageRequestsTitle" to "طلبات المراسلة",
    "openRequestBtn" to "فتح",
    "unverifiedRequestNotice" to "طلب مراسلة غير موثق. اقبل الطلب لإضافة هذا الشخص إلى جهات الاتصال.",
    "unverifiedRequestBadge" to "طلب غير موثق",
    "savedMessagesTitle" to "الرسائل المحفوظة",
    "savedMessagesSubtitle" to "ملاحظات خاصة · هذا الجهاز",
    "requestReplyDisabled" to "اقبل الطلب قبل الرد.",
    "requestContentRestricted" to "اقبل جهة الاتصال لإرسال استطلاعات أو محتوى خاص آخر.",
    "waitingForContactAcceptance" to "بانتظار قبول الطرف الآخر أو السماح بالرسائل غير الموثقة.",

    "attachmentTitle" to "المرفقات",
    "attachmentGallery" to "المعرض",
    "attachmentFiles" to "الملفات",
    "attachmentContacts" to "جهات الاتصال",
    "attachmentVoice" to "صوت",
    "attachmentPolls" to "استطلاع",
    "attachmentAllMedia" to "الأحدث",
    "attachmentPhotos" to "الصور",
    "attachmentVideos" to "الفيديوهات",
    "attachmentNoMedia" to "لا توجد صور أو فيديوهات.",
    "attachmentPermissionRationale" to "اسمح بالوصول إلى الصور والفيديوهات لعرضها هنا.",
    "attachmentUsePhotoPicker" to "الاختيار عبر أندرويد",
    "attachmentCameraPermission" to "يلزم إذن الكاميرا لالتقاط صورة أو فيديو.",
    "attachmentMicrophonePermission" to "يلزم إذن الميكروفون لتسجيل فيديو مع الصوت.",
    "attachmentPhotoMode" to "صورة",
    "attachmentVideoMode" to "فيديو",
    "attachmentTakePhoto" to "التقاط صورة",
    "attachmentStartVideo" to "تسجيل",
    "attachmentSend" to "إرسال",
    "attachmentSelectedSuffix" to "محدد",
    "attachmentSelectionLimit" to "يمكنك اختيار 10 عناصر كحد أقصى.",
    "attachmentMoveEarlier" to "تحريك للأعلى",
    "attachmentMoveLater" to "تحريك للأسفل",
    "attachmentRemove" to "إزالة",
    "fileBrowserInternalStorage" to "التخزين الداخلي",
    "fileBrowserInternalSubtitle" to "استعراض المجلدات والتخزين",
    "fileBrowserAppFolder" to "GhostKey",
    "fileBrowserAppSubtitle" to "استعراض مجلد التطبيق",
    "fileBrowserGalleryShortcut" to "المعرض",
    "fileBrowserGallerySubtitle" to "تصفح الصور والفيديوهات",
    "fileBrowserSystemPicker" to "استعراض ملفات النظام",
    "fileBrowserSystemSubtitle" to "فتح منتقي مستندات أندرويد",
    "fileBrowserRecentFiles" to "الملفات الأخيرة",
    "fileBrowserNoFiles" to "لا توجد ملفات في هذا المجلد.",
    "allowAllFilesBtn" to "السماح بالوصول للملفات",
    "allowAllFilesRationale" to "اسمح بالوصول للملفات لعرض المستندات والملفات المضغوطة هنا مباشرة (أندرويد يخفيها افتراضياً).",
    "allowAudioAccessBtn" to "السماح بالوصول للصوتيات",
    "allowAudioRationale" to "اسمح بصلاحية الصوتيات لعرض ملفات MP3 وM4A وWAV الموجودة على جهازك.",
    "searchFilesPlaceholder" to "بحث عن ملف بالاسم...",
    "mediaViewerClose" to "إغلاق معاينة الوسائط",
    "mediaViewerPlay" to "تشغيل الفيديو",
    "mediaViewerPause" to "إيقاف الفيديو مؤقتاً",
    "mediaViewerSeek" to "تقديم الفيديو",
    "mediaViewerLoading" to "جارٍ تحميل الفيديو...",
    "mediaViewerImageError" to "تعذّر عرض هذه الصورة.",
    "mediaViewerVideoError" to "تعذّر تشغيل هذا الفيديو.",
    "pollCreateTitle" to "إنشاء استطلاع",
    "pollQuestion" to "السؤال",
    "pollOptionPlaceholder" to "الخيار",
    "pollAddOption" to "إضافة خيار",
    "pollCreateAction" to "إنشاء",
    "pollVoted" to "صوتت",
    "pollVoteCount" to "أصوات",
    "pollVoteCountSingular" to "صوت",
    "pollSelectPrompt" to "اختر إجابة واحدة",
    "pollPrivacyNote" to "صوت واحد لكل شخص · تظهر الإجماليات فقط مع توقيع مشفّر للأصوات.",

    "youLabel" to "أنت",
    "peerLabel" to "الطرف الآخر",
    "memberLabel" to "عضو",
    "attachmentFallbackLabel" to "مرفق",
    "todayLabel" to "اليوم",
    "yesterdayLabel" to "أمس",
    "copyAction" to "نسخ",
    "copiedNotice" to "تم النسخ",
    "messageInfoAction" to "تفاصيل الرسالة",
    "deleteMessageAction" to "حذف",
    "pinAction" to "تثبيت",
    "unpinAction" to "إلغاء التثبيت",
    "muteAction" to "كتم",
    "archiveAction" to "أرشفة",
    "unarchiveAction" to "إلغاء الأرشفة",
    "pendingRequestsChip" to "طلبات الإضافة",
    "peerInfoTitle" to "معلومات جهة الاتصال",
    "peerVerifiedBadge" to "هوية موثّقة",
    "peerUnverifiedBadge" to "رمز الأمان غير موثّق",
    "messageDetailsTitle" to "التشفير والتوصيل",
    "signatureLabel" to "توقيع PGP",
    "transportLabel" to "المسار",
    "signatureVerified" to "توقيع Ed25519 موثّق",
    "signatureUnverified" to "غير موثّق / بدون توقيع",
    "transportTorRelay" to "مرحل Tor Onion",
    "transportLanMesh" to "شبكة Wi-Fi المحلية",
    "transportBleMesh" to "شبكة البلوتوث BLE",
    "transportQueued" to "في قائمة الانتظار (RAM)",
    "transportFailed" to "فشل الإرسال",
    "captionPlaceholder" to "أضف تعليقاً...",
    "fileFilterAll" to "الكل",
    "fileFilterDocs" to "مستندات",
    "fileFilterArchives" to "ملفات مضغوطة",
    "fileFilterAudio" to "صوتيات",
    "folderLabel" to "مجلد",
    "retakePhotoBtn" to "إعادة الالتقاط",
    "usePhotoBtn" to "استخدام الصورة",
    "scrambleKeypadTitle" to "لوحة أرقام عشوائية",
    "scrambleKeypadSubtitle" to "تغيير ترتيب الأرقام 0–9 في شاشة القفل لمنع التجسس البصري",
    "stealthSheetBody" to "يفعّل GhostKey حماية FLAG_SECURE على جميع النوافذ لمنع لقطات الشاشة والتسجيل والمعاينات، وتبقى الرسائل في الذاكرة المؤقتة RAM فقط.",
    "flagSecureStatusTitle" to "حماية الشاشة من التصوير",
    "flagSecureStatusSubtitle" to "حماية FLAG_SECURE نشطة على كل الشاشات",
    "pasteFromClipboardBtn" to "لصق من الحافظة",
    "publicKeyBlockLabel" to "مفتاح PGP العام",
    "addContactGuide" to "الصق المفتاح العام لـ OpenPGP أو بطاقة الاتصال JSON. يتم التحقق من المعرف والبصمة محلياً.",
    "createGroupGuide" to "تُشفَّر كل رسالة وتُوقَّع منفصلة لكل عضو.",
    "groupNameLabel" to "اسم المجموعة",
    "membersSectionLabel" to "الأعضاء",
    "noContactsAvailable" to "لا توجد جهات اتصال متاحة بعد.",
    "createAction" to "إنشاء",
    "introduceGuidePrefix" to "اختر جهة اتصال لتقديمها إلى",
    "introduceAction" to "تقديم",
    "safetyCodeGuide" to "قارن هذه الأرقام (%d رقماً) مع الطرف الآخر وجهاً لوجه. تطابقها يعني عدم اعتراض المفاتيح:",
    "markPeerVerifiedLabel" to "توثيق جهة الاتصال",
    "doneBtn" to "تم",
    "closeBtn" to "إغلاق",
    "replaceIdentityWarning" to "سيتم استبدال زوج مفاتيح OpenPGP ومعرف الاستقبال Drop ID. سيحتاج الآخرون لمفتاحك الجديد لمراسلتك.",
    "replaceIdentityBtn" to "استبدال الهوية",
    "myQrGuide" to "امسح رمز QR وجهاً لوجه لتبادل المفاتيح والتحقق من رمز الأمان فوراً.",
    "copyContactCardBtn" to "نسخ بطاقة الاتصال",
    "scanQrFromImageBtn" to "مسح QR من صورة",
    "yourQrHint" to "رمز QR الخاص بك — دع الطرف الآخر يمسحه",
    "peerDetectedTitle" to "تم العثور على الطرف الآخر",
    "safetyCodeCompareHint" to "رمز الأمان (قارن الشاشتين)",
    "trustAndAddBtn" to "توثيق وإضافة",
    "cameraPermissionNeeded" to "يلزم إذن الكاميرا",
    "grantCameraBtn" to "منح إذن الكاميرا",
    "securityHealthTitle" to "صحة الشبكة والأمان",
    "networkMeshGroup" to "الشبكة والميش",
    "torRelayLabel" to "خادم Tor",
    "torEngineLabel" to "محرك Tor",
    "localMeshPeersLabel" to "الأجهزة القريبة والميش",
    "antiForensicsGroup" to "مكافحة التتبع",
    "screenCaptureBlockLabel" to "منع تصوير الشاشة",
    "flagSecureActiveValue" to "محظور (لقطات الشاشة والمعاينة)",
    "storageModeLabel" to "وضع التخزين",
    "storageEphemeralValue" to "ذاكرة RAM مؤقتة فقط",
    "storageKeystoreValue" to "تشفير KeyStore + ذاكرة RAM",
    "duressWipeLabel" to "مسح الطوارئ (Duress)",
    "armedValue" to "مُفعّل وجاهز",
    "notSetValue" to "غير مُعيّن",
    "cryptoIdentityGroup" to "الهوية التشفيرية",
    "offlineCreateHotspot" to "إنشاء نقطة Wi-Fi Direct عند عدم وجود إنترنت",
    "startServerBtn" to "تشغيل الخادم",
    "stopSharingBtn" to "إيقاف المشاركة",
    "copyLinkBtn" to "نسخ الرابط",
    "disableBtn" to "تعطيل",
    "backupPassphraseLabel" to "كلمة سر النسخة الاحتياطية",
    "backupPassphraseMinError" to "استخدم 12 حرفاً على الأقل",
    "encryptBtn" to "تشفير وتصدير",
    "copyBtn" to "نسخ",
    "restoreBtn" to "استعادة",
    "encryptedBackupJsonLabel" to "نص النسخة الاحتياطية المشفرة (JSON)",
    "pasteBackupBtn" to "لصق النسخة",
    "identityRestoredNotice" to "تمت استعادة الهوية",
    "quickPairTabSwitchHint" to "ربط لمرة واحدة عبر Tor لمدة 5 دقائق",
    "expiredLabel" to "منتهي الصلاحية",

    "noSearchResultsTitle" to "لا توجد محادثات مطابقة",
    "noChatsInFilterTitle" to "لا توجد محادثات هنا بعد",
    "backspaceLabel" to "مسح رقم",
    "clearKeyLabel" to "مسح الكل",
    "clearKeyShort" to "مسح",
    "languageToggleLabel" to "تغيير اللغة",
    "latencyMsUnit" to "مللي ثانية",
    "settingsSavedNotice" to "تم حفظ الإعدادات",
    "permissionRequiredNotice" to "يلزم منح الإذن لتفعيل هذه الميزة",
    "backupEncryptError" to "تعذّر تشفير النسخة الاحتياطية",
    "backupRestoreError" to "نسخة احتياطية غير صالحة أو كلمة سر خاطئة",
    "noPeerSelected" to "لم يتم اختيار جهة اتصال",
    "flashOnLabel" to "الفلاش قيد التشغيل",
    "flashAutoLabel" to "فلاش تلقائي",
    "flashOffLabel" to "إيقاف الفلاش",
    "flipCameraLabel" to "تبديل الكاميرا",
    "unitDaysShort" to "ي",
    "unitHoursShort" to "س",
    "unitMinutesShort" to "د",
    "unitSecondsShort" to "ث",
    "unitBytes" to "بايت",
    "unitKilobytes" to "ك.ب",
    "unitMegabytes" to "م.ب",
    "seekForward5s" to "+5ث",
    "seekBackward5s" to "-5ث",
    "allowMediaAccessBtn" to "السماح بالوصول",
    "duplicatePollOptionError" to "يجب أن تكون الخيارات غير مكررة",
    "scrollToBottomLabel" to "الانتقال لآخر رسالة",
    "muteToggleLabel" to "كتم أو تشغيل الصوت",
    "moreOptionsLabel" to "خيارات إضافية",
    "torEngineArtiLabel" to "محرك Arti المدمج",
    "torEngineFallbackLabel" to "بديل Arti (Orbot)",
    "torEngineSocksReadyLabel" to "Tor SOCKS جاهز",
    "meshLanShort" to "شبكة محلية",
    "meshBleShort" to "بلوتوث",
    "meshWifiP2pShort" to "واي فاي مباشر",
    "quickPairOneUseSuffix" to "استخدام لمرة واحدة",
    "quickPairInputPlaceholder" to "XXXXX-XXXXX / رابط",
    "quickPairShareHeader" to "دعوة GhostKey لمدة 5 دقائق:",
    "quickPairShareAppLink" to "رابط التطبيق:",
    "quickPairShareCode" to "الرمز:",
    "downloadsServedLabel" to "تنزيل",
    "openPgpProtocolTag" to "GhostKey · OpenPGP",
    "invalidKeyError" to "الصق مفتاح OpenPGP عام صالحاً أو بطاقة اتصال",
    "groupNameRequiredError" to "أدخل اسم المجموعة",
    "qrDecodeError" to "لم يتم العثور على رمز QR صالح لـ GhostKey",

    "unverifiedContactBannerText" to "لم يتم التحقق من رقم الأمان بعد. قارن الرمز عبر قناة موثوقة قبل الاعتماد.",
    "verifySafetyNumberBtn" to "التحقق من رقم الأمان",
    "transportDeliveredE2ee" to "تم الاستلام (إيصال مشفر وموقّع)",
    "e2eeReceiptsTitle" to "إيصالات الاستلام المشفرة (E2EE)",
    "e2eeReceiptsSubtitle" to "إرسال والتحقق من إيصالات الاستلام الموقعة لجهات الاتصال المقبولة",
    "backupRelayUrlLabel" to "عنوان Relay احتياطي (اختياري)",
    "backupRelayPlaceholder" to "http://backup...onion:8765",
    "splitRoutingTitle" to "إرسال مزدوج احتياطي",
    "splitRoutingSubtitle" to "إرسال الرسائل المشفرة إلى الخادم الأساسي والاحتياطي معاً",
    "relayTrustSectionTitle" to "إفصاح ثقة الخادم",
    "relayTrustSubtitle" to "فحص الخادم النشط وبصمة البناء SHA-256 وما يراه الـ Relay",
    "activeRelayLabel" to "الخادم النشط",
    "backupRelayDisplayLabel" to "الخادم الاحتياطي",
    "relayBuildHashLabel" to "بصمة بناء الخادم SHA-256",
    "relayRamOnlyLabel" to "تخزين RAM فقط",
    "relayRamOnlyYes" to "نعم (بدون تخزين قرصي)",
    "relayWebUiServingLabel" to "خدمة واجهة الويب",
    "relayWebUiDisabledValue" to "معطّلة (API فقط)",
    "relayWebUiEnabledValue" to "مفعّلة من الخادم",
    "relayCanObserveTitle" to "ما يمكن للخادم ملاحظته",
    "relayCanObserveItems" to "• معرّفات Drop-IDs وفتحات الربط المؤقتة\n• أحجام الحزم المشفرة وتوقيت الإرسال والسحب\n• عدد الحزم المعلقة بانتظار تأكيد ACK",
    "relayCannotObserveTitle" to "ما لا يمكن للـ Relay رؤيته",
    "relayCannotObserveItems" to "• محتوى الرسائل أو الملفات أو الاستطلاعات\n• هوية المرسل وتواقيع Ed25519 (داخل PGP)\n• المفاتيح الخاصة أو رموز القراءة أو مفاتيح المجموعات",
    "refreshBtn" to "تحديث",
    "noneConfiguredValue" to "غير مُعيّن",
    "unavailableValue" to "غير متاح",

    "importRelayBtn" to "استيراد خادم Relay (QR / رابط)",
    "importRelayTitle" to "استيراد خادم Relay",
    "importRelaySubtitle" to "امسح رمز QR لخادمك أو الصق رابط ghostkey://relay أو عنوان .onion",
    "importRelayTabScan" to "مسح QR",
    "importRelayTabPaste" to "لصق رابط",
    "importRelayInputPlaceholder" to "ghostkey://relay?url=... أو http://...onion",
    "importRelayInspectBtn" to "فحص واختبار الخادم",
    "importRelayInvalidError" to "رابط خادم غير صالح أو غير آمن. استخدم عنوان .onion v3 صالحاً أو HTTPS أو رابط ghostkey://relay.",
    "importRelayOnionBadge" to "شبكة Tor v3 .onion",
    "importRelayHttpsBadge" to "خادم HTTPS",
    "importRelayLocalBadge" to "محلي (Localhost)",
    "importRelayBackupBadge" to "مع خادم احتياطي",
    "importRelayHandshakeTitle" to "فحص الاتصال المباشر",
    "importRelayProbing" to "جاري فحص الاتصال بالخادم...",
    "importRelayTorBootstrapHint" to "جاري تشغيل دائرة Tor للتحقق من عنوان .onion...",
    "importRelayRetestBtn" to "إعادة الفحص",
    "importRelayConnectBtn" to "اتصال وتبديل الخادم",
    "importRelaySaveBackupBtn" to "حفظ كخادم احتياطي",
    "importRelayChangeBtn" to "مسح / لصق رابط آخر",
    "importRelayConnectedNotice" to "تم تحديث الخادم — جاري الاتصال",
    "importRelayBackupSavedNotice" to "تم حفظ الخادم الاحتياطي",
    "shareRelayLinkBtn" to "نسخ رابط مشاركة الخادم",
    "shareRelayQrTitle" to "مشاركة إعدادات الخادم",
    "shareRelayQrSubtitle" to "اسمح للآخرين باستيراد خادمك بضغطة واحدة عبر رمز QR أو رابط \u2066ghostkey://relay\u2069",

    "ghostRelayTitle" to "تطبيق Ghost Relay",
    "ghostRelayInstalledSubtitle" to "مُرحّل جوست مثبّت — اضغط لفتح التطبيق المرافق",
    "ghostRelayGuideSubtitle" to "حوّل أي هاتف أندرويد احتياطي إلى خادم Tor v3 خاص بالذاكرة فقط",
    "ghostRelaySheetTitle" to "وضع الهاتف بدون خادم (Zero-Server)",
    "ghostRelaySheetSubtitle" to "استضف مُرحّلك الخاص عبر Tor v3 على هاتف احتياطي — بدون VPS أو سحابة",
    "ghostRelaySheetBody" to "يعمل تطبيق مُرحّل جوست (com.ghostkey.relay) كصندوق بريد أعمى 100% بالذاكرة العشوائية فقط على أي هاتف احتياطي متصل بالشاحن والواي فاي.",
    "ghostRelaySheetSteps" to "١. ثبّت تطبيق Ghost Relay على هاتف احتياطي (أو على نفس الهاتف للتجربة المؤقتة).\n٢. شغّل المُرحّل لتوليد عنوان Tor v3 .onion خاص ورمز QR.\n٣. اضغط «إرسال» داخل مُرحّل جوست أو امسح رمز QR عبر «استيراد خادم Relay».",
    "ghostRelayOpenBtn" to "فتح مُرحّل جوست",

    "settingsCategoryCore" to "عام والخصوصية",
    "settingsCategoryPreferences" to "الشبكة والمفاتيح",
    "settingsNetworkEndpointsGroup" to "عناوين الخادم (Relay)",
    "settingsRoutingGroup" to "شبكة Tor والتوجيه",
    "settingsRelayToolsGroup" to "الثقة والمشاركة والتطبيق المرافق",
    "settingsAppLockGroup" to "قفل التطبيق ورمز المرور",
    "settingsMessagingPrivacyGroup" to "خصوصية المراسلة",
    "settingsAntiForensicsGroup" to "مكافحة التتبع والتخفي",
    "settingsDangerZoneGroup" to "منطقة الخطر",
    "settingsAppearanceBgTitle" to "المظهر واللغة",
    "settingsSummaryProtected" to "محمي",
    "settingsSummaryRamOnly" to "RAM فقط",
    "settingsSummaryPinSet" to "رمز PIN",
    "settingsSummaryActive" to "نشط",
    "settingsSummaryNotConfigured" to "غير مُعدّ",

    "mediaProtectedRamOnlyChip" to "ذاكرة RAM فقط",
    "mediaAllowSaveChip" to "السماح بالحفظ",
    "mediaProtectedHint" to "محمي: يُعرض للمستقبل في الرام فقط بدون حفظ",
    "mediaAllowSaveHint" to "يُسمح للمستقبل بالحفظ والمشاركة خارج التطبيق",
    "mediaSaveBtn" to "حفظ على الجهاز",
    "mediaShareBtn" to "مشاركة",
    "mediaSavedNotice" to "تم الحفظ على الجهاز",
    "mediaSaveFailedNotice" to "تعذر حفظ الملف",

    "scheduleMessageTitle" to "جدولة رسالة",
    "schedulePreset15m" to "+15 دقيقة",
    "schedulePreset1h" to "+1 ساعة",
    "schedulePreset3h" to "+3 ساعات",
    "schedulePresetTomorrow9" to "غداً 09:00",
    "scheduleTodayLabel" to "اليوم",
    "scheduleTomorrowLabel" to "غداً",
    "scheduleConfirmBtn" to "جدولة",
    "scheduleQueueTitle" to "الرسائل المجدولة",
    "scheduleSendNowBtn" to "إرسال الآن",
    "scheduleRamOnlyNote" to "تُحفظ في الذاكرة المؤقتة (RAM) فقط؛ وتُمسح تلقائياً عند إغلاق التطبيق أو إعادة تشغيل الهاتف.",
    "scheduleEncryptedNote" to "تُحفظ مشفّرة محلياً في خزنة مفاتيح النظام وتُمسح فور الإرسال.",
    "persistScheduledTitle" to "حفظ الرسائل المجدولة مشفرة",
    "persistScheduledSubtitle" to "حفظ الرسائل المجدولة مشفّرة حتى الإرسال (الذاكرة المؤقتة فقط عند التعطيل)",
    "scheduleMustBeFutureError" to "اختر وقتاً مستقبلياً بعد دقيقة على الأقل.",
    "scheduledQueuedNotice" to "تمت جدولة الرسالة",
    "scheduleSendLongPressHint" to "تلميح: اضغط مطوّلاً على الإرسال لجدولة الرسالة",
    "scheduleDetectedPrefix" to "جدولة في",

    "avatarPrivacyTitle" to "خصوصية صورة الملف الشخصي",
    "avatarPrivacySubtitle" to "تحكم في الموثقين الذين يرون صورتك",
    "avatarPrivacyUnverifiedNote" to "جهات الاتصال غير الموثقة محجوبة تلقائياً عن رؤية صورتك في جميع الأوضاع.",
    "avatarPrivacyAllVerified" to "جميع الموثقين",
    "avatarPrivacyAllowList" to "جهات اتصال موثقة محددة فقط",
    "avatarPrivacyBlockList" to "الجميع عدا المستبعدين...",
    "avatarPrivacyNobody" to "لا أحد",
    "avatarPrivacyNoVerifiedHint" to "لا توجد جهات اتصال موثقة بعد. وثّق رقم الأمان أولاً.",
    "avatarPrivacySelectedSuffix" to "محدد",
    "avatarPrivacySelectedContactsLabel" to "جهات الاتصال الموثقة",
    "avatarPrivacySavedNotice" to "تم تحديث خصوصية صورة الملف الشخصي",

    "quickReactionsTitle" to "التفاعلات السريعة",
    "quickReactionsSubtitle" to "تخصيص الإيموجي الظاهرة عند الضغط المطوّل على الرسائل",
    "quickReactionsHint" to "اضغط على إيموجي مفعّل لإزالته (الحد الأدنى 1).",
    "quickReactionsCustomPlaceholder" to "اكتب أو الصق أي إيموجي",
    "quickReactionsAddBtn" to "إضافة",
    "quickReactionsResetBtn" to "استعادة الافتراضي",
    "quickReactionsSavedNotice" to "تم تحديث التفاعلات السريعة",
    "quickReactionsMaxNotice" to "الحد الأقصى 12 تفاعلاً سريعاً",
    "customizeReactionsAction" to "تخصيص التفاعلات",

    "chatFoldersTitle" to "مجلدات الدردشة",
    "chatFoldersNewBtn" to "مجلد جديد",
    "chatFoldersEditTitle" to "تعديل المجلد",
    "chatFoldersCreateTitle" to "إنشاء مجلد دردشة",
    "chatFoldersNameLabel" to "اسم المجلد",
    "chatFoldersNamePlaceholder" to "مثال: العمل، العائلة، الفريق",
    "chatFoldersSelectChatsLabel" to "المحادثات المشمولة",
    "chatFoldersEmptyHint" to "أنشئ مجلدات مخصصة لتنظيم محادثاتك في تبويبات.",
    "chatFoldersDeleteBtn" to "حذف المجلد",
    "chatFoldersAddToFolderAction" to "إضافة لمجلد",
    "chatFoldersManageAction" to "إدارة المجلدات",
    "chatFoldersChatsCountSuffix" to "محادثة",
    "chatFoldersSavedNotice" to "تم حفظ المجلد",
    "chatFoldersDeletedNotice" to "تم حذف المجلد",

    "fontSizeTitle" to "حجم الخط",
    "fontSizeSmall" to "صغير",
    "fontSizeDefault" to "افتراضي",
    "fontSizeLarge" to "كبير",
    "fontSizeExtraLarge" to "كبير جداً",
    "useSystemFontTitle" to "استخدام خط النظام",
    "useSystemFontSubtitle" to "التبديل من خط GhostKey إلى الخط الافتراضي لهاتفك",
    "fontPreviewLabel" to "معاينة",
    "fontPreviewSample" to "ستظهر الرسائل بالعربية و \u2066English\u2069 بهذا الحجم والخط.",
    "chatCustomizationSection" to "تخصيص المحادثات",

    "remindMeLaterBtn" to "ذكرني لاحقاً",
    "searchInChatAction" to "البحث في المحادثة",

    "savedMessagesToggleTitle" to "إظهار الرسائل المحفوظة",
    "savedMessagesToggleSubtitle" to "مغلق افتراضياً. فعّله لإظهار محادثة خاصة بك لتدوين ملاحظات مؤقتة في الذاكرة (تُمسح عند إغلاق التطبيق).",

    "onboardingPrimerTitle" to "كيف يحميك GhostKey",
    "onboardingPrimerSubtitle" to "معمارية ثقة صفرية تضمن عدم قدرة أي سيرفر أو طرف ثالث على قراءة محادثاتك.",
    "onboardingZeroTrustTitle" to "تشفير كامل وثقة صفرية بالـ Relay",
    "onboardingZeroTrustBody" to "مفاتيحك تبقى على جهازك والرسائل في الذاكرة المؤقتة فقط — بدون حسابات أو خوادم تقرأ محادثاتك.",
    "onboardingBackupRelayTitle" to "سيرفر احتياطي (Backup Relay)",
    "onboardingBackupRelayBody" to "تواصل عبر خادم Tor خاص تتحكم فيه، مع تبديل تلقائي لخادم احتياطي عند انقطاع الاتصال.",
    "onboardingMeshTitle" to "شبكة أوفلاين (LAN · BLE · Wi-Fi)",
    "onboardingMeshBody" to "تراسل مباشرة مع القريبين عبر الواي فاي أو البلوتوث حتى بدون إنترنت.",

    "noRelayYetBtn" to "ليس لديك خادم Relay بعد؟ ابدأ الإعداد الآن",
    "relayWizardTitle" to "مساعد إعداد الـ Relay",
    "relayWizardSubtitle" to "اختر وضعك المتاح لنرشح لك أفضل طريقة اتصال.",
    "relayWizardQuestion" to "ما هي الإمكانيات المتوفرة لديك حالياً؟",
    "relayWizardOptPhoneTitle" to "هاتف أندرويد آخر (أو نفس الهاتف)",
    "relayWizardOptPhoneSub" to "بدون كمبيوتر أو خادم — حوّل هاتف أندرويد إلى خادم\u00A0\u2066\u200E.onion\u200E\u2069 خاص بك.",
    "relayWizardOptServerTitle" to "كمبيوتر أو VPS أو Raspberry Pi",
    "relayWizardOptServerSub" to "شغّل خادم \u2066Docker / Node.js\u2069 يعمل 24/7 بعنوان \u2066Tor\u2069.",
    "relayWizardOptOfflineTitle" to "بدون إنترنت / للأجهزة القريبة فقط",
    "relayWizardOptOfflineSub" to "تواصل عبر الواي فاي المحلي أو البلوتوث Mesh أو Wi\u2011Fi\u00A0Direct بدون أي خادم.",
    "relayWizardRecLabel" to "الخيار الأنسب لك",
    "relayWizardRecGhostRelayTitle" to "تطبيق Ghost Relay",
    "relayWizardRecGhostRelayBody" to "افتح تطبيق Ghost Relay على هاتف احتياطي (الأفضل للتشغيل المستمر) أو على نفس الجهاز، ثم امسح رمز QR الناتج.",
    "relayWizardRecSelfHostTitle" to "الاستضافة الذاتية (Docker / Node.js Relay)",
    "relayWizardRecSelfHostBody" to "شغّل حاوية Node.js + Tor في الرام فقط على جهازك أو خادمك، ثم امسح رمز QR أو الصق رابط \u2066\u200E.onion\u200E\u2069 هنا.",
    "relayWizardRecOfflineTitle" to "الشبكة المحلية والأوفلاين Mesh",
    "relayWizardRecOfflineBody" to "تخطَّ إعداد الـ Relay الآن. يمكنك إضافة جهات الاتصال عبر QR والتواصل محلياً عبر LAN وBLE وWi\u2011Fi\u00A0Direct، وإضافة Relay لاحقاً من الإعدادات.",
    "relayWizardOpenGhostRelayBtn" to "فتح Ghost Relay",
    "relayWizardUseOfflineBtn" to "المتابعة بدون Relay (شبكة محلية)",
    "relayWizardImportBtn" to "استيراد رابط أو QR للـ Relay",
    "relayWizardCopyRepoBtn" to "نسخ رابط دليل الاستضافة الذاتية",

    "shareTargetTitle" to "مشاركة إلى GhostKey",
    "shareTargetSubtitle" to "اختر جهات الاتصال أو المجموعات",
    "shareTargetSearchPlaceholder" to "ابحث في جهات الاتصال والمجموعات...",
    "shareTargetTabAll" to "الكل",
    "shareTargetTabContacts" to "جهات الاتصال",
    "shareTargetTabGroups" to "المجموعات",
    "shareTargetEmpty" to "لا توجد جهات اتصال أو مجموعات بعد. أضف جهة اتصال أو أنشئ مجموعة أولاً.",
    "shareTargetItemsAttachedSuffix" to "عنصر جاهز للتشفير والإرسال",
    "shareTargetTextPreviewLabel" to "نص مشترك",
    "shareTargetCaptionPlaceholder" to "أضف تعليقاً (اختياري)...",
    "shareTargetSendBtn" to "إرسال",
    "shareTargetSentNoticePrefix" to "تم التشفير والإرسال إلى",
    "shareTargetChatsSuffix" to "محادثة"
))
