package com.ghostkey.app.ui.screens.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.AppLanguage
import com.ghostkey.app.AppThemeMode
import com.ghostkey.app.BuildConfig
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.data.AppFontScale
import com.ghostkey.app.data.AvatarPrivacyConfig
import com.ghostkey.app.data.Contact
import com.ghostkey.app.data.DEFAULT_QUICK_REACTIONS
import com.ghostkey.app.net.ArtiTorManager
import com.ghostkey.app.net.ArtiTorState
import com.ghostkey.app.net.RelayInfo
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.net.mesh.MeshPermissions
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.SettingsDivider
import com.ghostkey.app.ui.components.SettingsSectionCard
import com.ghostkey.app.ui.dialogs.ShareRelayQrDialog
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rtlSlideSign
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.statusColor
import com.ghostkey.app.ui.theme.statusLabel

internal enum class SettingsPage {
    HUB,
    NETWORK,
    PRIVACY,
    OFFLINE_MESH,
    CRYPTO_BACKUP,
    APPEARANCE
}

@Composable
fun SettingsScreen(
    initialRelayUrl: String,
    initialUseTorSocks: Boolean,
    initialKeepAlive: Boolean,
    initialEphemeralMode: Boolean,
    initialLockEnabled: Boolean,
    userAlias: String,
    myPgpKeys: PgpKeyPairArmored?,
    appPinConfigured: Boolean,
    duressPinConfigured: Boolean,
    offlineBleMeshEnabled: Boolean,
    offlineWifiDirectEnabled: Boolean,
    lanPeersCount: Int = 0,
    blePeersCount: Int = 0,
    wifiDirectPeersCount: Int = 0,
    allowContactRequests: Boolean = true,
    allowUnverifiedMessages: Boolean = false,
    scrambleKeypad: Boolean = false,
    biometricUnlockEnabled: Boolean = true,
    backupRelayUrl: String = "",
    splitRoutingEnabled: Boolean = false,
    e2eeReceiptsEnabled: Boolean = true,
    activeRelayUrl: String = "",
    relayInfo: RelayInfo? = null,
    relayInfoLoading: Boolean = false,
    language: AppLanguage,
    themeMode: AppThemeMode,
    relayStatus: RelayStatus,
    relayErrorDetail: String?,
    relayFailureCategory: String? = null,
    artiState: ArtiTorState = ArtiTorManager.state.value,
    persistScheduledMessages: Boolean = false,
    avatarPrivacy: AvatarPrivacyConfig = AvatarPrivacyConfig(),
    contacts: List<Contact> = emptyList(),
    fontScale: AppFontScale = AppFontScale.DEFAULT,
    useSystemFont: Boolean = false,
    quickReactions: List<String> = DEFAULT_QUICK_REACTIONS,
    savedMessagesEnabled: Boolean = false,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onFontScaleChange: (AppFontScale) -> Unit = {},
    onUseSystemFontChange: (Boolean) -> Unit = {},
    onUpdateQuickReactions: (List<String>) -> Unit = {},
    onResetQuickReactions: () -> Unit = {},
    onToggleSavedMessages: (Boolean) -> Unit = {},
    onToggleAllowContactRequests: (Boolean) -> Unit = {},
    onToggleAllowUnverifiedMessages: (Boolean) -> Unit = {},
    onToggleScrambleKeypad: (Boolean) -> Unit = {},
    onToggleBiometricUnlock: (Boolean) -> Unit = {},
    onTogglePersistScheduledMessages: (Boolean) -> Unit = {},
    onUpdateAvatarPrivacy: (AvatarPrivacyConfig) -> Unit = {},
    onBackupRelayUrlChange: (String) -> Unit = {},
    onToggleSplitRouting: (Boolean) -> Unit = {},
    onToggleE2eeReceipts: (Boolean) -> Unit = {},
    onRefreshRelayInfo: () -> Unit = {},
    onOpenImportRelay: () -> Unit = {},
    onOpenSecurityDiagnostics: () -> Unit = {},
    onReconnectNow: () -> Unit = {},
    onShowToast: (String, Boolean) -> Unit = { _, _ -> },
    onSaveSettings: (
        relayUrl: String,
        useTorSocks: Boolean,
        keepAlive: Boolean,
        ephemeralMode: Boolean,
        lockEnabled: Boolean,
        alias: String
    ) -> Unit,
    onAutoSave: (relayUrl: String, alias: String) -> Unit,
    onSetAppPin: (String?) -> Unit,
    onSetDuressPin: (String?) -> Unit,
    onCopyKey: () -> Unit,
    onCopyText: (String, String) -> Unit = { _, _ -> },
    onGenerateNewKey: () -> Unit,
    onExportBackup: (String) -> Result<String>,
    onImportBackup: (String, String) -> Result<Unit>,
    onToggleBleMesh: (Boolean) -> Unit,
    onToggleWifiDirect: (Boolean) -> Unit,
    onOpenOfflineShare: () -> Unit,
    onSubPageActiveChange: (Boolean) -> Unit = {},
    initialPageName: String? = null,
    initialShowBackupExportSheet: Boolean = false
) {
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val slideSign = rtlSlideSign()

    var activePage by rememberSaveable {
        mutableStateOf(
            initialPageName?.let { runCatching { SettingsPage.valueOf(it) }.getOrNull() }
                ?: SettingsPage.HUB
        )
    }

    LaunchedEffect(activePage) {
        onSubPageActiveChange(activePage != SettingsPage.HUB)
    }
    DisposableEffect(Unit) {
        onDispose { onSubPageActiveChange(false) }
    }
    BackHandler(enabled = activePage != SettingsPage.HUB) {
        activePage = SettingsPage.HUB
    }

    var relayUrl by remember { mutableStateOf(initialRelayUrl) }
    var useTorSocks by remember { mutableStateOf(initialUseTorSocks) }
    var keepAlive by remember { mutableStateOf(initialKeepAlive) }
    var ephemeralMode by remember { mutableStateOf(initialEphemeralMode) }
    var lockEnabled by remember { mutableStateOf(initialLockEnabled) }
    var alias by remember { mutableStateOf(userAlias) }
    var backupUrl by remember { mutableStateOf(backupRelayUrl) }

    var syncedInitialRelay by remember { mutableStateOf(initialRelayUrl) }
    LaunchedEffect(initialRelayUrl) {
        if (initialRelayUrl != syncedInitialRelay) {
            syncedInitialRelay = initialRelayUrl
            relayUrl = initialRelayUrl
        }
    }
    LaunchedEffect(backupRelayUrl) { backupUrl = backupRelayUrl }
    LaunchedEffect(userAlias) { alias = userAlias }
    LaunchedEffect(initialEphemeralMode) { ephemeralMode = initialEphemeralMode }
    LaunchedEffect(initialUseTorSocks) { useTorSocks = initialUseTorSocks }
    LaunchedEffect(initialKeepAlive) { keepAlive = initialKeepAlive }
    LaunchedEffect(initialLockEnabled) { lockEnabled = initialLockEnabled }

    var showAppPinSheet by remember { mutableStateOf(false) }
    var showDuressPinSheet by remember { mutableStateOf(false) }
    var showExportBackupSheet by remember { mutableStateOf(initialShowBackupExportSheet) }
    var showImportBackupSheet by remember { mutableStateOf(false) }
    var showStealthSheet by remember { mutableStateOf(false) }
    var showRelayTrustSheet by remember { mutableStateOf(false) }
    var showShareRelayQrSheet by remember { mutableStateOf(false) }
    var showGhostRelaySheet by remember { mutableStateOf(false) }
    var showAvatarPrivacySheet by remember { mutableStateOf(false) }
    var showQuickReactionsSheet by remember { mutableStateOf(false) }

    val ghostRelayLaunchIntent = remember(context) {
        context.packageManager.getLaunchIntentForPackage("com.ghostkey.relay")
            ?: context.packageManager.getLaunchIntentForPackage("com.ghostkey.relay.debug")
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            onToggleBleMesh(true)
        } else {
            onShowToast(strings.permissionRequiredNotice, true)
        }
    }

    val wifiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            onToggleWifiDirect(true)
        } else {
            onShowToast(strings.permissionRequiredNotice, true)
        }
    }

    fun commitSettings(showFeedback: Boolean) {
        val effectiveTor = useTorSocks || relayUrl.contains(".onion", ignoreCase = true)
        onSaveSettings(relayUrl, effectiveTor, keepAlive, ephemeralMode, lockEnabled, alias)
        if (showFeedback) {
            onShowToast(strings.settingsSavedNotice, false)
        }
    }

    AnimatedContent(
        targetState = activePage,
        transitionSpec = {
            when {
                initialState == SettingsPage.HUB && targetState != SettingsPage.HUB -> {
                    (slideInHorizontally(tween(240)) { slideSign * it } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(240)) { -slideSign * (it / 4) } + fadeOut(tween(160)))
                }
                initialState != SettingsPage.HUB && targetState == SettingsPage.HUB -> {
                    (slideInHorizontally(tween(240)) { -slideSign * (it / 4) } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(240)) { slideSign * it } + fadeOut(tween(160)))
                }
                else -> {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                }
            }
        },
        label = "SettingsPageTransition"
    ) { page ->
        when (page) {
            SettingsPage.HUB -> {
                SettingsHubPage(
                    relayUrl = relayUrl,
                    relayStatus = relayStatus,
                    useTorSocks = useTorSocks,
                    lockEnabled = lockEnabled,
                    appPinConfigured = appPinConfigured,
                    duressPinConfigured = duressPinConfigured,
                    ephemeralMode = ephemeralMode,
                    offlineBleMeshEnabled = offlineBleMeshEnabled,
                    offlineWifiDirectEnabled = offlineWifiDirectEnabled,
                    lanPeersCount = lanPeersCount,
                    blePeersCount = blePeersCount,
                    wifiDirectPeersCount = wifiDirectPeersCount,
                    myPgpKeys = myPgpKeys,
                    language = language,
                    themeMode = themeMode,
                    keepAlive = keepAlive,
                    onOpenSecurityDiagnostics = onOpenSecurityDiagnostics,
                    onOpenPage = { activePage = it }
                )
            }
            SettingsPage.NETWORK -> {
                NetworkSettingsPage(
                    relayUrl = relayUrl,
                    backupUrl = backupUrl,
                    activeRelayUrl = activeRelayUrl,
                    useTorSocks = useTorSocks,
                    splitRoutingEnabled = splitRoutingEnabled,
                    e2eeReceiptsEnabled = e2eeReceiptsEnabled,
                    ephemeralMode = ephemeralMode,
                    relayStatus = relayStatus,
                    relayFailureCategory = relayFailureCategory,
                    relayErrorDetail = relayErrorDetail,
                    artiState = artiState,
                    ghostRelayLaunchIntent = ghostRelayLaunchIntent,
                    onBack = { activePage = SettingsPage.HUB },
                    onRelayUrlChange = { clean ->
                        relayUrl = clean
                        if (clean.contains(".onion", ignoreCase = true)) useTorSocks = true
                        onAutoSave(clean, alias)
                    },
                    onBackupUrlChange = { clean ->
                        backupUrl = clean
                        if (clean.contains(".onion", ignoreCase = true)) useTorSocks = true
                        onBackupRelayUrlChange(clean)
                    },
                    onUseTorSocksChange = {
                        useTorSocks = it
                        commitSettings(showFeedback = false)
                    },
                    onToggleSplitRouting = onToggleSplitRouting,
                    onToggleE2eeReceipts = onToggleE2eeReceipts,
                    onOpenImportRelay = onOpenImportRelay,
                    onOpenRelayTrust = {
                        showRelayTrustSheet = true
                        onRefreshRelayInfo()
                    },
                    onOpenShareRelayQr = { showShareRelayQrSheet = true },
                    onOpenGhostRelay = {
                        if (ghostRelayLaunchIntent != null) {
                            val launched = runCatching {
                                ghostRelayLaunchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(ghostRelayLaunchIntent)
                            }.isSuccess
                            if (!launched) showGhostRelaySheet = true
                        } else {
                            showGhostRelaySheet = true
                        }
                    },
                    onReconnectNow = onReconnectNow,
                    onCopyDiagnostics = { diag -> onCopyText("GhostKey Diagnostics", diag) }
                )
            }
            SettingsPage.PRIVACY -> {
                PrivacySettingsPage(
                    lockEnabled = lockEnabled,
                    biometricUnlockEnabled = biometricUnlockEnabled,
                    scrambleKeypad = scrambleKeypad,
                    appPinConfigured = appPinConfigured,
                    duressPinConfigured = duressPinConfigured,
                    allowContactRequests = allowContactRequests,
                    allowUnverifiedMessages = allowUnverifiedMessages,
                    ephemeralMode = ephemeralMode,
                    persistScheduledMessages = persistScheduledMessages,
                    avatarPrivacy = avatarPrivacy,
                    onBack = { activePage = SettingsPage.HUB },
                    onLockEnabledChange = {
                        lockEnabled = it
                        commitSettings(showFeedback = false)
                    },
                    onToggleBiometricUnlock = onToggleBiometricUnlock,
                    onToggleScrambleKeypad = onToggleScrambleKeypad,
                    onToggleAllowContactRequests = onToggleAllowContactRequests,
                    onToggleAllowUnverifiedMessages = onToggleAllowUnverifiedMessages,
                    onEphemeralModeChange = {
                        ephemeralMode = it
                        commitSettings(showFeedback = false)
                    },
                    onTogglePersistScheduledMessages = onTogglePersistScheduledMessages,
                    onOpenAvatarPrivacy = { showAvatarPrivacySheet = true },
                    onOpenAppPin = { showAppPinSheet = true },
                    onOpenDuressPin = { showDuressPinSheet = true },
                    onOpenStealth = { showStealthSheet = true }
                )
            }
            SettingsPage.OFFLINE_MESH -> {
                OfflineMeshSettingsPage(
                    offlineBleMeshEnabled = offlineBleMeshEnabled,
                    offlineWifiDirectEnabled = offlineWifiDirectEnabled,
                    lanPeersCount = lanPeersCount,
                    blePeersCount = blePeersCount,
                    wifiDirectPeersCount = wifiDirectPeersCount,
                    onBack = { activePage = SettingsPage.HUB },
                    onRequestToggleBleMesh = { enable ->
                        if (!enable) {
                            onToggleBleMesh(false)
                        } else if (MeshPermissions.hasBlePermissions(context)) {
                            onToggleBleMesh(true)
                        } else {
                            blePermissionLauncher.launch(MeshPermissions.requiredBlePermissions().toTypedArray())
                        }
                    },
                    onRequestToggleWifiDirect = { enable ->
                        if (!enable) {
                            onToggleWifiDirect(false)
                        } else if (MeshPermissions.hasWifiDirectPermissions(context)) {
                            onToggleWifiDirect(true)
                        } else {
                            wifiPermissionLauncher.launch(MeshPermissions.requiredWifiDirectPermissions().toTypedArray())
                        }
                    },
                    onOpenOfflineShare = onOpenOfflineShare
                )
            }
            SettingsPage.CRYPTO_BACKUP -> {
                CryptoBackupSettingsPage(
                    myPgpKeys = myPgpKeys,
                    onBack = { activePage = SettingsPage.HUB },
                    onCopyKey = onCopyKey,
                    onCopyText = onCopyText,
                    onOpenExportBackup = { showExportBackupSheet = true },
                    onOpenImportBackup = { showImportBackupSheet = true },
                    onGenerateNewKey = onGenerateNewKey
                )
            }
            SettingsPage.APPEARANCE -> {
                AppearanceSettingsPage(
                    language = language,
                    themeMode = themeMode,
                    keepAlive = keepAlive,
                    fontScale = fontScale,
                    useSystemFont = useSystemFont,
                    quickReactions = quickReactions,
                    savedMessagesEnabled = savedMessagesEnabled,
                    onBack = { activePage = SettingsPage.HUB },
                    onLanguageChange = onLanguageChange,
                    onThemeModeChange = onThemeModeChange,
                    onKeepAliveChange = {
                        keepAlive = it
                        commitSettings(showFeedback = false)
                    },
                    onFontScaleChange = onFontScaleChange,
                    onUseSystemFontChange = onUseSystemFontChange,
                    onOpenQuickReactions = { showQuickReactionsSheet = true },
                    onToggleSavedMessages = onToggleSavedMessages
                )
            }
        }
    }

    if (showStealthSheet) {
        StealthSecuritySheet(onDismiss = { showStealthSheet = false })
    }

    if (showRelayTrustSheet) {
        RelayTrustDisclosureSheet(
            activeRelayUrl = activeRelayUrl.ifBlank { relayUrl },
            backupRelayUrl = backupRelayUrl,
            relayInfo = relayInfo,
            relayInfoLoading = relayInfoLoading,
            onRefresh = onRefreshRelayInfo,
            onDismiss = { showRelayTrustSheet = false }
        )
    }

    if (showAvatarPrivacySheet) {
        com.ghostkey.app.ui.screens.profile.AvatarPrivacySheet(
            currentConfig = avatarPrivacy,
            contacts = contacts,
            onSave = { updated ->
                onUpdateAvatarPrivacy(updated)
                onShowToast(strings.avatarPrivacySavedNotice, false)
            },
            onDismiss = { showAvatarPrivacySheet = false }
        )
    }

    if (showQuickReactionsSheet) {
        com.ghostkey.app.ui.screens.chats.QuickReactionsEditorSheet(
            currentReactions = quickReactions,
            onSave = { updated ->
                onUpdateQuickReactions(updated)
                onShowToast(strings.quickReactionsSavedNotice, false)
            },
            onReset = {
                onResetQuickReactions()
                onShowToast(strings.quickReactionsSavedNotice, false)
            },
            onDismiss = { showQuickReactionsSheet = false }
        )
    }

    if (showShareRelayQrSheet) {
        ShareRelayQrDialog(
            primaryUrl = relayUrl,
            backupUrl = backupUrl,
            onCopyText = onCopyText,
            onDismiss = { showShareRelayQrSheet = false }
        )
    }

    if (showGhostRelaySheet) {
        GhostRelayCompanionSheet(
            launchIntent = ghostRelayLaunchIntent,
            onLaunchCompanion = {
                val intent = ghostRelayLaunchIntent
                if (intent != null) {
                    runCatching {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                }
                showGhostRelaySheet = false
            },
            onOpenImportRelay = {
                showGhostRelaySheet = false
                onOpenImportRelay()
            },
            onDismiss = { showGhostRelaySheet = false }
        )
    }

    if (showAppPinSheet) {
        KeypadPinSetupSheet(
            title = strings.appPinTitle,
            isConfigured = appPinConfigured,
            onSavePin = { pin ->
                onSetAppPin(pin)
                showAppPinSheet = false
            },
            onDisablePin = {
                onSetAppPin(null)
                showAppPinSheet = false
            },
            onDismiss = { showAppPinSheet = false }
        )
    }

    if (showDuressPinSheet) {
        KeypadPinSetupSheet(
            title = strings.duressPinTitle,
            isConfigured = duressPinConfigured,
            isDestructive = true,
            onSavePin = { pin ->
                onSetDuressPin(pin)
                showDuressPinSheet = false
            },
            onDisablePin = {
                onSetDuressPin(null)
                showDuressPinSheet = false
            },
            onDismiss = { showDuressPinSheet = false }
        )
    }

    if (showExportBackupSheet) {
        BackupExportSheet(
            onExport = onExportBackup,
            onCopyText = onCopyText,
            onDismiss = { showExportBackupSheet = false }
        )
    }

    if (showImportBackupSheet) {
        BackupImportSheet(
            onImport = onImportBackup,
            onRestored = { onShowToast(strings.identityRestoredNotice, false) },
            onDismiss = { showImportBackupSheet = false }
        )
    }
}

