package com.ghostkey.app.ui.screens.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.crypto.BackupCrypto
import com.ghostkey.app.net.RelayInfo
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.*
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils

@Composable
internal fun RelayTrustDisclosureSheet(
    activeRelayUrl: String,
    backupRelayUrl: String,
    relayInfo: RelayInfo?,
    relayInfoLoading: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.relayTrustSectionTitle,
        subtitle = strings.relayTrustSubtitle,
        headerIcon = AppIcons.Shield,
        headerIconTint = palette.accent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(strings.activeRelayLabel, color = palette.textSecondary, fontSize = 11.sp)
                Text(
                    text = activeRelayUrl.ifBlank { strings.noneConfiguredValue },
                    color = palette.textPrimary,
                    style = LocalTextStyle.current.copy(
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        textDirection = if (activeRelayUrl.isNotBlank()) TextDirection.Ltr else TextDirection.Content
                    )
                )
                Text(strings.backupRelayDisplayLabel, color = palette.textSecondary, fontSize = 11.sp)
                Text(
                    text = backupRelayUrl.ifBlank { strings.noneConfiguredValue },
                    color = palette.textPrimary,
                    style = LocalTextStyle.current.copy(
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        textDirection = if (backupRelayUrl.isNotBlank()) TextDirection.Ltr else TextDirection.Content
                    )
                )
                Text(strings.relayBuildHashLabel, color = palette.textSecondary, fontSize = 11.sp)
                val hasBuildHash = !relayInfoLoading && !relayInfo?.buildSha256.isNullOrBlank()
                Text(
                    text = when {
                        relayInfoLoading -> strings.testingConnection
                        !relayInfo?.buildSha256.isNullOrBlank() -> relayInfo!!.buildSha256
                        else -> strings.unavailableValue
                    },
                    color = if (hasBuildHash) palette.connected else palette.textSecondary,
                    style = LocalTextStyle.current.copy(
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        textDirection = if (hasBuildHash) TextDirection.Ltr else TextDirection.Content
                    )
                )
                if (relayInfo != null) {
                    Text(
                        text = "${strings.relayRamOnlyLabel}: ${if (relayInfo.ramOnly) strings.relayRamOnlyYes else strings.notSetValue}",
                        color = palette.connected,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "${strings.relayWebUiServingLabel}: ${if (relayInfo.webUiEnabled) strings.relayWebUiEnabledValue else strings.relayWebUiDisabledValue}",
                        color = if (relayInfo.webUiEnabled) palette.connecting else palette.connected,
                        fontSize = 12.sp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.connectingSoft)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(strings.relayCanObserveTitle, color = palette.connecting, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(strings.relayCanObserveItems, color = palette.textPrimary, fontSize = 12.sp, lineHeight = 17.sp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.connectedSoft)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(strings.relayCannotObserveTitle, color = palette.connected, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(strings.relayCannotObserveItems, color = palette.textPrimary, fontSize = 12.sp, lineHeight = 17.sp)
            }

            if (backupRelayUrl.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(strings.backupRelayDisplayLabel, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(strings.backupRelayExplanation, color = palette.textSecondary, fontSize = 11.5.sp, lineHeight = 16.sp)
                }
            }

            OutlinedButton(
                onClick = onRefresh,
                enabled = !relayInfoLoading && (activeRelayUrl.isNotBlank() || backupRelayUrl.isNotBlank()),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.refreshBtn)
            }

            PrimaryActionButton(
                text = strings.closeBtn,
                onClick = onDismiss
            )
        }
    }
}

@Composable
internal fun GhostRelayCompanionSheet(
    launchIntent: Intent?,
    onLaunchCompanion: () -> Unit,
    onOpenImportRelay: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.ghostRelaySheetTitle,
        subtitle = strings.ghostRelaySheetSubtitle,
        headerIcon = AppIcons.Public,
        headerIconTint = palette.accent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OwlyMascot(mood = OwlyMood.CURIOUS, size = 68.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.ghostRelaySheetBody,
                    color = palette.textPrimary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
                Text(
                    text = strings.ghostRelaySheetSteps,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }

            if (launchIntent != null) {
                PrimaryActionButton(
                    text = strings.ghostRelayOpenBtn,
                    containerColor = palette.connected,
                    contentColor = palette.onConnected,
                    onClick = {
                        haptics.confirm()
                        onLaunchCompanion()
                    }
                )
            }

            PrimaryActionButton(
                text = strings.importRelayBtn,
                onClick = {
                    haptics.tap()
                    onOpenImportRelay()
                }
            )

            TextButton(onClick = onDismiss) {
                Text(strings.closeBtn, color = palette.textSecondary)
            }
        }
    }
}

@Composable
internal fun StealthSecuritySheet(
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
internal fun KeypadPinSetupSheet(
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
internal fun BackupExportSheet(
    onExport: (String) -> Result<String>,
    onCopyText: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isRtl = GhostTheme.isRtl
    val haptics = rememberGhostHaptics()
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var exportedJson by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val hasMismatch = confirmPassphrase.isNotEmpty() && passphrase != confirmPassphrase
    val canExport = passphrase.isNotEmpty() && confirmPassphrase.isNotEmpty() && passphrase == confirmPassphrase
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = if (palette.isDark) Color.White.copy(alpha = 0.22f) else palette.textSecondary.copy(alpha = 0.42f),
        focusedContainerColor = palette.background,
        unfocusedContainerColor = palette.background,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        errorBorderColor = palette.error
    )

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.exportBackupTitle,
        subtitle = strings.exportBackupSubtitle,
        headerIcon = ExtraIcons.Upload,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (exportedJson == null) {
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it; error = null },
                    label = { Text(strings.backupPassphraseLabel) },
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                    trailingIcon = {
                        IconButton(onClick = { showPassphrase = !showPassphrase }) {
                            Icon(
                                imageVector = if (showPassphrase) AppIcons.VisibilityOff else AppIcons.Visibility,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPassphrase,
                    onValueChange = { confirmPassphrase = it; error = null },
                    label = { Text(if (isRtl) "تأكيد كلمة مرور النسخة" else "Confirm Passphrase") },
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                    trailingIcon = {
                        IconButton(onClick = { showPassphrase = !showPassphrase }) {
                            Icon(
                                imageVector = if (showPassphrase) AppIcons.VisibilityOff else AppIcons.Visibility,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    isError = hasMismatch,
                    supportingText = if (hasMismatch) {
                        {
                            Text(
                                text = if (isRtl) "كلمتا المرور غير متطابقتين" else "Passphrases do not match",
                                color = palette.error,
                                fontSize = 11.5.sp
                            )
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.connectingSoft)
                        .border(0.75.dp, palette.connecting.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = palette.connecting,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isRtl) {
                            "في حال فقدان كلمة المرور لا يمكن استرجاع النسخة الاحتياطية."
                        } else {
                            "Lost passphrases cannot be recovered — store it safely."
                        },
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
                if (error != null) Text(error!!, color = palette.error, fontSize = 12.sp)
                PrimaryActionButton(
                    text = strings.encryptBtn,
                    enabled = canExport,
                    modifier = if (!canExport && palette.isDark) {
                        Modifier.border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp)
                        )
                    } else {
                        Modifier
                    },
                    onClick = {
                        if (passphrase.length < BackupCrypto.MIN_EXPORT_PASSPHRASE_LENGTH) {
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
internal fun BackupImportSheet(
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
