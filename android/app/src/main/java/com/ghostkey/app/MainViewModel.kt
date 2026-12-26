package com.ghostkey.app

import android.app.Application
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ghostkey.app.audio.AudioRecorderManager
import com.ghostkey.app.audio.AudioSessionCoordinator
import com.ghostkey.app.audio.PlaybackState
import com.ghostkey.app.crypto.InPersonPairing
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.crypto.RendezvousPairing
import com.ghostkey.app.crypto.StandalonePgpEngine
import com.ghostkey.app.crypto.WireFormat
import com.ghostkey.app.crypto.WireMessage
import com.ghostkey.app.data.*
import com.ghostkey.app.net.*
import com.ghostkey.app.net.share.OfflineShareState
import com.ghostkey.app.notify.PushNotificationManager
import com.ghostkey.app.security.SecurityLockManager
import com.ghostkey.app.service.TorForegroundService
import com.ghostkey.app.ui.strings.ArStrings
import com.ghostkey.app.ui.strings.EnStrings
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.IncomingSharePayload
import com.ghostkey.app.util.MediaExporter
import com.ghostkey.app.util.deleteTemporaryCameraMedia
import com.ghostkey.app.ui.screens.chats.shredPdfCacheDirectory
import com.ghostkey.app.util.shredCameraCacheDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class AppNavScreen { CHATS_LIST, CHAT_VIEW, SETTINGS, PROFILE }

enum class AppLanguage(val code: String) {
    EN("en"),
    AR("ar");

    companion object {
        fun defaultForDevice(): AppLanguage =
            if (java.util.Locale.getDefault().language.equals("ar", ignoreCase = true)) AR else EN

        fun fromCode(code: String?): AppLanguage =
            if (code.equals("ar", ignoreCase = true)) AR else EN
    }
}

enum class AppThemeMode(val code: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system");

    companion object {
        fun fromCode(code: String?): AppThemeMode = when (code?.lowercase()) {
            "dark" -> DARK
            "system" -> SYSTEM
            else -> LIGHT
        }
    }
}

sealed interface RelayTestState {
    data object Idle : RelayTestState
    data object Testing : RelayTestState
    data class Success(val latencyMs: Long) : RelayTestState
    data class Failed(val reason: String) : RelayTestState
}

sealed interface RelayProbeState {
    data object Idle : RelayProbeState
    data object Probing : RelayProbeState
    data class Success(
        val latencyMs: Long,
        val buildSha256: String = "",
        val ramOnly: Boolean = false,
        val webUiEnabled: Boolean = false,
        val infoAvailable: Boolean = false
    ) : RelayProbeState
    data class Failed(val error: String) : RelayProbeState
}

@Immutable
internal data class QuickPairUiState(
    val isOpen: Boolean = false,
    val activeTab: Int = 0,
    val isBusy: Boolean = false,
    val error: String? = null,
    val generatedCode: String? = null,
    val generatedWebLink: String? = null,
    val generatedAppLink: String? = null,
    val expiresAtMs: Long? = null,
    val previewCode: String? = null,
    val previewContact: Contact? = null
)

internal data class MainUiState(
    val navScreen: AppNavScreen = AppNavScreen.CHATS_LIST,
    val activeChatContact: Contact? = null,
    val activeChatGroup: GroupChat? = null,
    val contacts: List<Contact> = emptyList(),
    val contactRequests: List<ContactRequest> = emptyList(),
    val allowContactRequests: Boolean = true,
    val allowUnverifiedMessages: Boolean = false,
    val activeChatIsRequest: Boolean = false,
    val quickPairState: QuickPairUiState = QuickPairUiState(),
    val groups: List<GroupChat> = emptyList(),
    val userAlias: String = "",
    val myAvatarBase64: String? = null,
    val myAvatarHash: String? = null,
    val myPgpKeys: PgpKeyPairArmored? = null,
    val isGeneratingKey: Boolean = false,
    val relayServerUrl: String = "",
    val backupRelayUrl: String = "",
    val splitRoutingEnabled: Boolean = false,
    val e2eeReceiptsEnabled: Boolean = true,
    val activeRelayUrl: String = "",
    val relayInfo: RelayInfo? = null,
    val relayInfoLoading: Boolean = false,
    val useTorSocks: Boolean = true,
    val keepAlive: Boolean = true,
    val ephemeralMode: Boolean = false,
    val lockEnabled: Boolean = false,
    val isLocked: Boolean = false,
    val isOnboarding: Boolean = false,
    val appPinConfigured: Boolean = false,
    val duressPinConfigured: Boolean = false,
    val scrambleKeypad: Boolean = false,
    val biometricUnlockEnabled: Boolean = true,
    val relayStatus: RelayStatus = RelayStatus.DISCONNECTED,
    val relayErrorDetail: String? = null,
    val relayFailureCategory: String? = null,
    val relayTestState: RelayTestState = RelayTestState.Idle,
    val artiState: ArtiTorState = ArtiTorState.Idle,
    val isRecordingAudio: Boolean = false,
    val recordElapsedMs: Long = 0L,
    val isRecordingPaused: Boolean = false,
    val showMyQrDialog: Boolean = false,
    val showPairContactDialog: Boolean = false,
    val showSecurityDiagnostics: Boolean = false,
    val showImportRelayDialog: Boolean = false,
    val pendingRelayImport: ImportedRelayConfig? = null,
    val relayProbeState: RelayProbeState = RelayProbeState.Idle,
    val lanPeersCount: Int = 0,
    val blePeersCount: Int = 0,
    val wifiDirectPeersCount: Int = 0,
    val offlineBleMeshEnabled: Boolean = false,
    val offlineWifiDirectEnabled: Boolean = false,
    val offlineShareState: OfflineShareState = OfflineShareState(),
    val language: AppLanguage = AppLanguage.defaultForDevice(),
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val persistScheduledMessages: Boolean = false,
    val scheduledMessages: List<ScheduledMessage> = emptyList(),
    val avatarPrivacy: AvatarPrivacyConfig = AvatarPrivacyConfig(),
    val quickReactions: List<String> = DEFAULT_QUICK_REACTIONS,
    val chatFolders: List<ChatFolder> = emptyList(),
    val fontScale: AppFontScale = AppFontScale.DEFAULT,
    val useSystemFont: Boolean = false,
    val dismissedVerifyBannerChatIds: Set<String> = emptySet(),
    val lastUnlockMethod: LastUnlockMethod = LastUnlockMethod.PIN,
    val savedMessagesEnabled: Boolean = false,
    val pendingShare: IncomingSharePayload? = null,
    val isSendingShare: Boolean = false
)

/**
 * Slim ViewModel façade delegating Tor, Audio, Vault, Security Lock, and Messaging to dedicated coordinators.
 */
