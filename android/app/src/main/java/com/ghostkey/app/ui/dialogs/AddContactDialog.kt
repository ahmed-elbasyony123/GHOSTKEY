package com.ghostkey.app.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.crypto.InPersonPairing
import com.ghostkey.app.data.Contact
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils

@Composable
fun AddDirectChatDialog(
    onDismiss: () -> Unit,
    onAddContact: (Contact) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()
    var armoredKey by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsedPreview = remember(armoredKey) {
        val trimmed = armoredKey.trim()
        if (trimmed.length < 32) null else runCatching { InPersonPairing.parseContactCard(trimmed) }.getOrNull()
    }

    LaunchedEffect(parsedPreview?.dropId) {
        if (parsedPreview != null && parsedPreview.dropId.isNotBlank()) {
            haptics.confirm()
        }
    }

    val fieldBorder = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider
    val fieldColors = OutlinedTextFieldDefaults.colors(
        unfocusedBorderColor = fieldBorder,
        focusedBorderColor = palette.accent,
        unfocusedContainerColor = if (palette.isDark) palette.surface.copy(alpha = 0.9f) else palette.surface,
        focusedContainerColor = palette.surface,
        unfocusedLabelColor = palette.textSecondary,
        focusedLabelColor = palette.accent
    )

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.newDirectChat,
        subtitle = strings.addContactGuide,
        headerIcon = AppIcons.PersonAdd,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = alias,
                onValueChange = { alias = it },
                label = { Text(strings.displayNameLabel) },
                placeholder = { Text(strings.displayNamePlaceholder, color = palette.textTertiary) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = armoredKey,
                onValueChange = {
                    armoredKey = it
                    errorText = null
                },
                label = { Text(strings.publicKeyBlockLabel) },
                placeholder = { Text("-----BEGIN PGP PUBLIC KEY BLOCK-----...", color = palette.textTertiary) },
                minLines = 4,
                maxLines = 6,
                textStyle = LocalTextStyle.current.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    textDirection = TextDirection.Ltr
                ),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedButton(
                onClick = {
                    haptics.tap()
                    GhostKeyUtils.readClipboardText(context)?.takeIf { it.isNotBlank() }?.let {
                        armoredKey = it
                        errorText = null
                    }
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, fieldBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = palette.surface.copy(alpha = 0.6f),
                    contentColor = palette.accent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
            ) {
                Icon(AppIcons.ContentPaste, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.pasteFromClipboardBtn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            AnimatedVisibility(
                visible = parsedPreview != null && parsedPreview.dropId.isNotBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                parsedPreview?.let { card ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.connectedSoft)
                            .border(0.75.dp, palette.connected.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.connected, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = card.alias.ifBlank { strings.peerDetectedTitle },
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${strings.dropIdLabel}: ${card.dropId.take(14)}...",
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    color = palette.error,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        PrimaryActionButton(
            text = strings.addContactBtn,
            enabled = armoredKey.isNotBlank(),
            onClick = {
                try {
                    val trimmed = armoredKey.trim()
                    if (trimmed.isBlank()) {
                        haptics.reject()
                        errorText = strings.invalidKeyError
                        return@PrimaryActionButton
                    }
                    val card = InPersonPairing.parseContactCard(trimmed)
                        ?: throw IllegalArgumentException(strings.invalidKeyError)
                    if (card.dropId.isBlank()) throw IllegalArgumentException(strings.invalidKeyError)
                    val cleanAlias = GhostKeyUtils.sanitizeAlias(alias)
                    val finalAlias = cleanAlias.ifBlank { card.alias.ifBlank { "${strings.peerLabel} ${card.fingerprint.take(6)}" } }
                    haptics.confirm()
                    onAddContact(
                        Contact(
                            id = card.dropId,
                            alias = finalAlias,
                            dropId = card.dropId,
                            publicKeyArmored = card.publicKeyArmored,
                            fingerprint = card.fingerprint
                        )
                    )
                } catch (e: Exception) {
                    haptics.reject()
                    errorText = e.message ?: strings.invalidKeyError
                }
            }
        )
    }
}
