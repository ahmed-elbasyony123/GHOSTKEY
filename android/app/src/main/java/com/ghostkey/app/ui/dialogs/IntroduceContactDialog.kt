package com.ghostkey.app.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    onIntroduce: (introducedContact: Contact) -> Unit,
    initialSelectedContactId: String? = null
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    var selectedContact by remember {
        mutableStateOf(availableContacts.firstOrNull { it.id == initialSelectedContactId })
    }

    val isRtl = GhostTheme.isRtl
    val rowBorder = if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.divider

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.introduceContactAction,
        subtitle = "${strings.introduceGuidePrefix} $currentContactAlias",
        headerIcon = AppIcons.Handshake,
        headerIconTint = palette.accent,
        showCloseButton = true,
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
                            .border(
                                1.dp,
                                if (isSelected) palette.accent.copy(alpha = 0.65f) else rowBorder,
                                RoundedCornerShape(14.dp)
                            )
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
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = contact.alias,
                                    color = palette.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (contact.isVerified) {
                                    Icon(
                                        imageVector = AppIcons.VerifiedUser,
                                        contentDescription = null,
                                        tint = palette.connected,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(palette.connectingSoft)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = if (isRtl) "غير موثّق" else "Unverified",
                                            color = palette.connecting,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "\u2066${contact.fingerprint.take(12).chunked(4).joinToString(" ")}…\u2069",
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) palette.accent else Color.Transparent)
                                .border(
                                    width = 1.5.dp,
                                    color = if (isSelected) palette.accent else palette.textTertiary.copy(alpha = 0.65f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = palette.accentText,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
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