internal class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()
    private val identityRepo = IdentityRepository(appContext)
    private val lockManager = SecurityLockManager(
        context = appContext,
        identityRepo = identityRepo,
        lockoutStore = identityRepo.createPinLockoutStore(),
        isEphemeralMode = { _uiState.value.ephemeralMode }
    )
    private val vault = IdentityAndContactsVault(appContext.contentResolver, identityRepo)
    private val torClient = TorRelayClient()
    private val audioCoordinator = AudioSessionCoordinator(appContext, viewModelScope)

    private val transport: GhostTransport = GhostTransport(appContext, torClient, ArtiTorManager) { senderDropId, ciphertext ->
        messagingService.insertMeshIncoming(senderDropId, ciphertext)
            ?.let { decryptMessage(it, senderDropId, fromRelay = false) }
    }
    companion object {
        private const val MAX_JOINED_GROUPS = 64
    }

    private val messagingService: MessagingService = MessagingService(
        contentResolver = appContext.contentResolver,
        transport = transport,
        appContext = appContext,
        nextSeqProvider = { scope -> identityRepo.nextOutgoingSeq(scope, _uiState.value.ephemeralMode) },
        e2eeReceiptsEnabledProvider = { _uiState.value.e2eeReceiptsEnabled },
        replayPersistence = identityRepo.createReplayPersistence { _uiState.value.ephemeralMode }
    )
    private val torCoordinator: TorConnectionCoordinator
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isForeground = false
    @Volatile private var vaultLockEpoch = 0L
    private var pendingPairUri: String? = null
    private var pendingRelayUri: String? = null
    private var deferredShare: IncomingSharePayload? = null
    private var relayProbeJob: Job? = null
    private var settingsReconnectJob: Job? = null
    private var backupReconnectJob: Job? = null

    private val _easterEggAchievement = MutableStateFlow<com.ghostkey.app.ui.components.EasterEggAchievementEvent?>(null)
    val easterEggAchievement: StateFlow<com.ghostkey.app.ui.components.EasterEggAchievementEvent?> =
        _easterEggAchievement.asStateFlow()
    private var sendNudesEasterEggCount = 0

    fun consumeEasterEggAchievement() {
        _easterEggAchievement.value = null
    }

    private fun checkSendNudesEasterEgg(text: String) {
        if (com.ghostkey.app.ui.components.EasterEggAchievementDetector.matchesSendNudes(text)) {
            sendNudesEasterEggCount += 1
            _easterEggAchievement.value =
                com.ghostkey.app.ui.components.EasterEggAchievementDetector.buildEventForCount(
                    sendNudesEasterEggCount
                )
        }
    }

    private val lastReadByChat = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val incomingMessageMutex = Mutex()

    val messages: StateFlow<List<ChatMessage>> = messagingService.messages
    val playbackState: StateFlow<PlaybackState> = audioCoordinator.playbackState

    val chatSummaries: StateFlow<List<ChatSummary>> = combine(_uiState, messagingService.messages, lastReadByChat) { state, msgs, readMap ->
        val visibleContacts = if (state.savedMessagesEnabled) state.contacts else state.contacts.filterNot { it.isSelfChat }
        messagingService.buildChatSummaries(visibleContacts, state.groups, msgs, readMap)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeChatMessages: StateFlow<List<ChatMessage>> = combine(_uiState, messagingService.messages) { state, msgs ->
        val activeChatId = state.activeChatGroup?.id ?: state.activeChatContact?.dropId ?: ""
        if (activeChatId.isBlank()) emptyList() else msgs.filter { it.chatId == activeChatId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        val prefs = identityRepo.readPreferences(OrbotPortWatcher.DEFAULT_SOCKS_PORT)
        lockManager.loadFromPrefs(prefs.appPinHash, prefs.duressPinHash, prefs.pinSaltHex)

        val shouldOnboard = !prefs.hasCompletedOnboarding && !identityRepo.hasStoredIdentity()
        val shouldLock = !shouldOnboard && prefs.lockEnabled && !prefs.ephemeralMode
        if (shouldLock && identityRepo.hasStoredIdentity()) {
            runCatching { kotlinx.coroutines.runBlocking(Dispatchers.IO) { identityRepo.loadPinMetadata() } }.onSuccess { meta ->
                if (meta != null) {
                    lockManager.mergeFromStoredIdentity(meta.appPinHash, meta.duressPinHash, meta.pinSaltHex)
                }
            }
        }

        _uiState.value = MainUiState(
            relayServerUrl = prefs.relayUrl,
            backupRelayUrl = prefs.backupRelayUrl,
            splitRoutingEnabled = prefs.splitRoutingEnabled,
            e2eeReceiptsEnabled = prefs.e2eeReceiptsEnabled,
            activeRelayUrl = prefs.relayUrl.ifBlank { prefs.backupRelayUrl },
            useTorSocks = prefs.useTorSocks,
            keepAlive = prefs.keepAlive,
            ephemeralMode = prefs.ephemeralMode,
            lockEnabled = prefs.lockEnabled,
            userAlias = prefs.userAlias,
            isOnboarding = shouldOnboard,
            isLocked = shouldLock,
            appPinConfigured = lockManager.hasAppPin,
            duressPinConfigured = lockManager.hasDuressPin,
            scrambleKeypad = prefs.scrambleKeypad,
            biometricUnlockEnabled = prefs.biometricUnlockEnabled,
            offlineBleMeshEnabled = prefs.offlineBleMeshEnabled,
            offlineWifiDirectEnabled = prefs.offlineWifiDirectEnabled,
            allowContactRequests = prefs.allowContactRequests,
            allowUnverifiedMessages = prefs.allowUnverifiedMessages,
            language = AppLanguage.fromCode(prefs.languageCode),
            themeMode = AppThemeMode.fromCode(prefs.themeMode),
            persistScheduledMessages = prefs.persistScheduledMessages && !prefs.ephemeralMode,
            avatarPrivacy = AvatarPrivacyConfig(
                mode = AvatarPrivacyMode.fromCode(prefs.avatarPrivacyMode),
                selectedDropIds = prefs.avatarPrivacyDropIds
            ),
            quickReactions = QuickReactionsCodec.decode(prefs.quickReactionsJson),
            chatFolders = if (prefs.ephemeralMode) emptyList() else ChatFolderCodec.decode(prefs.chatFoldersJson),
            fontScale = AppFontScale.fromCode(prefs.fontScale),
            useSystemFont = prefs.useSystemFont,
            lastUnlockMethod = LastUnlockMethod.fromCode(prefs.lastUnlockMethod),
            savedMessagesEnabled = prefs.savedMessagesEnabled
        )

        torCoordinator = TorConnectionCoordinator(
            appContext = appContext,
            scope = viewModelScope,
            transport = transport,
            identityRepo = identityRepo,
            initialSocksPort = prefs.orbotSocksPort,
            getParams = {
                val st = _uiState.value
                TorNetworkParams(
                    relayServerUrl = st.relayServerUrl,
                    backupRelayUrl = st.backupRelayUrl,
                    splitRoutingEnabled = st.splitRoutingEnabled,
                    useTorSocks = st.useTorSocks,
                    keys = st.myPgpKeys,
                    groups = st.groups,
                    offlineBleMeshEnabled = st.offlineBleMeshEnabled,
                    offlineWifiDirectEnabled = st.offlineWifiDirectEnabled
                )
            },
            onArtiState = { st -> _uiState.update { it.copy(artiState = st) } },
            onRelayState = { status, err ->
                _uiState.update {
                    it.copy(
                        relayStatus = status,
                        relayErrorDetail = err,
                        relayFailureCategory = if (status == RelayStatus.CONNECTED) null else torClient.lastFailureCategory
                    )
                }
            },
            onRelayMessage = { record ->
                viewModelScope.launch {
                    val msg = messagingService.insertPendingIncoming(record) ?: return@launch
                    decryptMessage(msg, record.dropId, fromRelay = true)
                }
            },
            onRelayConnected = {
                viewModelScope.launch { messagingService.flushOutbox() }
                refreshRelayInfo()
            }
        )

        viewModelScope.launch(Dispatchers.IO) {
            shredCameraCacheDirectory(appContext)
            shredPdfCacheDirectory(appContext)
            com.ghostkey.app.ui.components.shredAvatarCacheDirectory(appContext)
            MediaExporter.purgeSharedExports(appContext)
            AudioRecorderManager.purgeOrphanedCacheFiles(appContext)
        }
        PushNotificationManager.init(appContext)
        observeTransportAndAudio()
        torCoordinator.start()
        loadOrCreateIdentity(shouldOnboard, shouldLock)
        if (prefs.keepAlive) TorForegroundService.start(appContext)
        observeForegroundServiceState()
        startDisappearingMessagesReaper()
        startScheduledMessagesDispatcher()
    }

    override fun onCleared() {
        super.onCleared()
        torCoordinator.stop()
        transport.close()
        audioCoordinator.close()
    }

    private fun observeTransportAndAudio() {
        viewModelScope.launch {
            transport.snapshot.collect { snap ->
                _uiState.update {
                    it.copy(
                        lanPeersCount = snap.lanPeerCount,
                        blePeersCount = snap.bleMesh.connectedPeers,
                        wifiDirectPeersCount = snap.wifiDirect.peers.size,
                        offlineShareState = snap.offlineShare,
                        relayErrorDetail = snap.relayErrorDetail,
                        relayFailureCategory = snap.relayFailureCategory,
                        activeRelayUrl = snap.activeRelayUrl.ifBlank {
                            it.relayServerUrl.ifBlank { it.backupRelayUrl }
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            audioCoordinator.recordingState.collect { rec ->
                _uiState.update {
                    it.copy(
                        isRecordingAudio = rec.isRecording,
                        isRecordingPaused = rec.isPaused,
                        recordElapsedMs = rec.elapsedMs
                    )
                }
            }
        }
    }

    private fun loadOrCreateIdentity(shouldOnboard: Boolean, shouldLock: Boolean) {
        if (!shouldOnboard && !shouldLock) {
            bootstrapIdentity()
        } else if (shouldLock && identityRepo.hasStoredIdentity()) {
            viewModelScope.launch {
                runCatching { identityRepo.loadPinMetadata() }.onSuccess { meta ->
                    if (meta != null) {
                        lockManager.mergeFromStoredIdentity(meta.appPinHash, meta.duressPinHash, meta.pinSaltHex)
                        _uiState.update {
                            it.copy(
                                appPinConfigured = lockManager.hasAppPin,
                                duressPinConfigured = lockManager.hasDuressPin
                            )
                        }
                    }
                }
            }
        }
    }

    private fun migrateLegacyPinsIfNeeded(stored: StoredIdentity) {
        if (_uiState.value.ephemeralMode) return
        if (stored.appPinHash.isNullOrBlank() && !lockManager.appPinHash.isNullOrBlank()) {
            val migrated = stored.copy(
                appPinHash = lockManager.appPinHash,
                duressPinHash = lockManager.duressPinHash,
                pinSaltHex = lockManager.pinSaltHex
            )
            viewModelScope.launch { identityRepo.saveIdentity(migrated, ephemeralMode = false) }
        }
        identityRepo.scrubLegacyPinPrefs()
    }

    fun onForeground() {
        isForeground = true
        MainActivity.isExternalPickerActive = false
        PushNotificationManager.clearMessageNotifications(appContext)
        val st = _uiState.value
        if (!st.isOnboarding && !st.isLocked && st.myPgpKeys != null) {
            torCoordinator.ensureConnectedOnResume()
        }
    }

    fun onPauseActivity() {
        isForeground = false
        // Screen off, device lock, an incoming call and the app being backgrounded all land here.
        // The capture pauses instead of being cancelled or sent; the user resumes or sends.
        onPauseAudioRecording()
    }

    fun onPauseAudioRecording() {
        if (_uiState.value.isRecordingAudio) audioCoordinator.pauseRecording()
    }

    fun onResumeAudioRecording() {
        if (_uiState.value.isRecordingAudio) audioCoordinator.resumeRecording()
    }

    fun onStopActivity() {
        val skipLock = MainActivity.isExternalPickerActive
        MainActivity.isExternalPickerActive = false
        val before = _uiState.value
        val wasLocked = before.isLocked
        val shouldLockNow = !skipLock && before.lockEnabled && !before.ephemeralMode && !before.isOnboarding
        val lockEpoch = if (shouldLockNow) {
            _uiState.update { it.copy(isLocked = true) }
            ++vaultLockEpoch
        } else {
            vaultLockEpoch
        }
        val state = _uiState.value
        if (!state.ephemeralMode && !state.isOnboarding) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    identityRepo.saveRelayAndAliasPrefs(state.relayServerUrl, state.userAlias, ephemeralMode = false, markOnboarded = true)
                    if (!wasLocked) {
                        buildIdentitySnapshot()?.let { identityRepo.saveIdentity(it, ephemeralMode = false) }
                    }
                } finally {
                    if (shouldLockNow && vaultLockEpoch == lockEpoch && _uiState.value.isLocked) {
                        identityRepo.lockVaultSession()
                        StandalonePgpEngine.clearCache()
                    }
                }
            }
        } else if (shouldLockNow && vaultLockEpoch == lockEpoch && _uiState.value.isLocked) {
            identityRepo.lockVaultSession()
            StandalonePgpEngine.clearCache()
        }
    }

    private fun persistCurrentStateSync() {
        val state = _uiState.value
        if (!state.ephemeralMode && !state.isOnboarding) {
            identityRepo.saveRelayAndAliasPrefs(state.relayServerUrl, state.userAlias, ephemeralMode = false, markOnboarded = true)
            buildIdentitySnapshot()?.let { identityRepo.saveIdentitySync(it, ephemeralMode = false) }
        }
    }

    fun onAppUnlocked(method: LastUnlockMethod = LastUnlockMethod.PIN) {
        if (method == LastUnlockMethod.BIOMETRIC && _uiState.value.lockEnabled) {
            val unlocked = identityRepo.unlockVaultWithDeviceAuth()
            if (!unlocked) {
                val msg = if (lockManager.hasAppPin) {
                    "Enter your App PIN to unlock your encrypted identity."
                } else {
                    "Device authentication could not unlock your encrypted vault."
                }
                toast(msg, Toast.LENGTH_LONG)
                return
            }
        }
        vaultLockEpoch++
        _uiState.update { it.copy(isLocked = false, lastUnlockMethod = method) }
        identityRepo.saveLastUnlockMethod(method, _uiState.value.ephemeralMode)
        if (_uiState.value.myPgpKeys == null) bootstrapIdentity()
        else {
            processPendingPairUriIfReady()
            processPendingRelayImportIfReady()
            processPendingShareIfReady()
            torCoordinator.ensureConnectedOnResume()
        }
    }

    fun onDeviceLockUnavailable(): Boolean {
        return if (!lockManager.hasAppPin) {
            _uiState.update { it.copy(lockEnabled = false, isLocked = false) }
            identityRepo.saveLockEnabled(false)
            toast("No device screen lock is set, so the app lock was turned off", Toast.LENGTH_LONG)
            bootstrapIdentity()
            true
        } else {
            toast("Device lock screen not configured. Please use your App PIN.", Toast.LENGTH_SHORT)
            false
        }
    }

    fun verifyPin(pin: String, recordFailure: Boolean = true): Boolean {
        val ok = lockManager.verifyPin(pin, recordFailure)
        if (!ok) return false
        if (!_uiState.value.ephemeralMode && identityRepo.hasStoredIdentity()) {
            val allowDeviceAuth = _uiState.value.biometricUnlockEnabled && lockManager.hasDeviceKeyguard()
            val vaultUnlocked = identityRepo.unlockVaultWithPin(pin, enableDeviceAuth = allowDeviceAuth)
            if (!vaultUnlocked) return false
        }
        vaultLockEpoch++
        return true
    }
    fun isDuressPin(pin: String): Boolean = lockManager.isDuressPin(pin)

    fun completeOnboarding(
        alias: String,
        appPin: String?,
        duressPin: String?,
        ephemeralMode: Boolean,
        relayUrl: String = ""
    ) {
        val cleanAlias = GhostKeyUtils.sanitizeAlias(alias)
        val cleanRelay = GhostKeyUtils.sanitizeRelayUrl(relayUrl)
        val (newAppHash, newDuressHash, newSalt) = runCatching {
            lockManager.configureOnboardingPins(appPin, duressPin, ephemeralMode)
        }.getOrElse { err ->
            toast("PIN setup error: ${err.message ?: "failed"}", Toast.LENGTH_LONG)
            Triple(null, null, null)
        }
        val lockOn = !ephemeralMode && newAppHash != null
        if (!ephemeralMode) {
            identityRepo.configureVaultLock(
                lockEnabled = lockOn,
                appPin = appPin,
                enableDeviceAuth = lockOn && _uiState.value.biometricUnlockEnabled && lockManager.hasDeviceKeyguard()
            )
        }
        val existingBackup = _uiState.value.backupRelayUrl.takeIf { it != cleanRelay }.orEmpty()
        identityRepo.saveOnboardingCompletion(cleanAlias, ephemeralMode, lockOn, newAppHash, newDuressHash, newSalt)
        if (!ephemeralMode && cleanRelay.isNotBlank()) {
            identityRepo.saveRelayAndAliasPrefs(cleanRelay, cleanAlias, ephemeralMode = false, markOnboarded = true)
        }
        if (!ephemeralMode && existingBackup.isNotBlank()) {
            identityRepo.saveBackupRelayPref(existingBackup, ephemeralMode = false)
        }
        val effectiveUseTor = _uiState.value.useTorSocks ||
            torCoordinator.requiresTor(false, cleanRelay, existingBackup)
        _uiState.update {
            it.copy(
                userAlias = cleanAlias,
                relayServerUrl = cleanRelay,
                backupRelayUrl = existingBackup,
                activeRelayUrl = cleanRelay.ifBlank { existingBackup },
                useTorSocks = effectiveUseTor,
                ephemeralMode = ephemeralMode,
                lockEnabled = lockOn,
                appPinConfigured = !newAppHash.isNullOrBlank(),
                duressPinConfigured = !newDuressHash.isNullOrBlank(),
                isGeneratingKey = true
            )
        }
        torCoordinator.applyNetworkConfig()
        torCoordinator.ensureTorEngineRunning()
        generateFreshKeys(cleanAlias, exitOnboardingWhenDone = true)
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
        identityRepo.saveUiPreferences(language.code, _uiState.value.themeMode.code)
    }

    fun setThemeMode(mode: AppThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        identityRepo.saveUiPreferences(_uiState.value.language.code, mode.code)
    }

    fun setQuickReactions(emojis: List<String>) {
        val normalized = QuickReactionsCodec.normalize(emojis)
        _uiState.update { it.copy(quickReactions = normalized) }
        identityRepo.saveQuickReactions(normalized, _uiState.value.ephemeralMode)
    }

    fun resetQuickReactions() {
        setQuickReactions(DEFAULT_QUICK_REACTIONS)
    }

    fun createChatFolder(name: String, chatIds: Set<String>) {
        val cleanName = name.trim().take(ChatFolderCodec.MAX_FOLDER_NAME_LEN)
        if (cleanName.isEmpty()) return
        val cur = _uiState.value
        if (cur.chatFolders.size >= ChatFolderCodec.MAX_CHAT_FOLDERS) return
        val created = ChatFolder(
            id = java.util.UUID.randomUUID().toString(),
            name = cleanName,
            chatIds = chatIds.filter { it.isNotBlank() }.toSet()
        )
        val updated = ChatFolderCodec.normalize(cur.chatFolders + created)
        _uiState.update { it.copy(chatFolders = updated) }
        identityRepo.saveChatFolders(updated, cur.ephemeralMode)
    }

    fun updateChatFolder(folderId: String, name: String, chatIds: Set<String>) {
        val cleanName = name.trim().take(ChatFolderCodec.MAX_FOLDER_NAME_LEN)
        if (cleanName.isEmpty()) return
        val cur = _uiState.value
        val updated = ChatFolderCodec.normalize(
            cur.chatFolders.map { folder ->
                if (folder.id == folderId) folder.copy(name = cleanName, chatIds = chatIds.filter { it.isNotBlank() }.toSet())
                else folder
            }
        )
        _uiState.update { it.copy(chatFolders = updated) }
        identityRepo.saveChatFolders(updated, cur.ephemeralMode)
    }

    fun deleteChatFolder(folderId: String) {
        val cur = _uiState.value
        val updated = cur.chatFolders.filterNot { it.id == folderId }
        _uiState.update { it.copy(chatFolders = updated) }
        identityRepo.saveChatFolders(updated, cur.ephemeralMode)
    }

    fun toggleChatsInFolder(folderId: String, chatIds: Set<String>, include: Boolean) {
        val cleanIds = chatIds.filter { it.isNotBlank() }.toSet()
        if (cleanIds.isEmpty()) return
        val cur = _uiState.value
        val updated = ChatFolderCodec.normalize(
            cur.chatFolders.map { folder ->
                if (folder.id == folderId) {
                    val nextIds = if (include) folder.chatIds + cleanIds else folder.chatIds - cleanIds
                    folder.copy(chatIds = nextIds)
                } else folder
            }
        )
        _uiState.update { it.copy(chatFolders = updated) }
        identityRepo.saveChatFolders(updated, cur.ephemeralMode)
    }

    private fun pruneChatIdsFromFolders(removedIds: Set<String>) {
        if (removedIds.isEmpty()) return
        val cur = _uiState.value
        if (cur.chatFolders.none { folder -> folder.chatIds.any { it in removedIds } }) return
        val updated = cur.chatFolders.map { it.copy(chatIds = it.chatIds - removedIds) }
        _uiState.update { it.copy(chatFolders = updated) }
        identityRepo.saveChatFolders(updated, cur.ephemeralMode)
    }

    fun setFontScale(scale: AppFontScale) {
        _uiState.update { it.copy(fontScale = scale) }
        identityRepo.saveTypographyPreferences(scale.code, _uiState.value.useSystemFont)
    }

    fun setUseSystemFont(enabled: Boolean) {
        _uiState.update { it.copy(useSystemFont = enabled) }
        identityRepo.saveTypographyPreferences(_uiState.value.fontScale.code, enabled)
    }

    fun dismissVerifyBannerForChat(chatId: String) {
        if (chatId.isBlank()) return
        _uiState.update { it.copy(dismissedVerifyBannerChatIds = it.dismissedVerifyBannerChatIds + chatId) }
    }

    fun setSavedMessagesEnabled(enabled: Boolean) {
        val ephemeral = _uiState.value.ephemeralMode
        _uiState.update { cur ->
            val closeSelfChat = !enabled && cur.activeChatContact?.isSelfChat == true
            cur.copy(
                savedMessagesEnabled = enabled,
                activeChatContact = if (closeSelfChat) null else cur.activeChatContact,
                navScreen = if (closeSelfChat) AppNavScreen.CHATS_LIST else cur.navScreen
            )
        }
        identityRepo.saveSavedMessagesEnabled(enabled, ephemeral)
    }

    fun resetRelayTest() {
        _uiState.update { it.copy(relayTestState = RelayTestState.Idle) }
    }

    fun testRelayConnection(rawUrl: String) {
        val cleanUrl = GhostKeyUtils.sanitizeRelayUrl(rawUrl)
        if (cleanUrl.isBlank()) {
            _uiState.update { it.copy(relayTestState = RelayTestState.Failed("Relay URL is empty")) }
            return
        }
        _uiState.update { it.copy(relayTestState = RelayTestState.Testing) }
        viewModelScope.launch {
            val needTor = torCoordinator.requiresTor(_uiState.value.useTorSocks, cleanUrl)
            if (needTor && ArtiTorManager.isAvailable && _uiState.value.artiState !is ArtiTorState.Connected) {
                torCoordinator.ensureTorEngineRunning(forceTor = true)
                // Wait up to Arti's 60s bootstrap timeout when testing an .onion address
                var waited = 0
                while (_uiState.value.artiState !is ArtiTorState.Connected &&
                    _uiState.value.artiState !is ArtiTorState.Error &&
                    waited < 75
                ) {
                    delay(1_000L)
                    waited++
                }
            }
            torClient.pingRelay(cleanUrl)
                .onSuccess { latency ->
                    _uiState.update { it.copy(relayTestState = RelayTestState.Success(latency)) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(relayTestState = RelayTestState.Failed(err.message ?: "Unreachable"))
                    }
                }
        }
    }

    private fun observeForegroundServiceState() {
        viewModelScope.launch {
            var sawRunning = false
            TorForegroundService.isRunning.collect { running ->
                if (running) sawRunning = true
                else if (sawRunning && _uiState.value.keepAlive) _uiState.update { it.copy(keepAlive = false) }
            }
        }
    }

    private fun bootstrapIdentity() {
        val st = _uiState.value
        if (st.ephemeralMode || !identityRepo.hasStoredIdentity()) {
            generateFreshKeys()
            return
        }
        viewModelScope.launch {
            try {
                applyLoadedIdentity(identityRepo.loadIdentity())
            } catch (_: SecurityException) {
                _uiState.update { it.copy(isLocked = true) }
                toast("Identity vault is locked. Please unlock to continue.", Toast.LENGTH_LONG)
            } catch (_: Exception) {
                identityRepo.wipeStorageOnly()
                toast("The saved identity could not be read, so a new one was created", Toast.LENGTH_LONG)
                generateFreshKeys()
            }
        }
    }

    private fun applyLoadedIdentity(stored: StoredIdentity, preferStored: Boolean = false) {
        val prefs = identityRepo.readPreferences(OrbotPortWatcher.DEFAULT_SOCKS_PORT)
        val resolvedAlias = if (preferStored) {
            stored.userAlias.ifBlank { prefs.userAlias }
        } else {
            prefs.userAlias.ifBlank { stored.userAlias }
        }
        val resolvedRelay = if (preferStored) {
            stored.relayUrl.ifBlank { prefs.relayUrl }
        } else {
            prefs.relayUrl.ifBlank { stored.relayUrl }
        }
        val resolvedBackup = if (preferStored) {
            stored.backupRelayUrl.ifBlank { prefs.backupRelayUrl }
        } else {
            prefs.backupRelayUrl.ifBlank { stored.backupRelayUrl }
        }
        val loadedContacts = stored.contacts.toMutableList()
        stored.peer?.let { peer ->
            if (loadedContacts.none { it.dropId == peer.dropId }) {
                loadedContacts.add(Contact(peer.dropId, "Peer ${peer.fingerprint.take(6)}", peer.dropId, peer.publicKeyArmored, peer.fingerprint))
            }
        }
        if (preferStored) {
            lockManager.replaceFromStoredIdentity(stored.appPinHash, stored.duressPinHash, stored.pinSaltHex)
        } else {
            lockManager.mergeFromStoredIdentity(stored.appPinHash, stored.duressPinHash, stored.pinSaltHex)
        }
        migrateLegacyPinsIfNeeded(stored)

        val contactsWithSelfChat = withSelfChatContact(stored.mine, loadedContacts)
        val effectiveUseTor = _uiState.value.useTorSocks ||
            torCoordinator.requiresTor(false, resolvedRelay, resolvedBackup)
        val curState = _uiState.value
        val persistedQueue = identityRepo.loadScheduledQueue(curState.ephemeralMode, curState.persistScheduledMessages)
        val effectiveAvatarMode = stored.avatarPrivacyMode.takeIf { it.isNotBlank() }
            ?: prefs.avatarPrivacyMode
        val effectiveAvatarDropIds = stored.avatarPrivacyDropIds.ifEmpty { prefs.avatarPrivacyDropIds }
        val shouldMigrateAvatarDropIds = prefs.avatarPrivacyDropIds.isNotEmpty() && stored.avatarPrivacyDropIds.isEmpty()

        _uiState.update {
            it.copy(
                myPgpKeys = stored.mine,
                userAlias = resolvedAlias,
                relayServerUrl = resolvedRelay,
                backupRelayUrl = resolvedBackup,
                activeRelayUrl = resolvedRelay.ifBlank { resolvedBackup },
                useTorSocks = effectiveUseTor,
                myAvatarBase64 = stored.myAvatarBase64,
                myAvatarHash = stored.myAvatarHash,
                contacts = contactsWithSelfChat,
                groups = stored.groups,
                appPinConfigured = lockManager.hasAppPin,
                duressPinConfigured = lockManager.hasDuressPin,
                scheduledMessages = if (it.scheduledMessages.isEmpty()) persistedQueue else it.scheduledMessages,
                avatarPrivacy = AvatarPrivacyConfig(
                    mode = AvatarPrivacyMode.fromCode(effectiveAvatarMode),
                    selectedDropIds = effectiveAvatarDropIds
                )
            )
        }
        if (shouldMigrateAvatarDropIds && !curState.ephemeralMode) {
            persistIdentityAsync()
        }
        identityRepo.scrubLegacyAvatarPrivacyDropIds()
        messagingService.hydrateReplayCache()
        syncBlePeerSecrets()
        syncLanMeshAuth()
        torCoordinator.applyNetworkConfig()
        torCoordinator.ensureTorEngineRunning()
        val st = _uiState.value
        torCoordinator.connectOrAwaitTor(stored.mine, stored.groups, st.offlineBleMeshEnabled, st.offlineWifiDirectEnabled)
        processPendingPairUriIfReady()
        processPendingRelayImportIfReady()
        processPendingShareIfReady()
    }

    private fun syncBlePeerSecrets() {
        val st = _uiState.value
        val myKeys = st.myPgpKeys ?: run {
            transport.bleMesh.updatePeerSecrets(emptyMap())
            return
        }
        val contactsSnapshot = st.contacts.filter { !it.isSelfChat && it.publicKeyArmored.isNotBlank() }
        viewModelScope.launch(Dispatchers.Default) {
            val secrets = HashMap<String, ByteArray>(contactsSnapshot.size)
            for (c in contactsSnapshot) {
                val secret = StandalonePgpEngine.derivePairwiseSecret(myKeys.privateKeyArmored, c.publicKeyArmored)
                if (secret != null) secrets[c.dropId.lowercase()] = secret
            }
            transport.bleMesh.updatePeerSecrets(secrets)
            secrets.values.forEach { it.fill(0) }
        }
    }

    private fun syncLanMeshAuth() {
        transport.localLanMesh.setIdentityAuth(
            signer = { challenge ->
                val keys = _uiState.value.myPgpKeys ?: return@setIdentityAuth null
                runCatching { StandalonePgpEngine.signChallenge(challenge, keys.privateKeyArmored) }.getOrNull()
            },
            verifier = { claimedDropId, challenge, proof ->
                val contact = _uiState.value.contacts.firstOrNull {
                    !it.isSelfChat && it.dropId.equals(claimedDropId, ignoreCase = true)
                } ?: return@setIdentityAuth false
                StandalonePgpEngine.verifyChallenge(challenge, proof, contact.publicKeyArmored)
            }
        )
    }

    private fun withSelfChatContact(keys: PgpKeyPairArmored, contacts: List<Contact>): List<Contact> {
        val self = Contact(
            id = keys.dropId,
            alias = "Saved Messages",
            dropId = keys.dropId,
            publicKeyArmored = keys.publicKeyArmored,
            fingerprint = keys.fingerprint,
            isSelfChat = true
        )
        return contacts.filterNot { it.isSelfChat || it.dropId == keys.dropId } + self
    }

    private fun buildIdentitySnapshot(): StoredIdentity? {
        val st = _uiState.value
        val mine = st.myPgpKeys ?: return null
        return StoredIdentity(
            mine = mine,
            peer = null,
            userAlias = st.userAlias,
            relayUrl = st.relayServerUrl,
            backupRelayUrl = st.backupRelayUrl,
            myAvatarBase64 = st.myAvatarBase64,
            myAvatarHash = st.myAvatarHash,
            contacts = st.contacts,
            groups = st.groups,
            duressPinHash = lockManager.duressPinHash,
            appPinHash = lockManager.appPinHash,
            pinSaltHex = lockManager.pinSaltHex,
            avatarPrivacyMode = st.avatarPrivacy.mode.code,
            avatarPrivacyDropIds = st.avatarPrivacy.selectedDropIds
        )
    }

    private fun persistIdentityAsync() {
        syncBlePeerSecrets()
        syncLanMeshAuth()
        if (_uiState.value.ephemeralMode) return
        val snapshot = buildIdentitySnapshot() ?: return
        viewModelScope.launch { identityRepo.saveIdentity(snapshot, ephemeralMode = false) }
    }

    fun generateFreshKeys(alias: String? = null, exitOnboardingWhenDone: Boolean = false) {
        val resolvedAlias = if (!alias.isNullOrBlank()) GhostKeyUtils.sanitizeAlias(alias) else _uiState.value.userAlias
        _uiState.update { it.copy(userAlias = resolvedAlias, isGeneratingKey = true) }
        viewModelScope.launch {
            try {
                val pair = identityRepo.generateFreshIdentity(resolvedAlias.ifBlank { null })
                messagingService.clearAllMessages()
                identityRepo.clearOutgoingSeqs()
                StandalonePgpEngine.clearCache()
                _uiState.update { cur ->
                    cur.copy(
                        myPgpKeys = pair,
                        contacts = withSelfChatContact(pair, cur.contacts),
                        activeChatContact = null,
                        activeChatGroup = null,
                        activeChatIsRequest = false
                    )
                }
                if (!_uiState.value.ephemeralMode) {
                    buildIdentitySnapshot()?.let { identityRepo.saveIdentity(it, ephemeralMode = false) }
                    identityRepo.scrubLegacyPinPrefs()
                }
                _uiState.update { cur ->
                    cur.copy(
                        isGeneratingKey = false,
                        isOnboarding = if (exitOnboardingWhenDone) false else cur.isOnboarding
                    )
                }
                val st = _uiState.value
                torCoordinator.connectOrAwaitTor(pair, st.groups, st.offlineBleMeshEnabled, st.offlineWifiDirectEnabled)
                processPendingPairUriIfReady()
                processPendingRelayImportIfReady()
                processPendingShareIfReady()
            } catch (e: Exception) {
                _uiState.update { cur ->
                    cur.copy(
                        isGeneratingKey = false,
                        isOnboarding = if (exitOnboardingWhenDone) false else cur.isOnboarding
                    )
                }
                toast("Key generation failed: ${e.message}", Toast.LENGTH_LONG)
            }
        }
    }

    fun setOfflineBleMeshEnabled(enabled: Boolean) {
        _uiState.update { it.copy(offlineBleMeshEnabled = enabled) }
        val st = _uiState.value
        identityRepo.saveOfflineMeshPrefs(enabled, st.offlineWifiDirectEnabled)
        if (enabled) st.myPgpKeys?.dropId?.let { transport.bleMesh.start(it) } else transport.bleMesh.stop()
    }

    fun setOfflineWifiDirectEnabled(enabled: Boolean) {
        _uiState.update { it.copy(offlineWifiDirectEnabled = enabled) }
        val st = _uiState.value
        identityRepo.saveOfflineMeshPrefs(st.offlineBleMeshEnabled, enabled)
        if (enabled) transport.wifiDirect.startDiscovery() else transport.wifiDirect.stop()
    }

    fun decryptMessage(msg: ChatMessage, dropId: String, fromRelay: Boolean = true) {
        val keys = _uiState.value.myPgpKeys ?: return
        viewModelScope.launch {
            incomingMessageMutex.withLock {
                try {
                    val st = _uiState.value
                    val decrypted = messagingService.decryptAndProcess(
                        msg = msg,
                        dropId = dropId,
                        myKeys = keys,
                        contacts = st.contacts,
                        contactRequests = st.contactRequests,
                        groups = st.groups,
                        allowUnverifiedMessages = st.allowUnverifiedMessages,
                        fromRelay = fromRelay,
                        allowContactRequests = st.allowContactRequests,
                        onGroupInviteReceived = { newGroup ->
                            var added = false
                            _uiState.update { cur ->
                                val myDrop = cur.myPgpKeys?.dropId
                                val idCollidesWithDirect = StandalonePgpEngine.isValidHex32(newGroup.id) ||
                                    newGroup.id.equals(myDrop, ignoreCase = true) ||
                                    cur.contacts.any { it.dropId.equals(newGroup.id, ignoreCase = true) }
                                if (!idCollidesWithDirect &&
                                    cur.groups.size < MAX_JOINED_GROUPS &&
                                    cur.groups.none { it.id == newGroup.id || it.groupDropId == newGroup.groupDropId }
                                ) {
                                    val contactFpByDrop = cur.contacts.associate {
                                        it.dropId.lowercase() to it.fingerprint.replace(" ", "").uppercase()
                                    }
                                    val validatedMembers = newGroup.members
                                        .take(64)
                                        .filter { m ->
                                            val knownFp = contactFpByDrop[m.dropId.lowercase()]
                                            knownFp == null || knownFp == m.fingerprint.replace(" ", "").uppercase()
                                        }
                                    added = true
                                    cur.copy(groups = cur.groups + newGroup.copy(members = validatedMembers))
                                } else cur
                            }
                            if (added) {
                                persistIdentityAsync()
                                toast("Invited to group: ${newGroup.name} 👥", Toast.LENGTH_LONG)
                            }
                        },
                        onProfileUpdated = { senderDrop, alias, avatarB64, avatarHash ->
                            var changed = false
                            _uiState.update { cur ->
                                val updatedContacts = vault.updateContactProfile(cur.contacts, senderDrop, alias, avatarB64, avatarHash)
                                if (updatedContacts !== cur.contacts) {
                                    changed = true
                                    cur.copy(contacts = updatedContacts)
                                } else cur
                            }
                            if (changed) persistIdentityAsync()
                        },
                        onGroupControlReceived = { ctrl, senderDrop -> handleIncomingGroupControl(ctrl, senderDrop) },
                        onChatClearedByPeer = { _, peerAlias ->
                            toast("$peerAlias cleared this chat for both sides", Toast.LENGTH_LONG)
                        },
                        onContactRequestReceived = ::handleIncomingContactRequest,
                        onContactPolicyReceived = ::handleIncomingContactPolicy,
                        onKeyChangedDetected = ::flagContactKeyChanged,
                        onSequenceAnomaly = { _, _, _ -> }
                    )
                    if (decrypted != null) {
                        val stNow = _uiState.value
                        val activeId = stNow.activeChatGroup?.id ?: stNow.activeChatContact?.dropId
                        val isChatMuted = stNow.groups.firstOrNull { it.id == decrypted.chatId }?.isMuted == true ||
                            stNow.contacts.firstOrNull { it.dropId == decrypted.chatId }?.isMuted == true
                        if (isForeground && stNow.navScreen == AppNavScreen.CHAT_VIEW && activeId == decrypted.chatId) {
                            markChatRead(decrypted.chatId)
                        } else if (!isForeground &&
                            !isChatMuted &&
                            !decrypted.isAuxiliaryEvent &&
                            decrypted.content !is MessageContent.ProfileUpdate &&
                            decrypted.content !is MessageContent.GroupControl
                        ) {
                            PushNotificationManager.postMessageNotification(appContext)
                        }
                    }
                } catch (_: Exception) {
                    // Errors during decryption are handled inside decryptAndProcess without spurious notifications
                }
            }
        }
    }

    private fun handleIncomingGroupControl(ctrl: MessageContent.GroupControl, senderDrop: String?) {
        if (senderDrop.isNullOrBlank()) return
        var applied = false
        _uiState.update { cur ->
            val idx = cur.groups.indexOfFirst { it.id == ctrl.groupId }
            if (idx < 0) return@update cur
            val group = cur.groups[idx]
            if (group.members.none { it.dropId == senderDrop }) return@update cur
            val updatedGroup = when (ctrl.action) {
                WireMessage.GROUP_ACTION_LEAVE -> {
                    val target = ctrl.targetDropId ?: senderDrop
                    if (target != senderDrop) return@update cur
                    vault.removeGroupMember(group, target)
                }
                WireMessage.GROUP_ACTION_KEY_ROTATE -> {
                    val nextKey = ctrl.newSharedKey ?: return@update cur
                    group.copy(sharedKeyBase64 = nextKey)
                }
                else -> return@update cur
            }
            applied = true
            val list = cur.groups.toMutableList().apply { set(idx, updatedGroup) }
            cur.copy(
                groups = list,
                activeChatGroup = if (cur.activeChatGroup?.id == updatedGroup.id) updatedGroup else cur.activeChatGroup
            )
        }
        if (applied) persistIdentityAsync()
    }

    private fun activeTarget(): ChatTarget? {
        val st = _uiState.value
        return when {
            st.activeChatGroup != null -> ChatTarget.Group(st.activeChatGroup)
            st.activeChatContact != null -> ChatTarget.Direct(st.activeChatContact)
            else -> null
        }
    }

    private fun requestPolicyMessage(specialContent: Boolean = false): String {
        val strings = if (_uiState.value.language == AppLanguage.AR) ArStrings else EnStrings
        return if (specialContent) strings.requestContentRestricted else strings.requestReplyDisabled
    }

    private fun hasPendingRequestForContact(dropId: String): Boolean {
        val st = _uiState.value
        return st.contactRequests.any { it.dropId == dropId } ||
            st.contacts.any { it.dropId == dropId && it.outgoingRequestPending }
    }

    private fun hasPendingRequestForActiveChat(): Boolean {
        val st = _uiState.value
        val dropId = st.activeChatContact?.dropId ?: return false
        return hasPendingRequestForContact(dropId)
    }

    private fun sendContactPolicy(request: ContactRequest, policy: String) {
        val st = _uiState.value
        val keys = st.myPgpKeys ?: return
        viewModelScope.launch {
            messagingService.sendContactPolicy(
                recipientDropId = request.dropId,
                recipientPublicKey = request.publicKeyArmored,
                myKeys = keys,
                policy = policy,
                userAlias = st.userAlias
            ).onFailure {
                toast("Could not update contact request permission: ${it.message}", Toast.LENGTH_LONG)
            }
        }
    }

    private fun handleIncomingContactPolicy(sender: Contact, policy: String) {
        var changed = false
        _uiState.update { st ->
            val current = st.contacts.find { it.dropId == sender.dropId } ?: return@update st
            if (!current.outgoingRequestPending || !current.fingerprint.equals(sender.fingerprint, ignoreCase = true)) {
                return@update st
            }
            val updated = when (policy) {
                "allow" -> current.copy(remoteAllowsUnverifiedMessages = true)
                "deny" -> current.copy(remoteAllowsUnverifiedMessages = false)
                "accepted" -> current.copy(
                    outgoingRequestPending = false,
                    remoteAllowsUnverifiedMessages = false
                )
                else -> return@update st
            }
            changed = true
            st.copy(
                contacts = st.contacts.map { if (it.dropId == sender.dropId) updated else it },
                activeChatContact = st.activeChatContact?.takeIf { it.dropId == sender.dropId }?.let { updated }
                    ?: st.activeChatContact
            )
        }
        if (changed) persistIdentityAsync()
    }

    private fun launchSendToActiveChat(
        onUnavailable: () -> Unit = {},
        action: suspend (ChatTarget, PgpKeyPairArmored, String) -> Result<DeliveryState>
    ) {
        val st = _uiState.value
        val target = activeTarget() ?: run {
            onUnavailable()
            return toast("Please select a contact or group first!", Toast.LENGTH_LONG)
        }
        val keys = st.myPgpKeys ?: run {
            onUnavailable()
            return toast("No active PGP key in RAM. Please generate keys first.", Toast.LENGTH_SHORT)
        }
        val alias = st.userAlias
        val pendingRequestId = if (st.activeChatIsRequest) st.activeChatContact?.dropId else null
        viewModelScope.launch {
            val currentState = _uiState.value
            if (pendingRequestId != null &&
                currentState.contactRequests.any { it.dropId == pendingRequestId } &&
                !currentState.allowUnverifiedMessages
            ) {
                onUnavailable()
                toast(requestPolicyMessage(), Toast.LENGTH_LONG)
                return@launch
            }
            val outgoingContact = (target as? ChatTarget.Direct)?.contact?.dropId?.let { dropId ->
                currentState.contacts.find { it.dropId == dropId }
            }
            if (outgoingContact != null && !outgoingContact.canSendDirectContent()) {
                onUnavailable()
                toast(requestPolicyMessage(), Toast.LENGTH_LONG)
                return@launch
            }
            action(target, keys, alias).onFailure { toast(messagingService.formatFriendlySendError(it), Toast.LENGTH_LONG) }
        }
    }

    fun sendMessageToActiveChat(text: String, replyToId: String? = null) {
        checkSendNudesEasterEgg(text)
        launchSendToActiveChat { t, k, a -> messagingService.sendText(t, text, k, a, replyToId) }
    }
    fun sendMediaToActiveChat(uris: List<Uri>, caption: String = "", allowSave: Boolean = false) {
        if (uris.isEmpty()) return
        val cleanCaption = caption.trim()
        if (cleanCaption.isNotEmpty()) {
            checkSendNudesEasterEgg(cleanCaption)
        }
        launchSendToActiveChat(
            onUnavailable = { uris.forEach { deleteTemporaryCameraMedia(appContext, it) } }
        ) { target, keys, alias ->
            var lastState = DeliveryState.NONE
            var firstFailure: Throwable? = null
            var nextUriIndex = 0
            try {
                while (nextUriIndex < uris.size) {
                    val result = messagingService.sendMediaUri(target, uris[nextUriIndex], keys, alias, allowSave = allowSave)
                    nextUriIndex++
                    result.fold(
                        onSuccess = { lastState = it },
                        onFailure = { if (firstFailure == null) firstFailure = it }
                    )
                }
                if (cleanCaption.isNotEmpty() && firstFailure == null) {
                    messagingService.sendText(target, cleanCaption, keys, alias, replyToId = null)
                }
            } finally {
                uris.drop(nextUriIndex).forEach { deleteTemporaryCameraMedia(appContext, it) }
            }
            firstFailure?.let { Result.failure<DeliveryState>(it) } ?: Result.success(lastState)
        }
    }

    fun sendPollToActiveChat(question: String, options: List<String>) {
        if (hasPendingRequestForActiveChat()) {
            toast(requestPolicyMessage(specialContent = true), Toast.LENGTH_LONG)
            return
        }
        launchSendToActiveChat { target, keys, alias ->
            messagingService.sendPoll(target, question, options, keys, alias)
        }
    }

    fun voteInActivePoll(pollId: String, optionId: String) {
        if (hasPendingRequestForActiveChat()) {
            toast(requestPolicyMessage(specialContent = true), Toast.LENGTH_LONG)
            return
        }
        launchSendToActiveChat { target, keys, alias ->
            messagingService.sendPollVote(target, pollId, optionId, keys, alias)
        }
    }

    fun reactToMessage(targetMessage: ChatMessage, emoji: String) {
        if (hasPendingRequestForActiveChat()) {
            toast(requestPolicyMessage(specialContent = true), Toast.LENGTH_LONG)
            return
        }
        val cleanEmoji = emoji.trim()
        val currentEmoji = localReactionEmoji(messagingService.messages.value, targetMessage)
        val nextEmoji = if (cleanEmoji.isNotEmpty() && currentEmoji == cleanEmoji) "" else cleanEmoji
        val targetId = targetMessage.resolvedWireId()
        launchSendToActiveChat { target, keys, alias ->
            messagingService.sendReaction(target, targetId, nextEmoji, keys, alias)
        }
    }

    fun startRecordingAudio() {
        val st = _uiState.value
        val outgoingContact = st.activeChatContact?.let { contact ->
            st.contacts.find { it.dropId == contact.dropId }
        }
        if ((st.activeChatIsRequest && !st.allowUnverifiedMessages) ||
            (outgoingContact != null && !outgoingContact.canSendDirectContent())
        ) {
            toast(requestPolicyMessage(), Toast.LENGTH_LONG)
            return
        }
        if (activeTarget() == null) return toast("Please select a contact or group first!", Toast.LENGTH_SHORT)
        if (!audioCoordinator.startRecording()) toast("Could not access microphone", Toast.LENGTH_SHORT)
    }

    fun onStopAudioRecording() {
        audioCoordinator.stopRecording { result ->
            launchSendToActiveChat { t, k, a -> messagingService.sendAudioNote(t, result, k, a) }
        }
    }

    fun onCancelAudioRecording() = audioCoordinator.cancelRecording()
    fun toggleAudioPlayback(msg: ChatMessage) {
        (msg.content as? MessageContent.AudioNote)?.audioBytes?.let { audioCoordinator.togglePlayback(msg.id, it) }
    }
    fun seekAudio(msg: ChatMessage, fraction: Float) = audioCoordinator.seekTo(msg.id, fraction)

    fun navigateTo(screen: AppNavScreen) {
        val clearActive = screen != AppNavScreen.CHAT_VIEW
        _uiState.update {
            it.copy(
                navScreen = screen,
                activeChatContact = if (clearActive) null else it.activeChatContact,
                activeChatGroup = if (clearActive) null else it.activeChatGroup,
                activeChatIsRequest = if (clearActive) false else it.activeChatIsRequest
            )
        }
    }

    fun selectChat(chatId: String) {
        markChatRead(chatId)
        _uiState.update { st ->
            val matchedContact = st.contacts.find { it.dropId == chatId }
            val matchedGroup = if (matchedContact == null) st.groups.find { it.id == chatId } else null
            st.copy(
                activeChatContact = matchedContact,
                activeChatGroup = matchedGroup,
                activeChatIsRequest = false,
                navScreen = AppNavScreen.CHAT_VIEW
            )
        }
    }

    fun selectContactRequest(dropId: String) {
        val request = _uiState.value.contactRequests.find { it.dropId == dropId } ?: return
        markChatRead(dropId)
        _uiState.update { st ->
            st.copy(
                activeChatContact = Contact(
                    id = request.dropId,
                    alias = request.alias,
                    dropId = request.dropId,
                    publicKeyArmored = request.publicKeyArmored,
                    fingerprint = request.fingerprint,
                    avatarBase64 = request.avatarBase64,
                    avatarHash = request.avatarHash
                ),
                activeChatGroup = null,
                activeChatIsRequest = true,
                navScreen = AppNavScreen.CHAT_VIEW
            )
        }
    }

    fun markChatRead(chatId: String) {
        lastReadByChat.update { it + (chatId to System.currentTimeMillis()) }
    }

    fun dismissKeyChangedWarning(dropId: String) = clearKeyChangedWarning(dropId)

    fun clearKeyChangedWarning(dropId: String) {
        _uiState.update { st ->
            st.copy(
                contacts = st.contacts.map { if (it.dropId == dropId) it.copy(keyChangedWarning = false) else it },
                activeChatContact = st.activeChatContact?.takeIf { it.dropId == dropId }?.copy(keyChangedWarning = false)
                    ?: st.activeChatContact
            )
        }
        persistIdentityAsync()
    }

    fun flagContactKeyChanged(dropId: String) {
        var flagged = false
        var peerAlias = ""
        _uiState.update { st ->
            val target = st.contacts.find { it.dropId == dropId && !it.isSelfChat } ?: return@update st
            flagged = true
            peerAlias = target.alias
            val updated = st.contacts.map {
                if (it.dropId == dropId) it.copy(keyChangedWarning = true, isVerified = false) else it
            }
            st.copy(
                contacts = updated,
                activeChatContact = st.activeChatContact?.takeIf { it.dropId == dropId }
                    ?.copy(keyChangedWarning = true, isVerified = false)
                    ?: st.activeChatContact
            )
        }
        if (flagged) {
            persistIdentityAsync()
            toast("Security warning: key fingerprint changed for $peerAlias", Toast.LENGTH_LONG)
        }
    }

    fun togglePinChats(chatIds: Set<String>) = updateChatFlags(chatIds) { curPinned, _, _ ->
        val target = !curPinned
        Triple(target, null, null)
    }

    fun toggleMuteChats(chatIds: Set<String>) = updateChatFlags(chatIds) { _, curMuted, _ ->
        val target = !curMuted
        Triple(null, target, null)
    }

    fun toggleArchiveChats(chatIds: Set<String>) = updateChatFlags(chatIds) { _, _, curArchived ->
        val target = !curArchived
        Triple(null, null, target)
    }

    private inline fun updateChatFlags(
        chatIds: Set<String>,
        compute: (anyPinned: Boolean, anyMuted: Boolean, anyArchived: Boolean) -> Triple<Boolean?, Boolean?, Boolean?>
    ) {
        if (chatIds.isEmpty()) return
        _uiState.update { st ->
            val matchingContacts = st.contacts.filter { it.dropId in chatIds }
            val matchingGroups = st.groups.filter { it.id in chatIds }
            val allPinned = (matchingContacts.map { it.isPinned } + matchingGroups.map { it.isPinned }).all { it }
            val allMuted = (matchingContacts.map { it.isMuted } + matchingGroups.map { it.isMuted }).all { it }
            val allArchived = (matchingContacts.map { it.isArchived } + matchingGroups.map { it.isArchived }).all { it }
            val (pin, mute, arch) = compute(allPinned, allMuted, allArchived)
            val updatedContacts = st.contacts.map { c ->
                if (c.dropId in chatIds) c.copy(
                    isPinned = pin ?: c.isPinned,
                    isMuted = mute ?: c.isMuted,
                    isArchived = arch ?: c.isArchived
                ) else c
            }
            val updatedGroups = st.groups.map { g ->
                if (g.id in chatIds) g.copy(
                    isPinned = pin ?: g.isPinned,
                    isMuted = mute ?: g.isMuted,
                    isArchived = arch ?: g.isArchived
                ) else g
            }
            st.copy(contacts = updatedContacts, groups = updatedGroups)
        }
        persistIdentityAsync()
    }

    fun clearChatsHistory(chatIds: Set<String>) {
        chatIds.forEach { messagingService.clearChatMessages(it) }
    }

    fun deleteChats(chatIds: Set<String>) {
        val st = _uiState.value
        val groupIds = st.groups.filter { it.id in chatIds }.map { it.id }
        val contactIds = st.contacts.filter { it.dropId in chatIds }.map { it.dropId }
        groupIds.forEach { leaveAndDeleteGroup(it) }
        contactIds.forEach { deleteContact(it) }
        // Clear any leftover messages for unsaved chatIds
        chatIds.filter { it !in groupIds && it !in contactIds }.forEach { messagingService.clearChatMessages(it) }
        pruneChatIdsFromFolders(chatIds)
    }

    fun addOrOpenContact(contact: Contact) {
        val st = _uiState.value
        if (contact.dropId == st.myPgpKeys?.dropId) {
            if (!st.savedMessagesEnabled) return
            val self = st.contacts.firstOrNull { it.isSelfChat } ?: return
            _uiState.update {
                it.copy(
                    activeChatContact = self,
                    activeChatGroup = null,
                    activeChatIsRequest = false,
                    navScreen = AppNavScreen.CHAT_VIEW
                )
            }
            return
        }
        val pendingReq = st.contactRequests.find {
            it.dropId == contact.dropId && it.fingerprint.equals(contact.fingerprint, ignoreCase = true)
        }
        if (pendingReq != null) {
            acceptContactRequest(
                dropId = pendingReq.dropId,
                aliasOverride = contact.alias,
                isVerifiedOverride = contact.isVerified
            )
            return
        }
        var isNew = false
        var resolved = contact
        _uiState.update { cur ->
            isNew = cur.contacts.none { it.dropId == contact.dropId }
            val updated = vault.upsertContact(cur.contacts, contact)
            resolved = updated.firstOrNull { it.dropId == contact.dropId } ?: contact
            cur.copy(
                contacts = updated,
                activeChatContact = resolved,
                activeChatGroup = null,
                activeChatIsRequest = false,
                navScreen = AppNavScreen.CHAT_VIEW
            )
        }
        persistIdentityAsync()
        val after = _uiState.value
        if (isNew && (after.myAvatarBase64 != null || after.userAlias.isNotBlank())) {
            broadcastProfileRespectingPrivacy(listOf(resolved))
        }
    }

    fun createGroup(group: GroupChat) {
        _uiState.update { st ->
            st.copy(groups = st.groups + group, activeChatGroup = group, activeChatContact = null, navScreen = AppNavScreen.CHAT_VIEW)
        }
        persistIdentityAsync()
        val st = _uiState.value
        st.myPgpKeys?.let { keys -> viewModelScope.launch { messagingService.inviteMembersToGroup(group, keys, st.userAlias) } }
    }

    fun setContactVerified(contactDropId: String, verified: Boolean) {
        val beforeContact = _uiState.value.contacts.find { it.dropId == contactDropId }
        _uiState.update { st ->
            val updated = st.contacts.map { if (it.dropId == contactDropId) it.copy(isVerified = verified, keyChangedWarning = false) else it }
            st.copy(
                contacts = updated,
                activeChatContact = st.activeChatContact?.takeIf { it.dropId == contactDropId }?.let { updated.find { c -> c.dropId == contactDropId } }
                    ?: st.activeChatContact
            )
        }
        persistIdentityAsync()
        val afterContact = _uiState.value.contacts.find { it.dropId == contactDropId }
        val privacy = _uiState.value.avatarPrivacy
        if (beforeContact != null && afterContact != null && !afterContact.isSelfChat) {
            if (verified && privacy.canContactSeeAvatar(afterContact)) {
                broadcastProfileRespectingPrivacy(listOf(afterContact))
            } else if (!verified && privacy.canContactSeeAvatar(beforeContact)) {
                val keys = _uiState.value.myPgpKeys
                if (keys != null) {
                    val alias = _uiState.value.userAlias
                    viewModelScope.launch {
                        messagingService.broadcastProfileUpdate(listOf(afterContact), keys, alias, "", "")
                    }
                }
            }
        }
    }

    fun setDisappearingTimerForActiveContact(ttlSeconds: Long?) {
        _uiState.update { st ->
            val contact = st.activeChatContact ?: return@update st
            val updatedContact = contact.copy(disappearingTtlSeconds = ttlSeconds)
            val updatedList = st.contacts.map { if (it.dropId == contact.dropId) updatedContact else it }
            st.copy(contacts = updatedList, activeChatContact = updatedContact)
        }
        persistIdentityAsync()
    }

    fun setProfilePictureFromUri(uri: Uri) {
        viewModelScope.launch {
            val res = vault.loadSanitizedAvatar(uri) ?: return@launch toast("Could not process profile picture", Toast.LENGTH_SHORT)
            val (b64, hash) = res
            if (hash == _uiState.value.myAvatarHash) return@launch
            _uiState.update { it.copy(myAvatarBase64 = b64, myAvatarHash = hash) }
            persistIdentityAsync()
            broadcastProfileRespectingPrivacy(_uiState.value.contacts.filterNot { it.isSelfChat })
            toast("Profile picture updated (EXIF stripped)", Toast.LENGTH_SHORT)
        }
    }

    fun updateAvatarPrivacy(newConfig: AvatarPrivacyConfig) {
        val oldConfig = _uiState.value.avatarPrivacy
        _uiState.update { it.copy(avatarPrivacy = newConfig) }
        identityRepo.saveAvatarPrivacy(newConfig, _uiState.value.ephemeralMode)
        persistIdentityAsync()
        broadcastProfileRespectingPrivacy(
            targets = _uiState.value.contacts.filterNot { it.isSelfChat },
            previousConfig = oldConfig
        )
    }

    private fun broadcastProfileRespectingPrivacy(
        targets: List<Contact>,
        previousConfig: AvatarPrivacyConfig? = null
    ) {
        val st = _uiState.value
        val keys = st.myPgpKeys ?: return
        val nonSelf = targets.filterNot { it.isSelfChat }
        if (nonSelf.isEmpty()) return

        val allowed = nonSelf.filter { st.avatarPrivacy.canContactSeeAvatar(it) }
        val revoked = if (previousConfig != null) {
            nonSelf.filter { previousConfig.canContactSeeAvatar(it) && !st.avatarPrivacy.canContactSeeAvatar(it) }
        } else {
            emptyList()
        }
        val aliasOnly = nonSelf.filter { c -> c !in allowed && c !in revoked && previousConfig == null }

        viewModelScope.launch {
            if (allowed.isNotEmpty() && (st.myAvatarBase64 != null || st.userAlias.isNotBlank())) {
                messagingService.broadcastProfileUpdate(allowed, keys, st.userAlias, st.myAvatarBase64, st.myAvatarHash)
            }
            if (revoked.isNotEmpty()) {
                messagingService.broadcastProfileUpdate(revoked, keys, st.userAlias, "", "")
            }
            if (aliasOnly.isNotEmpty() && st.userAlias.isNotBlank()) {
                messagingService.broadcastProfileUpdate(aliasOnly, keys, st.userAlias, null, null)
            }
        }
    }

    fun clearChatHistory(chatId: String) = clearChatsHistory(setOf(chatId))

    fun deleteMessage(messageId: String) = messagingService.deleteMessageById(messageId)

    fun clearChatForBoth(contact: Contact) {
        val st = _uiState.value
        val keys = st.myPgpKeys
        messagingService.clearChatMessages(contact.dropId)
        if (keys == null) {
            toast("Cleared locally (no PGP key to notify peer)", Toast.LENGTH_SHORT)
            return
        }
        viewModelScope.launch {
            messagingService.sendClearChat(contact, keys, st.userAlias)
                .onSuccess { toast("Chat cleared for both sides", Toast.LENGTH_SHORT) }
                .onFailure { toast("Cleared locally; could not notify peer (${it.message})", Toast.LENGTH_LONG) }
        }
    }

    fun deleteContact(dropId: String) {
        if (_uiState.value.contacts.any { it.dropId == dropId && it.isSelfChat }) {
            messagingService.clearChatMessages(dropId)
            return
        }
        messagingService.clearChatMessages(dropId)
        lastReadByChat.update { it - dropId }
        _uiState.update { st ->
            val clearedActive = st.activeChatContact?.dropId == dropId
            st.copy(
                contacts = st.contacts.filterNot { it.dropId == dropId },
                activeChatContact = if (clearedActive) null else st.activeChatContact,
                navScreen = if (clearedActive) AppNavScreen.CHATS_LIST else st.navScreen
            )
        }
        persistIdentityAsync()
        pruneChatIdsFromFolders(setOf(dropId))
    }

    fun leaveAndDeleteGroup(groupId: String) {
        val st = _uiState.value
        val group = st.groups.find { it.id == groupId } ?: return
        viewModelScope.launch {
            messagingService.sendGroupControl(
                group = group,
                action = WireMessage.GROUP_ACTION_LEAVE,
                targetDropId = st.myPgpKeys?.dropId,
                myKeys = st.myPgpKeys,
                userAlias = st.userAlias
            )
        }
        messagingService.clearChatMessages(groupId)
        lastReadByChat.update { it - groupId }
        _uiState.update { cur ->
            val clearedActive = cur.activeChatGroup?.id == groupId
            cur.copy(
                groups = cur.groups.filterNot { it.id == groupId },
                activeChatGroup = if (clearedActive) null else cur.activeChatGroup,
                navScreen = if (clearedActive) AppNavScreen.CHATS_LIST else cur.navScreen
            )
        }
        persistIdentityAsync()
        pruneChatIdsFromFolders(setOf(groupId))
    }

    fun startOfflineApkSharing(createWifiDirectGroup: Boolean = true) { transport.startOfflineApkSharing(createWifiDirectGroup) }
    fun stopOfflineApkSharing() { transport.stopOfflineApkSharing() }

    fun exportEncryptedBackup(passphrase: String): Result<String> {
        val snapshot = buildIdentitySnapshot() ?: return Result.failure(IllegalStateException("No identity loaded"))
        return vault.exportBackup(snapshot, passphrase)
    }

    fun importEncryptedBackup(backupJson: String, passphrase: String): Result<Unit> =
        vault.importBackup(backupJson, passphrase).mapCatching { stored ->
            val mine = stored.mine
            require(
                StandalonePgpEngine.isValidHex32(mine.dropId) &&
                    StandalonePgpEngine.isValidHex32(mine.readToken) &&
                    StandalonePgpEngine.deriveDropId(mine.readToken) == mine.dropId
            ) { "Backup contains an invalid identity Drop-ID or Read-Token" }
            StandalonePgpEngine.parsePeerKey(mine.publicKeyArmored)
            require(mine.privateKeyArmored.contains("-----BEGIN PGP PRIVATE KEY BLOCK-----")) {
                "Backup contains an invalid private key"
            }
            messagingService.clearAllMessages(wipePersistedReplay = true)
            StandalonePgpEngine.clearCache()
            lastReadByChat.value = emptyMap()
            applyLoadedIdentity(stored, preferStored = true)
            val ephemeral = _uiState.value.ephemeralMode
            if (!ephemeral) {
                val hasImportedPin = !stored.appPinHash.isNullOrBlank()
                val allowDeviceAuth = _uiState.value.biometricUnlockEnabled && lockManager.hasDeviceKeyguard()
                // Clear stale lock slots from any previous identity so the imported identity is
                // never encrypted under an old PIN; attach authSlot immediately if available.
                identityRepo.configureVaultLock(lockEnabled = false, clearPinSlot = true)
                val authSlotReady = if ((hasImportedPin || _uiState.value.lockEnabled) && allowDeviceAuth) {
                    identityRepo.configureVaultLock(lockEnabled = true, clearPinSlot = true, enableDeviceAuth = true)
                } else {
                    false
                }
                val lockOn = hasImportedPin || authSlotReady
                _uiState.update { it.copy(lockEnabled = lockOn, isLocked = hasImportedPin && !authSlotReady) }
                identityRepo.saveRelayAndAliasPrefs(
                    _uiState.value.relayServerUrl,
                    _uiState.value.userAlias,
                    ephemeralMode = false,
                    markOnboarded = true
                )
                identityRepo.savePinsToPrefs(
                    stored.appPinHash,
                    stored.duressPinHash,
                    stored.pinSaltHex,
                    lockEnabled = lockOn,
                    ephemeralMode = false
                )
                identityRepo.saveIdentitySync(stored, ephemeralMode = false)
            }
        }

    fun sendContactIntroduction(targetContact: Contact, contactToIntroduce: Contact) {
        if (hasPendingRequestForContact(targetContact.dropId)) {
            toast(requestPolicyMessage(specialContent = true), Toast.LENGTH_LONG)
            return
        }
        val keys = _uiState.value.myPgpKeys ?: return
        viewModelScope.launch {
            messagingService.sendContactIntroduction(targetContact, contactToIntroduce, keys, _uiState.value.userAlias)
                .onSuccess { toast("Introduction sent to ${targetContact.alias} 🤝", Toast.LENGTH_SHORT) }
                .onFailure { toast("Failed to introduce: ${it.message}", Toast.LENGTH_LONG) }
        }
    }

    fun addIntroducedContact(alias: String, dropId: String, armoredKey: String, safetyCode: String?) {
        val st = _uiState.value
        vault.parseIntroducedContact(st.myPgpKeys, st.contacts, alias, dropId, armoredKey, safetyCode)
            .onSuccess { contact ->
                _uiState.update { it.copy(contacts = it.contacts + contact) }
                persistIdentityAsync()
                broadcastProfileRespectingPrivacy(listOf(contact))
                toast("Added ${contact.alias} to contacts 🛡️", Toast.LENGTH_SHORT)
            }
            .onFailure { err ->
                if (err is KeyMismatchException) flagContactKeyChanged(err.existingDropId)
                else toast(err.message ?: "Could not add contact", Toast.LENGTH_LONG)
            }
    }

    fun setAppPin(pin: String?) {
        val st = _uiState.value
        runCatching {
            val locked = lockManager.setAppPin(pin, st.ephemeralMode)
            if (!st.ephemeralMode) {
                identityRepo.configureVaultLock(
                    lockEnabled = locked,
                    appPin = pin,
                    clearPinSlot = pin == null,
                    enableDeviceAuth = locked && st.biometricUnlockEnabled && lockManager.hasDeviceKeyguard()
                )
            }
            _uiState.update { it.copy(lockEnabled = locked, appPinConfigured = lockManager.hasAppPin) }
            persistIdentityAsync()
        }.onFailure { err ->
            toast("Could not save PIN: ${err.message ?: "error"}", Toast.LENGTH_LONG)
        }
    }

    fun setDuressPin(pin: String?) {
        val st = _uiState.value
        runCatching {
            lockManager.setDuressPin(pin, st.lockEnabled, st.ephemeralMode)
            _uiState.update { it.copy(duressPinConfigured = lockManager.hasDuressPin) }
            persistIdentityAsync()
        }.onFailure { err ->
            toast("Could not save Duress PIN: ${err.message ?: "error"}", Toast.LENGTH_LONG)
        }
    }

    fun saveAllSettings(newUrl: String, newTor: Boolean, newKeepAlive: Boolean, newEphemeral: Boolean, newLock: Boolean, newAlias: String) {
        val cleanUrl = GhostKeyUtils.sanitizeRelayUrl(newUrl)
        val cleanAlias = GhostKeyUtils.sanitizeAlias(newAlias)
        val current = _uiState.value
        val effectiveTor = newTor || torCoordinator.requiresTor(false, cleanUrl, current.backupRelayUrl)

        var effectiveLock = newLock
        if (newLock && !lockManager.hasAppPin && !lockManager.hasDeviceKeyguard()) {
            toast("Set an App PIN below or configure a screen lock in Android settings", Toast.LENGTH_LONG)
            effectiveLock = false
        }

        val needsReconnect = torCoordinator.isNetworkConfigChanged(cleanUrl, effectiveTor, current.backupRelayUrl, current.splitRoutingEnabled) ||
            ((cleanUrl.isNotBlank() || current.backupRelayUrl.isNotBlank()) && current.relayStatus != RelayStatus.CONNECTED)

        if (newKeepAlive != current.keepAlive) {
            if (newKeepAlive) TorForegroundService.start(appContext) else TorForegroundService.stop(appContext)
        }

        _uiState.update {
            it.copy(
                relayServerUrl = cleanUrl,
                activeRelayUrl = cleanUrl.ifBlank { current.backupRelayUrl },
                useTorSocks = effectiveTor,
                keepAlive = newKeepAlive,
                ephemeralMode = newEphemeral,
                lockEnabled = effectiveLock,
                userAlias = cleanAlias,
                persistScheduledMessages = if (newEphemeral) false else it.persistScheduledMessages
            )
        }

        identityRepo.saveNetworkConfigPrefs(cleanUrl, cleanAlias, effectiveTor, newKeepAlive, newEphemeral, effectiveLock)
        identityRepo.saveBackupRelayPref(current.backupRelayUrl, newEphemeral)
        if (newEphemeral && !current.ephemeralMode) {
            identityRepo.savePersistScheduledMessages(false)
            identityRepo.saveAvatarPrivacy(_uiState.value.avatarPrivacy, ephemeralMode = true)
            identityRepo.saveChatFolders(emptyList(), ephemeralMode = true)
            identityRepo.saveQuickReactions(emptyList(), ephemeralMode = true)
            identityRepo.saveSavedMessagesEnabled(false, ephemeralMode = true)
            viewModelScope.launch { identityRepo.wipeStorageOnly() }
        } else if (!newEphemeral) {
            if (!effectiveLock) {
                identityRepo.configureVaultLock(lockEnabled = false)
            } else if (!current.lockEnabled || current.ephemeralMode) {
                val enableDeviceAuth = (current.biometricUnlockEnabled || !lockManager.hasAppPin) &&
                    lockManager.hasDeviceKeyguard()
                val slotConfigured = identityRepo.configureVaultLock(
                    lockEnabled = true,
                    enableDeviceAuth = enableDeviceAuth
                )
                if (!slotConfigured) {
                    effectiveLock = false
                    _uiState.update { it.copy(lockEnabled = false) }
                    identityRepo.saveNetworkConfigPrefs(cleanUrl, cleanAlias, effectiveTor, newKeepAlive, newEphemeral, false)
                    toast("Re-enter your App PIN or unlock with device credentials to re-enable vault lock.", Toast.LENGTH_LONG)
                }
            }
            persistCurrentStateSync()
        }

        if (needsReconnect) {
            torCoordinator.applyNetworkConfig()
            torCoordinator.ensureTorEngineRunning()
            current.myPgpKeys?.let {
                torCoordinator.connectOrAwaitTor(it, current.groups, current.offlineBleMeshEnabled, current.offlineWifiDirectEnabled)
            }
        }
    }

    fun onAutoSaveSettings(newUrl: String, newAlias: String) {
        val cleanAlias = GhostKeyUtils.sanitizeAlias(newAlias)
        val current = _uiState.value
        if (cleanAlias != current.userAlias) {
            _uiState.update { it.copy(userAlias = cleanAlias) }
            if (!current.ephemeralMode) {
                identityRepo.saveNetworkConfigPrefs(
                    current.relayServerUrl,
                    cleanAlias,
                    current.useTorSocks,
                    current.keepAlive,
                    false,
                    current.lockEnabled
                )
                persistIdentityAsync()
            }
        }

        val trimmedUrl = newUrl.trim()
        settingsReconnectJob?.cancel()

        if (trimmedUrl.isEmpty()) {
            settingsReconnectJob = viewModelScope.launch {
                delay(650L)
                val latest = _uiState.value
                val effectiveTor = latest.useTorSocks || torCoordinator.requiresTor(false, "", latest.backupRelayUrl)
                val changed = torCoordinator.isNetworkConfigChanged("", effectiveTor)
                _uiState.update {
                    it.copy(
                        relayServerUrl = "",
                        activeRelayUrl = latest.backupRelayUrl,
                        useTorSocks = effectiveTor
                    )
                }
                if (!latest.ephemeralMode) {
                    identityRepo.saveNetworkConfigPrefs("", latest.userAlias, effectiveTor, latest.keepAlive, false, latest.lockEnabled)
                    persistIdentityAsync()
                }
                if (changed) {
                    torCoordinator.applyNetworkConfig()
                    torCoordinator.ensureTorEngineRunning()
                    _uiState.value.myPgpKeys?.let { keys ->
                        torCoordinator.connectOrAwaitTor(keys, _uiState.value.groups, _uiState.value.offlineBleMeshEnabled, _uiState.value.offlineWifiDirectEnabled)
                    }
                }
            }
            return
        }

        val validatedUrl = com.ghostkey.app.net.RelayImportParser.parse(trimmedUrl)?.primaryUrl ?: return
        settingsReconnectJob = viewModelScope.launch {
            delay(650L)
            val latest = _uiState.value
            val effectiveTor = latest.useTorSocks || torCoordinator.requiresTor(false, validatedUrl, latest.backupRelayUrl)
            val shouldConnect = torCoordinator.isNetworkConfigChanged(validatedUrl, effectiveTor) ||
                latest.relayStatus != RelayStatus.CONNECTED
            _uiState.update {
                it.copy(
                    relayServerUrl = validatedUrl,
                    activeRelayUrl = validatedUrl.ifBlank { latest.backupRelayUrl },
                    useTorSocks = effectiveTor
                )
            }
            if (!latest.ephemeralMode) {
                identityRepo.saveNetworkConfigPrefs(validatedUrl, latest.userAlias, effectiveTor, latest.keepAlive, false, latest.lockEnabled)
                persistIdentityAsync()
            }
            if (shouldConnect) {
                torCoordinator.applyNetworkConfig()
                torCoordinator.ensureTorEngineRunning()
                _uiState.value.myPgpKeys?.let { keys ->
                    torCoordinator.connectOrAwaitTor(keys, _uiState.value.groups, _uiState.value.offlineBleMeshEnabled, _uiState.value.offlineWifiDirectEnabled)
                }
            }
        }
    }

    fun setShowMyQrDialog(show: Boolean) {
        if (show && _uiState.value.myPgpKeys == null) return toast("Generating PGP identity, please wait...", Toast.LENGTH_SHORT)
        _uiState.update { it.copy(showMyQrDialog = show) }
    }

    fun setShowPairContactDialog(show: Boolean) { _uiState.update { it.copy(showPairContactDialog = show) } }

    fun setBackupRelayUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        backupReconnectJob?.cancel()

        if (trimmed.isEmpty()) {
            backupReconnectJob = viewModelScope.launch {
                delay(650L)
                val latest = _uiState.value
                val effectiveTor = latest.useTorSocks || torCoordinator.requiresTor(false, latest.relayServerUrl, "")
                val changed = torCoordinator.isNetworkConfigChanged(
                    latest.relayServerUrl,
                    effectiveTor,
                    "",
                    latest.splitRoutingEnabled
                )
                _uiState.update {
                    it.copy(
                        backupRelayUrl = "",
                        activeRelayUrl = it.relayServerUrl,
                        useTorSocks = effectiveTor
                    )
                }
                identityRepo.saveBackupRelayPref("", latest.ephemeralMode)
                if (!latest.ephemeralMode) persistIdentityAsync()
                if (changed) {
                    torCoordinator.applyNetworkConfig()
                    torCoordinator.ensureTorEngineRunning()
                    _uiState.value.myPgpKeys?.let { keys ->
                        torCoordinator.connectOrAwaitTor(keys, _uiState.value.groups, _uiState.value.offlineBleMeshEnabled, _uiState.value.offlineWifiDirectEnabled)
                    }
                }
            }
            return
        }

        val validatedBackup = com.ghostkey.app.net.RelayImportParser.parse(trimmed)?.primaryUrl ?: return
        if (validatedBackup == _uiState.value.relayServerUrl) return
        backupReconnectJob = viewModelScope.launch {
            delay(650L)
            val latest = _uiState.value
            if (validatedBackup == latest.relayServerUrl) return@launch
            val effectiveTor = latest.useTorSocks || torCoordinator.requiresTor(false, latest.relayServerUrl, validatedBackup)
            val changed = torCoordinator.isNetworkConfigChanged(
                latest.relayServerUrl,
                effectiveTor,
                validatedBackup,
                latest.splitRoutingEnabled
            )
            _uiState.update {
                it.copy(
                    backupRelayUrl = validatedBackup,
                    activeRelayUrl = it.relayServerUrl.ifBlank { validatedBackup },
                    useTorSocks = effectiveTor
                )
            }
            identityRepo.saveBackupRelayPref(validatedBackup, latest.ephemeralMode)
            if (!latest.ephemeralMode) persistIdentityAsync()
            if (changed) {
                torCoordinator.applyNetworkConfig()
                torCoordinator.ensureTorEngineRunning()
                _uiState.value.myPgpKeys?.let { keys ->
                    torCoordinator.connectOrAwaitTor(keys, _uiState.value.groups, _uiState.value.offlineBleMeshEnabled, _uiState.value.offlineWifiDirectEnabled)
                }
            }
        }
    }

    fun reconnectRelayNow() {
        torCoordinator.applyNetworkConfig()
        torCoordinator.ensureTorEngineRunning()
        torCoordinator.ensureConnectedOnResume()
    }

    fun setSplitRoutingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(splitRoutingEnabled = enabled) }
        identityRepo.saveSplitRoutingEnabled(enabled)
        torCoordinator.applyNetworkConfig()
    }

    fun setE2eeReceiptsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(e2eeReceiptsEnabled = enabled) }
        identityRepo.saveE2eeReceiptsEnabled(enabled)
    }

    fun refreshRelayInfo() {
        val st = _uiState.value
        if (st.relayServerUrl.isBlank() && st.backupRelayUrl.isBlank()) {
            _uiState.update { it.copy(relayInfo = null, relayInfoLoading = false) }
            return
        }
        _uiState.update { it.copy(relayInfoLoading = true) }
        viewModelScope.launch {
            val res = torClient.fetchRelayInfo()
            _uiState.update { cur ->
                cur.copy(
                    relayInfo = res.getOrNull() ?: cur.relayInfo,
                    relayInfoLoading = false,
                    activeRelayUrl = torClient.activeRelayUrl.ifBlank {
                        cur.relayServerUrl.ifBlank { cur.backupRelayUrl }
                    }
                )
            }
        }
    }

    fun setAllowContactRequests(allowed: Boolean) {
        _uiState.update { it.copy(allowContactRequests = allowed) }
        identityRepo.saveAllowContactRequests(allowed)
    }

    fun setScrambleKeypad(enabled: Boolean) {
        _uiState.update { it.copy(scrambleKeypad = enabled) }
        identityRepo.saveScrambleKeypad(enabled)
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        _uiState.update { it.copy(biometricUnlockEnabled = enabled) }
        identityRepo.saveBiometricUnlockEnabled(enabled)
        val st = _uiState.value
        if (!st.ephemeralMode && st.lockEnabled) {
            identityRepo.configureVaultLock(
                lockEnabled = true,
                enableDeviceAuth = enabled && lockManager.hasDeviceKeyguard()
            )
            persistIdentityAsync()
        }
    }

    fun setAllowUnverifiedMessages(allowed: Boolean) {
        val st = _uiState.value
        _uiState.update { it.copy(allowUnverifiedMessages = allowed) }
        identityRepo.saveAllowUnverifiedMessages(allowed)
        val policy = if (allowed) "allow" else "deny"
        st.contactRequests.forEach { request -> sendContactPolicy(request, policy) }
    }

    private fun handleIncomingContactRequest(req: ContactRequest) {
        val st = _uiState.value
        if (!st.allowContactRequests) {
            // Silently ignore unsolicited contact requests when disabled to avoid leaking online presence.
            return
        }
        val existing = st.contacts.find { it.dropId == req.dropId }
        if (existing != null) {
            if (!existing.fingerprint.equals(req.fingerprint, ignoreCase = true)) {
                // Reject conflicting key-change claims inside unauthenticated contact_request
                // envelopes so third parties cannot spoof key-change warnings and strip verification.
                return
            } else {
                if (existing.outgoingRequestPending) {
                    _uiState.update { cur ->
                        val curContact = cur.contacts.find { it.dropId == req.dropId } ?: return@update cur
                        val accepted = curContact.copy(
                            outgoingRequestPending = false,
                            remoteAllowsUnverifiedMessages = false
                        )
                        cur.copy(
                            contacts = cur.contacts.map { if (it.dropId == req.dropId) accepted else it },
                            activeChatContact = cur.activeChatContact
                                ?.takeIf { it.dropId == req.dropId }
                                ?.let { accepted }
                                ?: cur.activeChatContact
                        )
                    }
                    persistIdentityAsync()
                }
                sendContactPolicy(req, "accepted")
            }
            return
        }
        _uiState.update { cur ->
            cur.copy(contactRequests = cur.contactRequests.filterNot { it.dropId == req.dropId } + req)
        }
        sendContactPolicy(req, if (st.allowUnverifiedMessages) "allow" else "deny")
        if (isForeground) {
            toast("New contact request from ${req.alias}", Toast.LENGTH_SHORT)
        } else {
            PushNotificationManager.postMessageNotification(appContext)
        }
    }

    fun acceptContactRequest(
        dropId: String,
        aliasOverride: String? = null,
        isVerifiedOverride: Boolean = false
    ) {
        val st = _uiState.value
        val req = st.contactRequests.find { it.dropId == dropId } ?: return
        sendContactPolicy(req, "accepted")
        _uiState.update { it.copy(contactRequests = it.contactRequests.filterNot { r -> r.dropId == dropId }) }
        val contact = Contact(
            id = req.dropId,
            alias = aliasOverride?.trim()?.takeIf { it.isNotEmpty() } ?: req.alias,
            dropId = req.dropId,
            publicKeyArmored = req.publicKeyArmored,
            fingerprint = req.fingerprint,
            isVerified = isVerifiedOverride,
            avatarBase64 = req.avatarBase64,
            avatarHash = req.avatarHash,
            outgoingRequestPending = false,
            remoteAllowsUnverifiedMessages = false
        )
        addOrOpenContact(contact)
        _uiState.update { cur ->
            val currentContact = cur.contacts.find { it.dropId == dropId } ?: return@update cur
            val cleared = currentContact.copy(
                outgoingRequestPending = false,
                remoteAllowsUnverifiedMessages = false,
                isVerified = currentContact.isVerified || isVerifiedOverride
            )
            cur.copy(
                contacts = cur.contacts.map { if (it.dropId == dropId) cleared else it },
                activeChatContact = cur.activeChatContact?.takeIf { it.dropId == dropId }?.let { cleared }
                    ?: cur.activeChatContact
            )
        }
        persistIdentityAsync()
    }

    fun declineContactRequest(dropId: String) {
        val st = _uiState.value
        val req = st.contactRequests.find { it.dropId == dropId }
        req?.let { sendContactPolicy(it, "deny") }
        messagingService.clearChatMessages(dropId)
        _uiState.update { current ->
            val decliningActiveRequest = current.activeChatIsRequest &&
                current.activeChatContact?.dropId == dropId
            current.copy(
                contactRequests = current.contactRequests.filterNot { it.dropId == dropId },
                activeChatContact = if (decliningActiveRequest) null else current.activeChatContact,
                activeChatGroup = if (decliningActiveRequest) null else current.activeChatGroup,
                activeChatIsRequest = if (decliningActiveRequest) false else current.activeChatIsRequest,
                navScreen = if (decliningActiveRequest) AppNavScreen.CHATS_LIST else current.navScreen
            )
        }
    }

    fun sendContactRequestTo(contact: Contact) {
        val st = _uiState.value
        val myKeys = st.myPgpKeys ?: return
        val existing = st.contacts.find { it.dropId == contact.dropId }
        val requestContact = (existing ?: contact).copy(
            outgoingRequestPending = existing?.outgoingRequestPending ?: true,
            remoteAllowsUnverifiedMessages = existing?.takeIf { it.outgoingRequestPending }
                ?.remoteAllowsUnverifiedMessages ?: false
        )
        _uiState.update { cur -> cur.copy(contacts = vault.upsertContact(cur.contacts, requestContact)) }
        persistIdentityAsync()
        viewModelScope.launch {
            // Never leak profile photo to unverified outgoing contact requests
            messagingService.sendContactRequest(requestContact, myKeys, st.userAlias, null, null)
        }
    }

    fun openQuickPairDialog(tab: Int = 0) {
        _uiState.update { st ->
            st.copy(
                quickPairState = st.quickPairState.copy(
                    isOpen = true,
                    activeTab = tab,
                    error = null
                )
            )
        }
    }

    fun closeQuickPairDialog() {
        _uiState.update { st ->
            st.copy(quickPairState = QuickPairUiState())
        }
    }

    fun selectQuickPairTab(tab: Int) {
        _uiState.update { st ->
            st.copy(quickPairState = st.quickPairState.copy(activeTab = tab, error = null))
        }
    }

    fun generateRendezvousInvite() {
        val st = _uiState.value
        val myKeys = st.myPgpKeys ?: return toast("Keys not ready yet", Toast.LENGTH_SHORT)
        if (st.relayServerUrl.isBlank()) {
            _uiState.update { it.copy(quickPairState = it.quickPairState.copy(error = "Set your Relay URL in Settings first.")) }
            return
        }
        _uiState.update { it.copy(quickPairState = it.quickPairState.copy(isBusy = true, error = null)) }
        viewModelScope.launch {
            val result = runCatching {
                val code = RendezvousPairing.generateCode()
                val cardJson = InPersonPairing.encodeContactCard(
                    alias = st.userAlias.ifBlank { "Peer ${myKeys.fingerprint.take(6)}" },
                    dropId = myKeys.dropId,
                    fingerprint = myKeys.fingerprint,
                    publicKeyArmored = myKeys.publicKeyArmored
                )
                val sealed = RendezvousPairing.sealContactCard(code, cardJson)
                val expiresAt = torClient.createRendezvous(sealed.slotId, sealed.sealedBlob, 300).getOrThrow()
                Triple(code, sealed, expiresAt)
            }
            result.onSuccess { (code, _, expiresAt) ->
                _uiState.update { cur ->
                    cur.copy(
                        quickPairState = cur.quickPairState.copy(
                            isBusy = false,
                            error = null,
                            generatedCode = code,
                            generatedWebLink = RendezvousPairing.buildWebInviteLink(code),
                            generatedAppLink = RendezvousPairing.buildAppInviteLink(code),
                            expiresAtMs = expiresAt
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update { cur ->
                    cur.copy(
                        quickPairState = cur.quickPairState.copy(
                            isBusy = false,
                            error = err.message ?: "Failed to create invite link"
                        )
                    )
                }
            }
        }
    }

    fun redeemRendezvousInput(rawInput: String) {
        val st = _uiState.value
        val myKeys = st.myPgpKeys ?: return toast("Keys not ready yet", Toast.LENGTH_SHORT)
        if (st.relayServerUrl.isBlank()) {
            _uiState.update {
                it.copy(quickPairState = it.quickPairState.copy(isOpen = true, activeTab = 1, error = "Set your Relay URL in Settings first."))
            }
            return
        }
        _uiState.update {
            it.copy(quickPairState = it.quickPairState.copy(isOpen = true, activeTab = 1, isBusy = true, error = null))
        }
        viewModelScope.launch {
            val result = runCatching {
                val canonical = RendezvousPairing.extractCode(rawInput)
                val formatted = RendezvousPairing.formatCode(canonical)
                val slotV2 = RendezvousPairing.deriveSlotIdV2(canonical)
                val sealedBlob = torClient.claimRendezvous(slotV2).getOrElse { err ->
                    if ((err as? RelayHttpException)?.code == 404) {
                        torClient.claimRendezvous(RendezvousPairing.deriveSlotId(canonical)).getOrThrow()
                    } else {
                        throw err
                    }
                }
                val card = RendezvousPairing.openContactCard(canonical, sealedBlob)
                require(card.dropId != myKeys.dropId) { "Cannot pair with your own identity" }
                formatted to Contact(
                    id = card.dropId,
                    alias = card.alias,
                    dropId = card.dropId,
                    publicKeyArmored = card.publicKeyArmored,
                    fingerprint = card.fingerprint
                )
            }
            result.onSuccess { (formatted, contact) ->
                _uiState.update { cur ->
                    cur.copy(
                        quickPairState = cur.quickPairState.copy(
                            isOpen = true,
                            isBusy = false,
                            error = null,
                            previewCode = formatted,
                            previewContact = contact
                        )
                    )
                }
            }.onFailure { err ->
                val friendly = when ((err as? RelayHttpException)?.code) {
                    404 -> "Invite link/code not found, expired (5m), or already used."
                    else -> err.message ?: "Failed to redeem invite"
                }
                _uiState.update { cur ->
                    cur.copy(
                        quickPairState = cur.quickPairState.copy(
                            isOpen = true,
                            activeTab = 1,
                            isBusy = false,
                            error = friendly
                        )
                    )
                }
            }
        }
    }

    /**
     * Unified mutual pairing completion for both Quick Pair and In-Person QR Pairing:
     * - If the peer already sent us a Contact Request, accepts it directly (clearing `contactRequests`
     *   and sending `"accepted"` back while preserving `isVerified` and custom alias).
     * - Otherwise sends our Contact Request (setting `outgoingRequestPending` unless already connected)
     *   and opens the chat immediately.
     * @return `true` if connected immediately (pending request accepted or already connected).
     */
    fun pairVerifiedContact(contact: Contact): Boolean {
        val st = _uiState.value
        val pendingReq = st.contactRequests.find {
            it.dropId == contact.dropId && it.fingerprint.equals(contact.fingerprint, ignoreCase = true)
        }
        if (pendingReq != null) {
            acceptContactRequest(
                dropId = pendingReq.dropId,
                aliasOverride = contact.alias,
                isVerifiedOverride = contact.isVerified
            )
            return true
        }
        val alreadyAccepted = st.contacts.any {
            it.dropId == contact.dropId &&
                !it.outgoingRequestPending &&
                it.fingerprint.equals(contact.fingerprint, ignoreCase = true)
        }
        sendContactRequestTo(contact)
        addOrOpenContact(contact)
        return alreadyAccepted
    }

    fun confirmRendezvousPreview(accepted: Boolean, customAlias: String) {
        val preview = _uiState.value.quickPairState.previewContact
        _uiState.update { it.copy(quickPairState = QuickPairUiState()) }
        if (!accepted || preview == null) return
        val resolved = preview.copy(alias = customAlias.trim().ifBlank { preview.alias })
        val connectedImmediately = pairVerifiedContact(resolved)
        toast(
            if (connectedImmediately) "Connected with ${resolved.alias}"
            else "Pairing request sent to ${resolved.alias}",
            Toast.LENGTH_SHORT
        )
    }

    fun handleIncomingPairLink(uriString: String) {
        val st = _uiState.value
        if (st.isOnboarding || st.isLocked || st.myPgpKeys == null) {
            pendingPairUri = uriString
            return
        }
        redeemRendezvousInput(uriString)
    }

    private fun processPendingPairUriIfReady() {
        val pending = pendingPairUri ?: return
        val st = _uiState.value
        if (!st.isOnboarding && !st.isLocked && st.myPgpKeys != null) {
            pendingPairUri = null
            redeemRendezvousInput(pending)
        }
    }

    fun handleIncomingShare(payload: IncomingSharePayload) {
        if (!payload.hasContent) return
        val st = _uiState.value
        if (st.isOnboarding || st.isLocked || st.myPgpKeys == null) {
            deferredShare = payload
            return
        }
        _uiState.update { it.copy(pendingShare = payload, isSendingShare = false) }
    }

    private fun processPendingShareIfReady() {
        val pending = deferredShare ?: return
        val st = _uiState.value
        if (!st.isOnboarding && !st.isLocked && st.myPgpKeys != null) {
            deferredShare = null
            _uiState.update { it.copy(pendingShare = pending, isSendingShare = false) }
        }
    }

    fun dismissIncomingShare() {
        deferredShare = null
        _uiState.update { it.copy(pendingShare = null, isSendingShare = false) }
    }

    fun sendIncomingShare(
        selectedContactDropIds: Set<String>,
        selectedGroupIds: Set<String>,
        captionOrText: String,
        allowSave: Boolean
    ) {
        val st = _uiState.value
        val payload = st.pendingShare ?: return
        val keys = st.myPgpKeys ?: return
        val cleanCaption = captionOrText.trim()
        val chosenContacts = st.contacts.filter { contact ->
            contact.dropId in selectedContactDropIds &&
                contact.canSendDirectContent() &&
                (!contact.isSelfChat || st.savedMessagesEnabled)
        }
        val chosenGroups = st.groups.filter { it.id in selectedGroupIds }
        val targets = chosenContacts.map { ChatTarget.Direct(it) to it.dropId } +
            chosenGroups.map { ChatTarget.Group(it) to it.id }
        if (targets.isEmpty()) return

        val alias = st.userAlias.ifBlank { keys.fingerprint.take(8) }
        val strings = if (st.language == AppLanguage.AR) ArStrings else EnStrings
        _uiState.update { it.copy(isSendingShare = true) }

        viewModelScope.launch {
            var succeededChats = 0
            var firstFailure: Throwable? = null
            for ((target, _) in targets) {
                var targetFailed = false
                for (uri in payload.mediaUris) {
                    val res = messagingService.sendMediaUri(target, uri, keys, alias, allowSave = allowSave)
                    if (res.isFailure) {
                        targetFailed = true
                        if (firstFailure == null) firstFailure = res.exceptionOrNull()
                    }
                }
                if (cleanCaption.isNotEmpty() && !targetFailed) {
                    val textRes = messagingService.sendText(target, cleanCaption, keys, alias, replyToId = null)
                    if (textRes.isFailure) {
                        targetFailed = true
                        if (firstFailure == null) firstFailure = textRes.exceptionOrNull()
                    }
                }
                if (!targetFailed) {
                    succeededChats++
                }
            }

            _uiState.update { it.copy(pendingShare = null, isSendingShare = false) }
            if (succeededChats > 0) {
                if (targets.size == 1) {
                    selectChat(targets.first().second)
                }
                toast(
                    "${strings.shareTargetSentNoticePrefix} $succeededChats ${strings.shareTargetChatsSuffix}",
                    Toast.LENGTH_SHORT
                )
            } else if (firstFailure != null) {
                toast(messagingService.formatFriendlySendError(firstFailure), Toast.LENGTH_LONG)
            }
        }
    }

    fun handleRelayImportLink(rawUri: String) {
        val st = _uiState.value
        if (st.isLocked) {
            pendingRelayUri = rawUri
            return
        }
        val parsed = RelayImportParser.parse(rawUri)
        if (parsed == null) {
            val strings = if (st.language == AppLanguage.AR) ArStrings else EnStrings
            toast(strings.importRelayInvalidError, Toast.LENGTH_LONG)
            return
        }
        // Defer outbound network probing on external ACTION_VIEW deep links until the user explicitly confirms or taps Test.
        openImportRelayDialog(parsed, autoProbe = false)
    }

    private fun processPendingRelayImportIfReady() {
        val pending = pendingRelayUri ?: return
        val st = _uiState.value
        if (!st.isLocked) {
            pendingRelayUri = null
            handleRelayImportLink(pending)
        }
    }

    fun openImportRelayDialog(initialConfig: ImportedRelayConfig? = null, autoProbe: Boolean = false) {
        relayProbeJob?.cancel()
        relayProbeJob = null
        _uiState.update {
            it.copy(
                showImportRelayDialog = true,
                pendingRelayImport = initialConfig,
                relayProbeState = RelayProbeState.Idle
            )
        }
        if (initialConfig != null && autoProbe) {
            probeRelay(initialConfig.primaryUrl)
        }
    }

    fun closeImportRelayDialog() {
        relayProbeJob?.cancel()
        relayProbeJob = null
        _uiState.update {
            it.copy(
                showImportRelayDialog = false,
                pendingRelayImport = null,
                relayProbeState = RelayProbeState.Idle
            )
        }
    }

    fun stageRelayImport(config: ImportedRelayConfig) {
        relayProbeJob?.cancel()
        relayProbeJob = null
        _uiState.update {
            it.copy(
                showImportRelayDialog = true,
                pendingRelayImport = config,
                relayProbeState = RelayProbeState.Idle
            )
        }
        probeRelay(config.primaryUrl)
    }

    fun clearStagedRelayImport() {
        relayProbeJob?.cancel()
        relayProbeJob = null
        _uiState.update {
            it.copy(
                pendingRelayImport = null,
                relayProbeState = RelayProbeState.Idle
            )
        }
    }

    fun probeRelay(url: String) {
        val cleanUrl = GhostKeyUtils.sanitizeRelayUrl(url)
        if (cleanUrl.isBlank()) {
            _uiState.update { it.copy(relayProbeState = RelayProbeState.Failed("Invalid relay URL")) }
            return
        }
        relayProbeJob?.cancel()
        _uiState.update { it.copy(relayProbeState = RelayProbeState.Probing) }
        relayProbeJob = viewModelScope.launch {
            val needTor = torCoordinator.requiresTor(_uiState.value.useTorSocks, cleanUrl)
            if (needTor && ArtiTorManager.isAvailable && _uiState.value.artiState !is ArtiTorState.Connected) {
                torCoordinator.ensureTorEngineRunning(forceTor = true)
                var waited = 0
                while (_uiState.value.artiState !is ArtiTorState.Connected &&
                    _uiState.value.artiState !is ArtiTorState.Error &&
                    waited < 75
                ) {
                    delay(1_000L)
                    waited++
                }
            }
            torCoordinator.applyNetworkConfig()
            torClient.probeRelayEndpoint(cleanUrl)
                .onSuccess { probe ->
                    val info = probe.relayInfo
                    _uiState.update {
                        it.copy(
                            relayProbeState = RelayProbeState.Success(
                                latencyMs = probe.latencyMs,
                                buildSha256 = info?.buildSha256.orEmpty(),
                                ramOnly = info?.ramOnly ?: false,
                                webUiEnabled = info?.webUiEnabled ?: false,
                                infoAvailable = info != null
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(relayProbeState = RelayProbeState.Failed(err.message ?: "Relay unreachable"))
                    }
                }
        }
    }

    fun confirmRelayImport(config: ImportedRelayConfig, setAsBackup: Boolean = false) {
        relayProbeJob?.cancel()
        relayProbeJob = null
        val current = _uiState.value
        val probeSuccess = current.relayProbeState as? RelayProbeState.Success

        if (setAsBackup) {
            val nextBackup = config.primaryUrl
            val effectiveTor = current.useTorSocks || config.isOnion ||
                torCoordinator.requiresTor(false, current.relayServerUrl, nextBackup)
            _uiState.update {
                it.copy(
                    backupRelayUrl = nextBackup,
                    activeRelayUrl = it.relayServerUrl.ifBlank { nextBackup },
                    useTorSocks = effectiveTor,
                    showImportRelayDialog = false,
                    pendingRelayImport = null,
                    relayProbeState = RelayProbeState.Idle
                )
            }
            if (!current.ephemeralMode && !current.isOnboarding) {
                identityRepo.saveNetworkConfigPrefs(
                    relayUrl = current.relayServerUrl,
                    alias = current.userAlias,
                    useTor = effectiveTor,
                    keepAlive = current.keepAlive,
                    ephemeralMode = false,
                    lockEnabled = current.lockEnabled
                )
                identityRepo.saveBackupRelayPref(nextBackup, ephemeralMode = false)
                persistIdentityAsync()
            }
            torCoordinator.applyNetworkConfig()
            torCoordinator.ensureTorEngineRunning()
            if (!current.isOnboarding) {
                _uiState.value.myPgpKeys?.let {
                    torCoordinator.connectOrAwaitTor(
                        it,
                        _uiState.value.groups,
                        _uiState.value.offlineBleMeshEnabled,
                        _uiState.value.offlineWifiDirectEnabled
                    )
                }
            }
            return
        }

        val nextPrimary = config.primaryUrl
        val candidateBackup = config.backupUrl ?: current.backupRelayUrl
        val nextBackup = if (candidateBackup == nextPrimary) "" else candidateBackup
        val effectiveTor = current.useTorSocks || config.isOnion ||
            torCoordinator.requiresTor(false, nextPrimary, nextBackup)
        val probedInfo = probeSuccess?.takeIf { it.infoAvailable }?.let {
            RelayInfo(
                protocol = 2,
                ramOnly = it.ramOnly,
                webUiEnabled = it.webUiEnabled,
                buildSha256 = it.buildSha256
            )
        }

        _uiState.update {
            it.copy(
                relayServerUrl = nextPrimary,
                backupRelayUrl = nextBackup,
                activeRelayUrl = nextPrimary,
                useTorSocks = effectiveTor,
                relayInfo = probedInfo ?: it.relayInfo,
                relayTestState = if (probeSuccess != null) RelayTestState.Success(probeSuccess.latencyMs) else it.relayTestState,
                showImportRelayDialog = false,
                pendingRelayImport = null,
                relayProbeState = RelayProbeState.Idle
            )
        }

        if (!current.ephemeralMode && !current.isOnboarding) {
            identityRepo.saveNetworkConfigPrefs(
                relayUrl = nextPrimary,
                alias = current.userAlias,
                useTor = effectiveTor,
                keepAlive = current.keepAlive,
                ephemeralMode = false,
                lockEnabled = current.lockEnabled
            )
            identityRepo.saveBackupRelayPref(nextBackup, ephemeralMode = false)
            persistIdentityAsync()
        }

        torCoordinator.applyNetworkConfig()
        torCoordinator.ensureTorEngineRunning()
        if (!current.isOnboarding) {
            _uiState.value.myPgpKeys?.let {
                torCoordinator.connectOrAwaitTor(
                    it,
                    _uiState.value.groups,
                    _uiState.value.offlineBleMeshEnabled,
                    _uiState.value.offlineWifiDirectEnabled
                )
            }
            refreshRelayInfo()
        }
    }

    fun setShowSecurityDiagnostics(show: Boolean) {
        val snap = transport.snapshot.value
        _uiState.update {
            it.copy(
                showSecurityDiagnostics = show,
                lanPeersCount = snap.lanPeerCount,
                blePeersCount = snap.bleMesh.connectedPeers,
                wifiDirectPeersCount = snap.wifiDirect.peers.size
            )
        }
        if (show) refreshRelayInfo()
    }

    fun copyToClipboard(label: String, value: String) {
        lockManager.copySensitiveWithAutoClear(label, value, viewModelScope)
        toast("$label copied! (auto-clears in 45s) 📋", Toast.LENGTH_SHORT)
    }

    fun scheduleMessageForActiveChat(text: String, replyToId: String?, scheduledAtMs: Long) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        val now = System.currentTimeMillis()
        if (scheduledAtMs <= now + 5_000L) {
            toast("Choose a future time", Toast.LENGTH_SHORT)
            return
        }
        val st = _uiState.value
        val activeGroup = st.activeChatGroup
        val activeContact = st.activeChatContact
        val chatId = activeGroup?.id ?: activeContact?.dropId ?: return
        val targetName = activeGroup?.name ?: activeContact?.alias ?: "Chat"
        if (st.scheduledMessages.size >= ScheduledMessageCodec.MAX_SCHEDULED_MESSAGES) {
            toast("Scheduled queue limit reached (${ScheduledMessageCodec.MAX_SCHEDULED_MESSAGES})", Toast.LENGTH_SHORT)
            return
        }
        val item = ScheduledMessage(
            id = WireFormat.randomHex16(),
            chatId = chatId,
            isGroup = activeGroup != null,
            targetName = targetName,
            text = cleanText,
            replyToId = replyToId,
            scheduledAtMs = scheduledAtMs,
            createdAtMs = now
        )
        _uiState.update { cur ->
            cur.copy(scheduledMessages = (cur.scheduledMessages + item).sortedBy { it.scheduledAtMs })
        }
        syncScheduledQueueToDisk()
    }

    fun cancelScheduledMessage(id: String) {
        _uiState.update { cur ->
            cur.copy(scheduledMessages = cur.scheduledMessages.filterNot { it.id == id })
        }
        syncScheduledQueueToDisk()
    }

    fun sendScheduledMessageNow(id: String) {
        val item = _uiState.value.scheduledMessages.firstOrNull { it.id == id } ?: return
        _uiState.update { cur ->
            cur.copy(scheduledMessages = cur.scheduledMessages.filterNot { it.id == id })
        }
        syncScheduledQueueToDisk()
        dispatchScheduledItem(item)
    }

    fun setPersistScheduledMessages(enabled: Boolean) {
        val effective = enabled && !_uiState.value.ephemeralMode
        _uiState.update { it.copy(persistScheduledMessages = effective) }
        identityRepo.savePersistScheduledMessages(effective)
        syncScheduledQueueToDisk()
    }

    private fun syncScheduledQueueToDisk() {
        val st = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            identityRepo.saveScheduledQueue(st.scheduledMessages, st.ephemeralMode, st.persistScheduledMessages)
        }
    }

    private fun dispatchScheduledItem(item: ScheduledMessage) {
        val st = _uiState.value
        val keys = st.myPgpKeys ?: return
        val target: ChatTarget = if (item.isGroup) {
            val group = st.groups.find { it.id == item.chatId } ?: return
            ChatTarget.Group(group)
        } else {
            val contact = st.contacts.find { it.dropId == item.chatId } ?: return
            ChatTarget.Direct(contact)
        }
        viewModelScope.launch {
            messagingService.sendText(target, item.text, keys, st.userAlias, item.replyToId)
                .onFailure { toast(messagingService.formatFriendlySendError(it), Toast.LENGTH_LONG) }
        }
    }

    private fun startScheduledMessagesDispatcher() {
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val st = _uiState.value
                if (st.isLocked || st.myPgpKeys == null || st.scheduledMessages.isEmpty()) continue
                val now = System.currentTimeMillis()
                val due = st.scheduledMessages.filter { it.scheduledAtMs <= now }
                if (due.isEmpty()) continue
                val dueIds = due.map { it.id }.toSet()
                _uiState.update { cur ->
                    cur.copy(scheduledMessages = cur.scheduledMessages.filterNot { it.id in dueIds })
                }
                syncScheduledQueueToDisk()
                due.forEach { dispatchScheduledItem(it) }
            }
        }
    }

    fun executePanicWipe() {
        shredCameraCacheDirectory(appContext)
        shredPdfCacheDirectory(appContext)
        com.ghostkey.app.ui.components.shredAvatarCacheDirectory(appContext)
        MediaExporter.purgeSharedExports(appContext)
        PushNotificationManager.clearMessageNotifications(appContext)
        messagingService.clearAllMessages(wipePersistedReplay = true)
        identityRepo.clearOutgoingSeqs()
        identityRepo.wipeScheduledQueue()
        transport.localLanMesh.setIdentityAuth(null, null)
        transport.bleMesh.updatePeerSecrets(emptyMap())
        transport.wipeAll()
        audioCoordinator.wipe()
        lockManager.clearClipboardAndSecrets()
        TorForegroundService.stop(appContext)
        pendingPairUri = null
        pendingRelayUri = null
        deferredShare = null
        relayProbeJob?.cancel()
        relayProbeJob = null
        lastReadByChat.value = emptyMap()
        _uiState.value = MainUiState()
    }

    private fun startDisappearingMessagesReaper() {
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                messagingService.reapExpiredMessages()
            }
        }
    }

    private fun toast(message: String, duration: Int) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(appContext, message, duration).show()
        } else {
            mainHandler.post { Toast.makeText(appContext, message, duration).show() }
        }
    }
}
