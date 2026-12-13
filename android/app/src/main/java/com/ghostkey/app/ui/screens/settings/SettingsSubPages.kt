package com.ghostkey.app.ui.screens.settings

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.AppLanguage
import com.ghostkey.app.AppThemeMode
import com.ghostkey.app.BuildConfig
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.net.ArtiTorManager
import com.ghostkey.app.net.RelayImportParser
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.*
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils
import java.util.Date

@Composable
internal fun SettingsSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        // Sub-page top bar with RTL-safe back navigation
        Surface(
            color = palette.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onBack()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backBtn,
                            tint = palette.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = title,
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = palette.divider.copy(alpha = 0.55f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .padding(bottom = navBottomPad + 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

@Composable
internal fun NetworkSettingsPage(
    relayUrl: String,
    backupUrl: String,
    useTorSocks: Boolean,
    splitRoutingEnabled: Boolean,
    e2eeReceiptsEnabled: Boolean,
    ephemeralMode: Boolean,
    relayStatus: RelayStatus,
    relayErrorDetail: String?,
    ghostRelayLaunchIntent: Intent?,
    onBack: () -> Unit,
    onRelayUrlChange: (String) -> Unit,
    onBackupUrlChange: (String) -> Unit,
    onUseTorSocksChange: (Boolean) -> Unit,
    onToggleSplitRouting: (Boolean) -> Unit,
    onToggleE2eeReceipts: (Boolean) -> Unit,
    onOpenImportRelay: () -> Unit,
    onOpenRelayTrust: () -> Unit,
    onOpenShareRelayQr: () -> Unit,
    onOpenGhostRelay: () -> Unit,
    onSaveAndConnect: () -> Unit,
    onCopyDiagnostics: (String) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()

    SettingsSubPageScaffold(
        title = strings.networkSection,
        onBack = onBack
    ) {
        // Card 1: Relay Endpoints & Quick Import
        SettingsSectionCard(title = strings.settingsNetworkEndpointsGroup) {
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(
                onClick = {
                    haptics.tap()
                    onOpenImportRelay()
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = palette.accentSoft,
                    contentColor = palette.accent
                ),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = AppIcons.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.importRelayBtn,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = relayUrl,
                onValueChange = { onRelayUrlChange(it.trim()) },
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
                            onRelayUrlChange("")
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = strings.cancelBtn, tint = palette.textSecondary)
                        }
                    } else {
                        IconButton(onClick = {
                            val pasted = GhostKeyUtils.readClipboardText(context)?.trim().orEmpty()
                            if (pasted.isNotBlank()) {
                                haptics.confirm()
                                onRelayUrlChange(pasted)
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
            OutlinedTextField(
                value = backupUrl,
                onValueChange = { onBackupUrlChange(it.trim()) },
                label = { Text(strings.backupRelayUrlLabel, maxLines = 1) },
                placeholder = { Text(strings.backupRelayPlaceholder, color = palette.textTertiary) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    textDirection = TextDirection.Ltr
                ),
                trailingIcon = {
                    if (backupUrl.isNotEmpty()) {
                        IconButton(onClick = {
                            haptics.tick()
                            onBackupUrlChange("")
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = strings.cancelBtn, tint = palette.textSecondary)
                        }
                    } else {
                        IconButton(onClick = {
                            val pasted = GhostKeyUtils.readClipboardText(context)?.trim().orEmpty()
                            if (pasted.isNotBlank()) {
                                haptics.confirm()
                                onBackupUrlChange(pasted)
                            }
                        }) {
                            Icon(AppIcons.ContentPaste, contentDescription = strings.pasteFromClipboardBtn, tint = palette.accent)
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            PrimaryActionButton(
                text = strings.saveAndConnectBtn,
                onClick = onSaveAndConnect
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Card 2: Tor & Routing Policies
        SettingsSectionCard(title = strings.settingsRoutingGroup) {
            SettingsToggleRow(
                icon = AppIcons.Public,
                title = strings.routeViaTorTitle,
                subtitle = strings.routeViaTorSubtitle,
                checked = useTorSocks,
                onCheckedChange = onUseTorSocksChange,
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = ExtraIcons.Tune,
                title = strings.splitRoutingTitle,
                subtitle = strings.splitRoutingSubtitle,
                checked = splitRoutingEnabled,
                onCheckedChange = onToggleSplitRouting,
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = AppIcons.VerifiedUser,
                title = strings.e2eeReceiptsTitle,
                subtitle = strings.e2eeReceiptsSubtitle,
                checked = e2eeReceiptsEnabled,
                onCheckedChange = onToggleE2eeReceipts,
                iconTint = palette.connected
            )
        }

        // Card 3: Trust, Sharing, Ghost Relay Companion & Diagnostics
        SettingsSectionCard(title = strings.settingsRelayToolsGroup) {
            SettingsActionRow(
                icon = AppIcons.Shield,
                title = strings.relayTrustSectionTitle,
                subtitle = strings.relayTrustSubtitle,
                onClick = onOpenRelayTrust,
                iconTint = palette.accent
            )
            if (RelayImportParser.parse(relayUrl) != null) {
                SettingsDivider()
                SettingsActionRow(
                    icon = AppIcons.QrCode,
                    title = strings.shareRelayQrTitle,
                    subtitle = strings.shareRelayQrSubtitle,
                    onClick = onOpenShareRelayQr,
                    iconTint = palette.connected
                )
            }
            SettingsDivider()
            SettingsActionRow(
                icon = AppIcons.Public,
                title = strings.ghostRelayTitle,
                subtitle = if (ghostRelayLaunchIntent != null) {
                    strings.ghostRelayInstalledSubtitle
                } else {
                    strings.ghostRelayGuideSubtitle
                },
                onClick = onOpenGhostRelay,
                iconTint = if (ghostRelayLaunchIntent != null) palette.connected else palette.accent
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    haptics.confirm()
                    val diag = buildDiagnosticsReport(relayUrl, relayStatus, relayErrorDetail, useTorSocks, ephemeralMode)
                    onCopyDiagnostics(diag)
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
    }
}

@Composable
internal fun PrivacySettingsPage(
    lockEnabled: Boolean,
    biometricUnlockEnabled: Boolean,
    scrambleKeypad: Boolean,
    appPinConfigured: Boolean,
    duressPinConfigured: Boolean,
    allowContactRequests: Boolean,
    allowUnverifiedMessages: Boolean,
    ephemeralMode: Boolean,
    onBack: () -> Unit,
    onLockEnabledChange: (Boolean) -> Unit,
    onToggleBiometricUnlock: (Boolean) -> Unit,
    onToggleScrambleKeypad: (Boolean) -> Unit,
    onToggleAllowContactRequests: (Boolean) -> Unit,
    onToggleAllowUnverifiedMessages: (Boolean) -> Unit,
    onEphemeralModeChange: (Boolean) -> Unit,
    onOpenAppPin: () -> Unit,
    onOpenDuressPin: () -> Unit,
    onOpenStealth: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings

    SettingsSubPageScaffold(
        title = strings.privacySection,
        onBack = onBack
    ) {
        // Card 1: App Lock & Authentication
        SettingsSectionCard(title = strings.settingsAppLockGroup) {
            SettingsToggleRow(
                icon = Icons.Default.Lock,
                title = strings.deviceLockTitle,
                subtitle = strings.deviceLockSubtitle,
                checked = lockEnabled,
                onCheckedChange = onLockEnabledChange,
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
            SettingsActionRow(
                icon = Icons.Default.Lock,
                title = strings.appPinTitle,
                subtitle = if (appPinConfigured) strings.appPinActiveSubtitle else strings.appPinDisabledSubtitle,
                onClick = onOpenAppPin,
                iconTint = if (appPinConfigured) palette.connected else palette.textPrimary
            )
            SettingsDivider()
            SettingsActionRow(
                icon = Icons.Default.Warning,
                title = strings.duressPinTitle,
                subtitle = if (duressPinConfigured) strings.duressPinActiveSubtitle else strings.duressPinDisabledSubtitle,
                onClick = onOpenDuressPin,
                iconTint = palette.error
            )
        }

        // Card 2: Messaging Privacy
        SettingsSectionCard(title = strings.settingsMessagingPrivacyGroup) {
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
        }

        // Card 3: Anti-Forensics & Stealth
        SettingsSectionCard(title = strings.settingsAntiForensicsGroup) {
            SettingsToggleRow(
                icon = AppIcons.Memory,
                title = strings.ephemeralToggleTitle,
                subtitle = strings.ephemeralToggleSubtitle,
                checked = ephemeralMode,
                onCheckedChange = onEphemeralModeChange
            )
            SettingsDivider()
            SettingsActionRow(
                icon = AppIcons.VisibilityOff,
                title = strings.lockScreenStealthTitle,
                subtitle = strings.lockScreenStealthSubtitle,
                onClick = onOpenStealth,
                iconTint = palette.accent
            )
        }
    }
}

@Composable
internal fun OfflineMeshSettingsPage(
    offlineBleMeshEnabled: Boolean,
    offlineWifiDirectEnabled: Boolean,
    lanPeersCount: Int,
    blePeersCount: Int,
    wifiDirectPeersCount: Int,
    onBack: () -> Unit,
    onRequestToggleBleMesh: (Boolean) -> Unit,
    onRequestToggleWifiDirect: (Boolean) -> Unit,
    onOpenOfflineShare: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings

    SettingsSubPageScaffold(
        title = strings.offlineMeshSection,
        onBack = onBack
    ) {
        SettingsSectionCard(title = strings.offlineMeshSection) {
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
                onCheckedChange = onRequestToggleBleMesh,
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = AppIcons.Wifi,
                title = strings.wifiDirectTitle,
                subtitle = strings.wifiDirectSubtitle,
                checked = offlineWifiDirectEnabled,
                onCheckedChange = onRequestToggleWifiDirect,
                iconTint = palette.accent
            )
        }

        SettingsSectionCard(title = strings.offlineShareTitle) {
            SettingsActionRow(
                icon = AppIcons.QrCode,
                title = strings.offlineShareTitle,
                subtitle = strings.offlineShareSubtitle,
                onClick = onOpenOfflineShare,
                iconTint = palette.connected
            )
        }
    }
}

@Composable
internal fun CryptoBackupSettingsPage(
    myPgpKeys: PgpKeyPairArmored?,
    onBack: () -> Unit,
    onCopyKey: () -> Unit,
    onOpenExportBackup: () -> Unit,
    onOpenImportBackup: () -> Unit,
    onGenerateNewKey: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings

    SettingsSubPageScaffold(
        title = strings.cryptoBackupSection,
        onBack = onBack
    ) {
        if (myPgpKeys != null) {
            SettingsSectionCard(title = strings.cryptoIdentityGroup) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = strings.fingerprintLabel,
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = myPgpKeys.fingerprint.chunked(4).joinToString(" "),
                        color = palette.textPrimary,
                        style = LocalTextStyle.current.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textDirection = TextDirection.Ltr
                        )
                    )
                    Text(
                        text = strings.dropIdLabel,
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        text = myPgpKeys.dropId,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            textDirection = TextDirection.Ltr
                        )
                    )
                }
            }
        }

        SettingsSectionCard(title = strings.cryptoBackupSection) {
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
                onClick = onOpenExportBackup,
                iconTint = palette.accent
            )
            SettingsDivider()
            SettingsActionRow(
                icon = ExtraIcons.Download,
                title = strings.importBackupTitle,
                subtitle = strings.importBackupSubtitle,
                onClick = onOpenImportBackup
            )
        }

        // Visually isolated Danger Zone so users cannot accidentally rotate keys next to backup actions
        SettingsSectionCard(title = strings.settingsDangerZoneGroup) {
            SettingsActionRow(
                icon = Icons.Default.Refresh,
                title = strings.generateNewIdentityTitle,
                subtitle = strings.generateNewIdentitySubtitle,
                onClick = onGenerateNewKey,
                iconTint = palette.error,
                titleColor = palette.error
            )
        }
    }
}

@Composable
internal fun AppearanceSettingsPage(
    language: AppLanguage,
    themeMode: AppThemeMode,
    keepAlive: Boolean,
    onBack: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onKeepAliveChange: (Boolean) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings

    SettingsSubPageScaffold(
        title = strings.settingsAppearanceBgTitle,
        onBack = onBack
    ) {
        SettingsSectionCard(title = strings.appearanceSection) {
            Text(
                strings.languageTitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
            )
            SegmentedPillToggle(
                options = listOf(AppLanguage.EN to "English", AppLanguage.AR to "العربية"),
                selected = language,
                onSelect = onLanguageChange
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                strings.themeTitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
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

        SettingsSectionCard(title = strings.notificationsSection) {
            SettingsToggleRow(
                icon = Icons.Default.Notifications,
                title = strings.keepTorAliveTitle,
                subtitle = strings.keepTorAliveSubtitle,
                checked = keepAlive,
                onCheckedChange = onKeepAliveChange,
                iconTint = palette.accent
            )
        }
    }
}

@Composable
internal fun MeshStatusPill(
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

internal fun buildDiagnosticsReport(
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