@Composable
private fun SettingsHubPage(
    relayUrl: String,
    relayStatus: RelayStatus,
    useTorSocks: Boolean,
    lockEnabled: Boolean,
    appPinConfigured: Boolean,
    duressPinConfigured: Boolean,
    ephemeralMode: Boolean,
    offlineBleMeshEnabled: Boolean,
    offlineWifiDirectEnabled: Boolean,
    lanPeersCount: Int,
    blePeersCount: Int,
    wifiDirectPeersCount: Int,
    myPgpKeys: PgpKeyPairArmored?,
    language: AppLanguage,
    themeMode: AppThemeMode,
    keepAlive: Boolean,
    onOpenSecurityDiagnostics: () -> Unit,
    onOpenPage: (SettingsPage) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Dynamic concise summaries so users can see current state at a glance without opening every page
    val networkSummary = remember(relayUrl, useTorSocks, relayStatus, strings) {
        if (relayUrl.isBlank()) {
            strings.settingsSummaryNotConfigured
        } else {
            val cleanHost = relayUrl
                .replaceFirst(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://"), "")
                .substringBefore("/")
            val shortHost = if (cleanHost.length > 22) {
                if (cleanHost.endsWith(".onion", ignoreCase = true)) {
                    "${cleanHost.take(10)}…onion"
                } else {
                    "${cleanHost.take(10)}…${cleanHost.takeLast(6)}"
                }
            } else {
                cleanHost
            }
            if (useTorSocks || relayUrl.contains(".onion", ignoreCase = true)) {
                "Tor · $shortHost"
            } else {
                shortHost
            }
        }
    }

    val privacySummary = remember(lockEnabled, appPinConfigured, duressPinConfigured, ephemeralMode, strings) {
        buildList {
            if (appPinConfigured) add(strings.settingsSummaryPinSet)
            if (lockEnabled) add(strings.settingsSummaryProtected)
            if (duressPinConfigured) add("Duress")
            if (ephemeralMode) add(strings.settingsSummaryRamOnly)
        }.ifEmpty { listOf(strings.flagSecureActiveValue) }.joinToString(" · ")
    }

    val isRtl = GhostTheme.isRtl
    val meshSummary = remember(
        offlineBleMeshEnabled,
        offlineWifiDirectEnabled,
        lanPeersCount,
        blePeersCount,
        wifiDirectPeersCount,
        isRtl,
        strings
    ) {
        val totalPeers = lanPeersCount + blePeersCount + wifiDirectPeersCount
        val activeLabels = buildList {
            add("LAN")
            if (offlineBleMeshEnabled) add("BLE")
            if (offlineWifiDirectEnabled) add("Wi-Fi P2P")
        }
        val base = activeLabels.joinToString(" · ")
        if (totalPeers > 0) {
            if (isRtl) {
                "\u2066$base\u2069 · $totalPeers ${strings.meshPeersShort}"
            } else {
                val unit = if (totalPeers == 1) "peer" else strings.meshPeersShort
                "$base · $totalPeers $unit"
            }
        } else {
            base
        }
    }

    val cryptoSummary = remember(myPgpKeys, strings) {
        val fp = myPgpKeys?.fingerprint
        if (!fp.isNullOrBlank()) {
            val clean = fp.replace(Regex("\\s+"), "").uppercase()
            val preview = clean.take(8).chunked(4).joinToString(" ")
            "Ed25519 · $preview"
        } else {
            strings.openPgpProtocolTag
        }
    }

    val appearanceSummary = remember(language, themeMode, strings) {
        val langLabel = if (language == AppLanguage.AR) "العربية" else "English"
        val themeLabel = when (themeMode) {
            AppThemeMode.LIGHT -> strings.themeLight
            AppThemeMode.DARK -> strings.themeDark
            AppThemeMode.SYSTEM -> strings.themeSystem
        }
        "$langLabel · $themeLabel"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .padding(bottom = navBottomPad + 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.settingsTitle,
                color = palette.textPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.surfaceVariant
            ) {
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Live Tor & Security Health Summary Banner
        val statusColor = relayStatus.statusColor(palette)
        val bannerBorder = if (palette.isDark) {
            palette.divider.copy(alpha = 0.7f)
        } else {
            palette.textSecondary.copy(alpha = 0.24f)
        }
        Surface(
            onClick = {
                haptics.tap()
                onOpenSecurityDiagnostics()
            },
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, bannerBorder, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Public, contentDescription = null, tint = statusColor, modifier = Modifier.size(21.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = relayStatus.statusLabel(strings),
                        color = statusColor,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = relayUrl.ifBlank { strings.securityHealthTitle },
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            textDirection = if (relayUrl.isNotBlank()) TextDirection.Ltr else TextDirection.Content
                        )
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textTertiary
                )
            }
        }

        // Group 1: General & Privacy (most frequently accessed preferences first)
        SettingsSectionCard(title = strings.settingsCategoryCore) {
            SettingsHubCategoryRow(
                icon = ExtraIcons.Tune,
                iconTint = palette.textPrimary,
                iconBg = palette.surfaceVariant,
                title = strings.settingsAppearanceBgTitle,
                subtitle = appearanceSummary,
                onClick = { onOpenPage(SettingsPage.APPEARANCE) }
            )
            SettingsDivider()
            SettingsHubCategoryRow(
                icon = Icons.Default.Lock,
                iconTint = palette.connected,
                iconBg = palette.connected.copy(alpha = 0.13f),
                title = strings.privacySection,
                subtitle = privacySummary,
                onClick = { onOpenPage(SettingsPage.PRIVACY) }
            )
        }

        // Group 2: Network & Keys
        SettingsSectionCard(title = strings.settingsCategoryPreferences) {
            SettingsHubCategoryRow(
                icon = AppIcons.Public,
                iconTint = statusColor,
                iconBg = statusColor.copy(alpha = 0.13f),
                title = strings.networkSection,
                subtitle = networkSummary,
                subtitleLtr = relayUrl.isNotBlank(),
                onClick = { onOpenPage(SettingsPage.NETWORK) }
            )
            SettingsDivider()
            SettingsHubCategoryRow(
                icon = AppIcons.Wifi,
                iconTint = palette.accent,
                iconBg = palette.accentSoft,
                title = strings.offlineMeshSection,
                subtitle = meshSummary,
                onClick = { onOpenPage(SettingsPage.OFFLINE_MESH) }
            )
            SettingsDivider()
            SettingsHubCategoryRow(
                icon = AppIcons.Key,
                iconTint = palette.accent,
                iconBg = palette.accentSoft,
                title = strings.cryptoBackupSection,
                subtitle = cryptoSummary,
                subtitleLtr = !myPgpKeys?.fingerprint.isNullOrBlank(),
                onClick = { onOpenPage(SettingsPage.CRYPTO_BACKUP) }
            )
        }
    }
}

@Composable
private fun SettingsHubCategoryRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    subtitleLtr: Boolean = false,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = {
                haptics.tap()
                onClick()
            })
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    textDirection = if (subtitleLtr) TextDirection.Ltr else TextDirection.Content
                )
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textTertiary
        )
    }
}
