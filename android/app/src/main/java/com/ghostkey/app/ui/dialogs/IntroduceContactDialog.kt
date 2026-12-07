package com.ghostkey.app.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.data.Contact
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.AvatarView
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme

@Composable
fun IntroduceContactDialog(
    currentContactAlias: String,
    availableContacts: List<Contact>,
    onDismiss: () -> Unit,
    onIntroduce: (introducedContact: Contact) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    var selectedContact by remember { mutableStateOf<Contact?>(null) }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.introduceContactAction,
        subtitle = "${strings.introduceGuidePrefix} $currentContactAlias",
        headerIcon = AppIcons.Handshake,
        headerIconTint = palette.accent,
        scrollable = false
    ) {
        if (availableContacts.isEmpty()) {
            Text(
                text = strings.noContactsAvailable,
                color = palette.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(availableContacts, key = { it.id }) { contact ->
                    val isSelected = selectedContact?.id == contact.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) palette.selectionHighlight else palette.surface)
                            .clickable {
                                haptics.tick()
                                selectedContact = contact
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarView(
                            title = contact.alias,
                            seed = contact.dropId,
                            avatarBase64 = contact.avatarBase64,
                            isVerifiedRing = contact.isVerified,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contact.alias, color = palette.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "${contact.fingerprint.take(12)}...",
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (contact.isVerified) {
                            Icon(AppIcons.VerifiedUser, contentDescription = null, tint = palette.connected, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        PrimaryActionButton(
            text = strings.introduceAction,
            enabled = selectedContact != null,
            onClick = {
                selectedContact?.let {
                    haptics.confirm()
                    onIntroduce(it)
                }
            }
        )
    }
}
