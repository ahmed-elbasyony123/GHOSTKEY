package com.ghostkey.app.ui.screens.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.AppLanguage
import com.ghostkey.app.AppThemeMode
import com.ghostkey.app.BuildConfig
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.net.ArtiTorManager
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.net.mesh.MeshPermissions
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.*
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.statusColor
import com.ghostkey.app.ui.theme.statusLabel
import com.ghostkey.app.util.GhostKeyUtils
import java.util.Date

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
    language: AppLanguage,
    themeMode: AppThemeMode,
    relayStatus: RelayStatus,
    relayErrorDetail: String?,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onToggleAllowContactRequests: (Boolean) -> Unit = {},
    onToggleAllowUnverifiedMessages: (Boolean) -> Unit = {},
    onToggleScrambleKeypad: (Boolean) -> Unit = {},
    onToggleBiometricUnlock: (Boolean) -> Unit = {},
    onOpenSecurityDiagnostics: () -> Unit = {},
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
    onOpenOfflineShare: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()

    var relayUrl by remember { mutableStateOf(initialRelayUrl) }
    var useTorSocks by remember { mutableStateOf(initialUseTorSocks) }
    var keepAlive by remember { mutableStateOf(initialKeepAlive) }
    var ephemeralMode by remember { mutableStateOf(initialEphemeralMode) }
    var lockEnabled by remember { mutableStateOf(initialLockEnabled) }
    var alias by remember { mutableStateOf(userAlias) }

    var syncedInitialRelay by remember { mutableStateOf(initialRelayUrl) }
    LaunchedEffect(initialRelayUrl) {
        if (initialRelayUrl != syncedInitialRelay) {
            syncedInitialRelay = initialRelayUrl
            relayUrl = initialRelayUrl
        }
    }
    LaunchedEffect(userAlias) { alias = userAlias }
    LaunchedEffect(initialEphemeralMode) { ephemeralMode = initialEphemeralMode }
    LaunchedEffect(initialUseTorSocks) { useTorSocks = initialUseTorSocks }
    LaunchedEffect(initialKeepAlive) { keepAlive = initialKeepAlive }
    LaunchedEffect(initialLockEnabled) { lockEnabled = initialLockEnabled }

    var showAppPinSheet by remember { mutableStateOf(false) }
    var showDuressPinSheet by remember { mutableStateOf(false) }
    var showExportBackupSheet by remember { mutableStateOf(false) }
    var showImportBackupSheet by remember { mutableStateOf(false) }
    var showStealthSheet by remember { mutableStateOf(false) }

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

    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .padding(bottom = navBottomPad + 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = strings.settingsTitle,
            color = palette.textPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )

        // Live Tor & Security Health Summary Banner
        val statusColor = relayStatus.statusColor(palette)
        Surface(
            onClick = {
                haptics.tap()
                onOpenSecurityDiagnostics()
            },
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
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
                        style = androidx.compose.ui.text.TextStyle(
                            textDirection = if (relayUrl.isNotBlank()) androidx.compose.ui.text.style.TextDirection.Ltr else androidx.compose.ui.text.style.TextDirection.Content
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

        // Appearance & Language
        SettingsSectionCard(
            title = strings.appearanceSection
        ) {
            Text(strings.languageTitle, color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
            SegmentedPillToggle(
                options = listOf(AppLanguage.EN to "English", AppLanguage.AR to "العربية"),
                selected = language,
                onSelect = onLanguageChange
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(strings.themeTitle, color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
            SegmentedPillToggle(
                options = listOf(
                    AppThemeMode.LIGHT to strings.themeLight,
                    AppThemeMode.DARK to strings.themeDark,
                    AppThemeMode.SYSTEM to strings.themeSystem
                ),
                selected = themeMode,
                onSelect = onThemeModeChange
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Tor Network & Relay
        SettingsSectionCard(
            title = strings.networkSection
        ) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = relayUrl,
                onValueChange = {
                    relayUrl = it.trim()
                    if (relayUrl.contains(".onion", ignoreCase = true)) useTorSocks = true
                    onAutoSave(relayUrl, alias)
                },
                label = { Text(strings.relayUrlLabel, maxLines = 1) },
                placeholder = { Text(strings.relayUrlPlaceholder, color = palette.textTertiary) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    textDirection = TextDirection.Ltr
                ),
                trailingIcon = {
                    if (relayUrl.isNotEmpty()) {
                        IconButton(onClick = {
                            haptics.tick()
                            relayUrl = ""
                            onAutoSave("", alias)
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = strings.cancelBtn, tint = palette.textSecondary)
                        }
                    } else {
                        IconButton(onClick = {
                            val pasted = GhostKeyUtils.readClipboardText(context)?.trim().orEmpty()
                            if (pasted.isNotBlank()) {
                                haptics.confirm()
                                relayUrl = pasted
                                if (relayUrl.contains(".onion", ignoreCase = true)) useTorSocks = true
                                onAutoSave(relayUrl, alias)
                            }
                        }) {
                            Icon(AppIcons.ContentPaste, contentDescription = strings.pasteFromClipboardBtn, tint = palette.accent)
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))
            SettingsToggleRow(
                icon = AppIcons.Public,
                title = strings.routeViaTorTitle,
                subtitle = strings.routeViaTorSubtitle,
                checked = useTorSocks,
                onCheckedChange = {
                    useTorSocks = it
                    commitSettings(showFeedback = false)
                },
                iconTint = palette.accent
            )
            Spacer(modifier = Modifier.height(10.dp))
            PrimaryActionButton(
                text = strings.saveAndConnectBtn,
                onClick = { commitSettings(showFeedback = true) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    haptics.confirm()
                    val diag = buildDiagnosticsReport(relayUrl, relayStatus, relayErrorDetail, useTorSocks, ephemeralMode)
                    onCopyText("GhostKey Diagnostics", diag)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(AppIcons.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.copyDiagnosticsBtn, fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Background & Stealth
        SettingsSectionCard(
            title = strings.notificationsSection
        ) {
            SettingsToggleRow(
                icon = Icons.Default.Notifications,
                title = strings.keepTorAliveTitle,
                subtitle = strings.keepTorAliveSubtitle,
                checked = keepAlive,
                onCheckedChange = {
                    keepAlive = it
                    commitSettings(showFeedback = false)
                },
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsActionRow(
                icon = AppIcons.VisibilityOff,
                title = strings.lockScreenStealthTitle,
                subtitle = strings.lockScreenStealthSubtitle,
                onClick = { showStealthSheet = true },
                iconTint = palette.accent
            )
        }

        // Privacy & Lock
        SettingsSectionCard(
            title = strings.privacySection
        ) {
            SettingsToggleRow(
                icon = Icons.Default.Lock,
                title = strings.deviceLockTitle,
                subtitle = strings.deviceLockSubtitle,
                checked = lockEnabled,
                onCheckedChange = {
                    lockEnabled = it
                    commitSettings(showFeedback = false)
                },
                iconTint = palette.connected
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = AppIcons.Fingerprint,
                title = strings.biometricUnlockTitle,
                subtitle = strings.biometricUnlockSubtitle,
                checked = biometricUnlockEnabled,
                onCheckedChange = onToggleBiometricUnlock,
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = ExtraIcons.Tune,
                title = strings.scrambleKeypadTitle,
                subtitle = strings.scrambleKeypadSubtitle,
                checked = scrambleKeypad,
                onCheckedChange = onToggleScrambleKeypad,
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = AppIcons.Handshake,
                title = strings.allowContactRequestsTitle,
                subtitle = strings.allowContactRequestsSubtitle,
                checked = allowContactRequests,
                onCheckedChange = onToggleAllowContactRequests,
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Default.Warning,
                title = strings.allowUnverifiedMessagesTitle,
                subtitle = strings.allowUnverifiedMessagesSubtitle,
                checked = allowUnverifiedMessages,
                onCheckedChange = onToggleAllowUnverifiedMessages,
                iconTint = palette.error
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = AppIcons.Memory,
                title = strings.ephemeralToggleTitle,
                subtitle = strings.ephemeralToggleSubtitle,
                checked = ephemeralMode,
                onCheckedChange = {
                    ephemeralMode = it
                    commitSettings(showFeedback = false)
                }
            )
            SettingsDivider()
            SettingsActionRow(
                icon = Icons.Default.Lock,
                title = strings.appPinTitle,
                subtitle = if (appPinConfigured) strings.appPinActiveSubtitle else strings.appPinDisabledSubtitle,
                onClick = { showAppPinSheet = true },
                iconTint = if (appPinConfigured) palette.connected else palette.textPrimary
            )
            SettingsDivider()
            SettingsActionRow(
                icon = Icons.Default.Warning,
                title = strings.duressPinTitle,
                subtitle = if (duressPinConfigured) strings.duressPinActiveSubtitle else strings.duressPinDisabledSubtitle,
                onClick = { showDuressPinSheet = true },
                iconTint = palette.error
            )
        }

        // Cryptography & Backup
        SettingsSectionCard(
            title = strings.cryptoBackupSection
        ) {
            SettingsActionRow(
                icon = AppIcons.Key,
                title = strings.exportPublicKeyTitle,
                subtitle = strings.exportPublicKeySubtitle,
                onClick = onCopyKey
            )
            SettingsDivider()
            SettingsActionRow(
                icon = ExtraIcons.Upload,
                title = strings.exportBackupTitle,
                subtitle = strings.exportBackupSubtitle,
                onClick = { showExportBackupSheet = true },
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsActionRow(
                icon = ExtraIcons.Download,
                title = strings.importBackupTitle,
                subtitle = strings.importBackupSubtitle,
                onClick = { showImportBackupSheet = true }
            )
            SettingsDivider()
            SettingsActionRow(
                icon = Icons.Default.Refresh,
                title = strings.generateNewIdentityTitle,
                subtitle = strings.generateNewIdentitySubtitle,
                onClick = onGenerateNewKey,
                iconTint = palette.error,
                titleColor = palette.error
            )
        }

        // Offline Mesh (Opt-in with live transport pills & runtime permission checks)
        SettingsSectionCard(
            title = strings.offlineMeshSection
        ) {
            // Live 3-transport status pills so the user can immediately see what's active & nearby
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MeshStatusPill(
                    label = "LAN",
                    detail = if (lanPeersCount > 0) "$lanPeersCount ${strings.meshPeersShort}" else strings.meshAutoShort,
                    active = true,
                    modifier = Modifier.weight(1f)
                )
                MeshStatusPill(
                    label = "BLE",
                    detail = if (offlineBleMeshEnabled) "$blePeersCount ${strings.meshPeersShort}" else strings.meshOffShort,
                    active = offlineBleMeshEnabled,
                    modifier = Modifier.weight(1f)
                )
                MeshStatusPill(
                    label = "Wi-Fi P2P",
                    detail = if (offlineWifiDirectEnabled) "$wifiDirectPeersCount ${strings.meshPeersShort}" else strings.meshOffShort,
                    active = offlineWifiDirectEnabled,
                    modifier = Modifier.weight(1f)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(palette.surfaceVariant, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = strings.offlineMeshGuide,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }
            SettingsToggleRow(
                icon = ExtraIcons.Bluetooth,
                title = strings.bleMeshTitle,
                subtitle = strings.bleMeshSubtitle,
                checked = offlineBleMeshEnabled,
                onCheckedChange = { enable ->
                    if (!enable) {
                        onToggleBleMesh(false)
                    } else if (MeshPermissions.hasBlePermissions(context)) {
                        onToggleBleMesh(true)
                    } else {
                        blePermissionLauncher.launch(MeshPermissions.requiredBlePermissions().toTypedArray())
                    }
                },
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = AppIcons.Wifi,
                title = strings.wifiDirectTitle,
                subtitle = strings.wifiDirectSubtitle,
                checked = offlineWifiDirectEnabled,
                onCheckedChange = { enable ->
                    if (!enable) {
                        onToggleWifiDirect(false)
                    } else if (MeshPermissions.hasWifiDirectPermissions(context)) {
                        onToggleWifiDirect(true)
                    } else {
                        wifiPermissionLauncher.launch(MeshPermissions.requiredWifiDirectPermissions().toTypedArray())
                    }
                },
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsActionRow(
                icon = AppIcons.QrCode,
                title = strings.offlineShareTitle,
                subtitle = strings.offlineShareSubtitle,
                onClick = onOpenOfflineShare,
                iconTint = palette.connected
            )
        }
    }

    if (showStealthSheet) {
        StealthSecuritySheet(
            scrambleKeypad = scrambleKeypad,
            onToggleScrambleKeypad = onToggleScrambleKeypad,
            onDismiss = { showStealthSheet = false }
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
private fun StealthSecuritySheet(
    scrambleKeypad: Boolean,
    onToggleScrambleKeypad: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.lockScreenStealthTitle,
        subtitle = strings.lockScreenStealthSubtitle,
        headerIcon = AppIcons.VisibilityOff,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Shield, contentDescription = null, tint = palette.connected, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(strings.flagSecureStatusTitle, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(strings.flagSecureStatusSubtitle, color = palette.connected, fontSize = 12.sp)
                }
            }
            Text(
                text = strings.stealthSheetBody,
                color = palette.textSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun KeypadPinSetupSheet(
    title: String,
    isConfigured: Boolean,
    isDestructive: Boolean = false,
    onSavePin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    var pin by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var errorCount by remember { mutableIntStateOf(0) }
    var isSubmitted by remember { mutableStateOf(false) }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = if (firstPin == null) title else strings.pinConfirmTitle,
        subtitle = if (firstPin == null) strings.pinSubtitle else strings.pinConfirmSubtitle,
        headerIcon = Icons.Default.Lock,
        headerIconTint = if (isDestructive) palette.error else palette.accent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OwlyMascot(
                mood = OwlyMood.SHY_PIN,
                hideEyes = pin.isNotEmpty(),
                hopTrigger = firstPin != null,
                errorTrigger = errorCount,
                size = 74.dp
            )
            Spacer(modifier = Modifier.height(10.dp))
            PinCodeBoxes(pinLength = 6, enteredLength = pin.length, isError = isError, errorKey = errorCount)
            if (isError) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(strings.pinMismatchError, color = palette.error, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(modifier = Modifier.height(16.dp))
            InAppNumericKeypad(
                keySize = 60.dp,
                onDigit = { d ->
                    if (!isSubmitted && pin.length < 6) {
                        isError = false
                        val next = pin + d
                        pin = next
                        if (next.length == 6) {
                            val first = firstPin
                            if (first == null) {
                                haptics.confirm()
                                firstPin = next
                                pin = ""
                            } else if (first == next) {
                                haptics.confirm()
                                isSubmitted = true
                                onSavePin(next)
                            } else {
                                haptics.reject()
                                isError = true
                                errorCount++
                                firstPin = null
                                pin = ""
                            }
                        }
                    }
                },
                onBackspace = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                onClear = { pin = ""; isError = false }
            )
            if (isConfigured) {
                Spacer(modifier = Modifier.height(10.dp))
                TextButton(onClick = {
                    haptics.heavy()
                    onDisablePin()
                }) {
                    Text(strings.disableBtn, color = palette.error, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun BackupExportSheet(
    onExport: (String) -> Result<String>,
    onCopyText: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    var passphrase by remember { mutableStateOf("") }
    var exportedJson by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.exportBackupTitle,
        subtitle = strings.exportBackupSubtitle,
        headerIcon = ExtraIcons.Upload,
        headerIconTint = palette.accent
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (exportedJson == null) {
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it; error = null },
                    label = { Text(strings.backupPassphraseLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) Text(error!!, color = palette.error, fontSize = 12.sp)
                PrimaryActionButton(
                    text = strings.encryptBtn,
                    onClick = {
                        if (passphrase.length < 6) {
                            haptics.reject()
                            error = strings.backupPassphraseMinError
                        } else {
                            onExport(passphrase)
                                .onSuccess {
                                    haptics.confirm()
                                    exportedJson = it
                                }
                                .onFailure {
                                    haptics.reject()
                                    error = it.message ?: strings.connectionFailedPrefix
                                }
                        }
                    }
                )
            } else {
                Text(
                    text = exportedJson!!.take(220) + "...",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .padding(12.dp)
                )
                PrimaryActionButton(
                    text = strings.copyBtn,
                    onClick = {
                        haptics.confirm()
                        onCopyText("GhostKey Encrypted Backup", exportedJson!!)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun BackupImportSheet(
    onImport: (String, String) -> Result<Unit>,
    onRestored: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()
    var backupJson by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.importBackupTitle,
        subtitle = strings.importBackupSubtitle,
        headerIcon = ExtraIcons.Download,
        headerIconTint = palette.accent
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = backupJson,
                onValueChange = { backupJson = it; error = null },
                label = { Text(strings.encryptedBackupJsonLabel) },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                textStyle = LocalTextStyle.current.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    textDirection = TextDirection.Ltr
                ),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    haptics.tap()
                    GhostKeyUtils.readClipboardText(context)?.let { backupJson = it }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(AppIcons.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.pasteBackupBtn)
            }
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it; error = null },
                label = { Text(strings.backupPassphraseLabel) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (error != null) Text(error!!, color = palette.error, fontSize = 12.sp)
            PrimaryActionButton(
                text = strings.restoreBtn,
                enabled = backupJson.isNotBlank() && passphrase.isNotBlank(),
                onClick = {
                    onImport(backupJson, passphrase)
                        .onSuccess {
                            haptics.confirm()
                            onRestored()
                            onDismiss()
                        }
                        .onFailure {
                            haptics.reject()
                            error = it.message ?: strings.connectionFailedPrefix
                        }
                }
            )
        }
    }
}

@Composable
private fun MeshStatusPill(
    label: String,
    detail: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val dotColor = if (active) palette.connected else palette.textTertiary
    val bgColor = if (active) palette.connected.copy(alpha = 0.10f) else palette.surfaceVariant
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = 0.75.dp,
                color = if (active) palette.connected.copy(alpha = 0.35f) else palette.divider,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        Text(
            text = detail,
            color = if (active) palette.connected else palette.textTertiary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun buildDiagnosticsReport(
    relayUrl: String,
    relayStatus: RelayStatus,
    relayErrorDetail: String?,
    useTorSocks: Boolean,
    ephemeralMode: Boolean
): String = """
    --- GHOSTKEY DIAGNOSTICS ---
    App Version: ${BuildConfig.VERSION_NAME}
    Relay URL: '$relayUrl'
    Relay Status: $relayStatus
    Relay Error: ${relayErrorDetail ?: "none"}
    Use Tor SOCKS: $useTorSocks
    Ephemeral RAM-Only Mode: $ephemeralMode
    Arti Native Loaded: ${ArtiTorManager.isAvailable}
    Arti State: ${ArtiTorManager.state.value}
    Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})
    ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}
    Time: ${Date()}
    ----------------------------
""".trimIndent()
