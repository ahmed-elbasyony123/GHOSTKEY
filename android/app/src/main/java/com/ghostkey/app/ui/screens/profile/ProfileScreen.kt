package com.ghostkey.app.ui.screens.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.MainActivity
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.data.AvatarPrivacyConfig
import com.ghostkey.app.data.Contact
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.AvatarView
import com.ghostkey.app.ui.components.GhostDialogCard
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.components.SettingsActionRow
import com.ghostkey.app.ui.components.SettingsDivider
import com.ghostkey.app.ui.components.SettingsSectionCard
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Center tab of the Navigation Island: Hero Cryptographic Identity, 3-pill Quick Actions
 * (My QR, Scan QR, Share App), Drop ID/Fingerprint copy cards, and isolated Panic Wipe.
 */
@Composable
fun ProfileScreen(
    userAlias: String,
    myAvatarBase64: String?,
    myPgpKeys: PgpKeyPairArmored?,
    avatarPrivacy: AvatarPrivacyConfig = AvatarPrivacyConfig(),
    contacts: List<Contact> = emptyList(),
    onUpdateAvatarPrivacy: (AvatarPrivacyConfig) -> Unit = {},
    onShowToast: (String) -> Unit = {},
    onSaveAlias: (String) -> Unit,
    onPickAvatarUri: (Uri) -> Unit,
    onCopyDropId: () -> Unit,
    onCopyFingerprint: () -> Unit,
    onCopyPublicKey: () -> Unit,
    onShowMyQr: () -> Unit,
    onQuickPair: () -> Unit,
    onPairContactQr: () -> Unit,
    onEmergencyPanic: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val avatarInteraction = remember { MutableInteractionSource() }
    val panicInteraction = remember { MutableInteractionSource() }

    var editingAlias by remember(userAlias) { mutableStateOf(userAlias) }
    var isEditingName by remember { mutableStateOf(false) }
    var showPanicConfirm by remember { mutableStateOf(false) }
    var showAvatarSheet by remember { mutableStateOf(false) }
    var showAvatarViewer by remember { mutableStateOf(false) }
    var showAvatarPrivacySheet by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            haptics.tap()
            pendingCropUri = uri
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .padding(bottom = navBottomPad + 124.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.profileTitle,
                color = palette.textPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Hero Identity Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .pressBounce(avatarInteraction, pressedScale = 0.92f)
                        .clickable(interactionSource = avatarInteraction, indication = null) {
                            haptics.tap()
                            if (!myAvatarBase64.isNullOrBlank()) {
                                showAvatarSheet = true
                            } else {
                                MainActivity.isExternalPickerActive = true
                                avatarPicker.launch("image/*")
                            }
                        }
                ) {
                    AvatarView(
                        title = userAlias.ifBlank { strings.appName },
                        seed = myPgpKeys?.dropId ?: userAlias,
                        avatarBase64 = myAvatarBase64,
                        isVerifiedRing = true,
                        size = 94.dp
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .border(2.dp, palette.surface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.CameraAlt,
                            contentDescription = strings.editAvatarHint,
                            tint = palette.accentText,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.editAvatarHint,
                    color = palette.textTertiary,
                    fontSize = 11.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                AnimatedContent(
                    targetState = isEditingName,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "ProfileAliasEdit"
                ) { editing ->
                    if (editing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(0.92f)
                        ) {
                            OutlinedTextField(
                                value = editingAlias,
                                onValueChange = { editingAlias = it },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.divider,
                                    focusedContainerColor = palette.surfaceVariant,
                                    unfocusedContainerColor = palette.surfaceVariant,
                                    focusedTextColor = palette.textPrimary,
                                    unfocusedTextColor = palette.textPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    editingAlias = userAlias
                                    isEditingName = false
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = strings.cancelBtn, tint = palette.textSecondary)
                            }
                            IconButton(
                                onClick = {
                                    val trimmed = editingAlias.trim()
                                    if (trimmed.isNotEmpty()) {
                                        haptics.confirm()
                                        onSaveAlias(trimmed)
                                        isEditingName = false
                                    } else {
                                        haptics.reject()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = strings.saveBtn, tint = palette.accentText)
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                    haptics.tap()
                                    editingAlias = userAlias
                                    isEditingName = true
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = userAlias.ifBlank { strings.appName },
                                color = palette.textPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Edit, contentDescription = strings.displayNameLabel, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 3-Button Quick Action Bar directly under profile identity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileQuickActionTile(
                        icon = AppIcons.QrCode,
                        label = strings.myQrButton,
                        tint = palette.accent,
                        onClick = { haptics.tap(); onShowMyQr() },
                        modifier = Modifier.weight(1f)
                    )
                    ProfileQuickActionTile(
                        icon = AppIcons.Handshake,
                        label = strings.quickPairAction,
                        tint = palette.accent,
                        onClick = { haptics.tap(); onQuickPair() },
                        modifier = Modifier.weight(1f)
                    )
                    ProfileQuickActionTile(
                        icon = AppIcons.QrCodeScanner,
                        label = strings.scanQrButton,
                        tint = palette.connected,
                        onClick = { haptics.tap(); onPairContactQr() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsSectionCard(
            title = if (GhostTheme.isRtl) strings.cryptoIdentityGroup else strings.cryptoIdentityGroup.uppercase()
        ) {
            CryptographicIdRow(
                label = strings.dropIdLabel,
                value = myPgpKeys?.dropId ?: "—",
                maxLines = 1,
                onClick = {
                    haptics.confirm()
                    onCopyDropId()
                }
            )

            SettingsDivider()

            CryptographicIdRow(
                label = strings.fingerprintLabel,
                value = myPgpKeys?.fingerprint?.chunked(4)?.joinToString(" ") ?: "—",
                maxLines = 2,
                onClick = {
                    haptics.confirm()
                    onCopyFingerprint()
                }
            )

            SettingsDivider()

            SettingsActionRow(
                icon = AppIcons.Key,
                title = strings.copyPublicKeyButton,
                onClick = {
                    haptics.confirm()
                    onCopyPublicKey()
                }
            )

            SettingsDivider()

            SettingsActionRow(
                icon = AppIcons.Shield,
                title = strings.avatarPrivacyTitle,
                subtitle = formatAvatarPrivacySummary(avatarPrivacy, strings),
                iconTint = palette.connected,
                onClick = {
                    haptics.tap()
                    showAvatarPrivacySheet = true
                }
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = {
                haptics.heavy()
                showPanicConfirm = true
            },
            interactionSource = panicInteraction,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.errorSoft,
                contentColor = palette.error
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .pressBounce(panicInteraction, pressedScale = 0.96f)
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.panicWipeButton, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }

    if (showAvatarSheet) {
        GhostModalSheet(
            onDismiss = { showAvatarSheet = false },
            title = userAlias.ifBlank { strings.appName }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !myAvatarBase64.isNullOrBlank()) {
                            haptics.tap()
                            showAvatarSheet = false
                            showAvatarViewer = true
                        }
                ) {
                    AvatarView(
                        title = userAlias.ifBlank { strings.appName },
                        seed = myPgpKeys?.dropId ?: userAlias,
                        avatarBase64 = myAvatarBase64,
                        isVerifiedRing = true,
                        size = 148.dp
                    )
                }
                Text(
                    text = strings.editAvatarHint,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                PrimaryActionButton(
                    text = strings.changePhotoBtn,
                    onClick = {
                        showAvatarSheet = false
                        MainActivity.isExternalPickerActive = true
                        avatarPicker.launch("image/*")
                    }
                )
                OutlinedButton(
                    onClick = {
                        showAvatarSheet = false
                        showAvatarPrivacySheet = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(AppIcons.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.avatarPrivacyTitle, fontSize = 13.sp)
                }
            }
        }
    }

    if (showAvatarPrivacySheet) {
        AvatarPrivacySheet(
            currentConfig = avatarPrivacy,
            contacts = contacts,
            onSave = { updated ->
                onUpdateAvatarPrivacy(updated)
                onShowToast(strings.avatarPrivacySavedNotice)
            },
            onDismiss = { showAvatarPrivacySheet = false }
        )
    }

    if (showPanicConfirm) {
        GhostDialogCard(
            onDismiss = { showPanicConfirm = false },
            title = strings.panicWipeConfirmTitle,
            body = strings.panicWipeConfirmBody,
            confirmText = strings.panicWipeButton,
            cancelText = strings.cancelBtn,
            onConfirm = {
                showPanicConfirm = false
                onEmergencyPanic()
            },
            isDestructive = true
        )
    }

    if (showAvatarViewer && !myAvatarBase64.isNullOrBlank()) {
        com.ghostkey.app.ui.components.AvatarViewerOverlay(
            avatarBase64 = myAvatarBase64,
            title = userAlias.ifBlank { strings.appName },
            subtitle = myPgpKeys?.fingerprint?.chunked(4)?.take(5)?.joinToString(" "),
            isVerified = true,
            onDismiss = { showAvatarViewer = false }
        )
    }

    pendingCropUri?.let { cropUri ->
        com.ghostkey.app.ui.components.AvatarCropperOverlay(
            sourceUri = cropUri,
            onCancel = { pendingCropUri = null },
            onUseOriginal = { originalUri ->
                pendingCropUri = null
                onPickAvatarUri(originalUri)
            },
            onCropped = { croppedUri ->
                pendingCropUri = null
                onPickAvatarUri(croppedUri)
            }
        )
    }
    }
}

@Composable
private fun ProfileQuickActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressBounce(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceVariant.copy(alpha = 0.7f))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        }
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 14.sp,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CryptographicIdRow(
    label: String,
    value: String,
    maxLines: Int,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = palette.textSecondary, fontSize = 12.sp)
            Text(
                text = value,
                color = palette.textPrimary,
                fontSize = 12.sp,
                style = TextStyle(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Icon(AppIcons.ContentCopy, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
    }
}
