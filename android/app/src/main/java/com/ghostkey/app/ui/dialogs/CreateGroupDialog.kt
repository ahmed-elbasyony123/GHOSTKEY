package com.ghostkey.app.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.crypto.GroupCrypto
import com.ghostkey.app.crypto.StandalonePgpEngine
import com.ghostkey.app.data.Contact
import com.ghostkey.app.data.GroupChat
import com.ghostkey.app.data.GroupMember
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.AvatarView
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import java.util.UUID

@Composable
fun CreateGroupDialog(
    contacts: List<Contact>,
    onDismiss: () -> Unit,
    onCreateGroup: (GroupChat) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    var groupName by remember { mutableStateOf("") }
    val selectedDropIds = remember { mutableStateListOf<String>() }
    var errorText by remember { mutableStateOf<String?>(null) }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.newEncryptedGroup,
        subtitle = strings.createGroupGuide,
        headerIcon = AppIcons.GroupAdd,
        headerIconTint = palette.accent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it; errorText = null },
                label = { Text(strings.groupNameLabel) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (contacts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.membersSectionLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                    if (selectedDropIds.isNotEmpty()) {
                        Text(
                            text = "${selectedDropIds.size} ${strings.selectedCountSuffix}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(contacts, key = { it.dropId }) { contact ->
                        val isSelected = selectedDropIds.contains(contact.dropId)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) palette.selectionHighlight else palette.surface)
                                .toggleable(
                                    value = isSelected,
                                    role = Role.Checkbox,
                                    onValueChange = { checked ->
                                        haptics.tick()
                                        if (checked) selectedDropIds.add(contact.dropId)
                                        else selectedDropIds.remove(contact.dropId)
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            AvatarView(
                                title = contact.alias,
                                seed = contact.dropId,
                                avatarBase64 = contact.avatarBase64,
                                isVerifiedRing = contact.isVerified,
                                size = 38.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.alias, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "${contact.dropId.take(10)}...",
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    style = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr)
                                )
                            }
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(checkedColor = palette.accent)
                            )
                        }
                    }
                }
            } else {
                Text(strings.noContactsAvailable, fontSize = 12.5.sp, color = palette.textSecondary)
            }

            if (errorText != null) {
                Text(errorText!!, color = palette.error, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        PrimaryActionButton(
            text = strings.createAction,
            enabled = groupName.isNotBlank(),
            onClick = {
                if (groupName.isBlank()) {
                    haptics.reject()
                    errorText = strings.groupNameRequiredError
                    return@PrimaryActionButton
                }
                haptics.confirm()
                val groupId = UUID.randomUUID().toString()
                val groupReadToken = StandalonePgpEngine.randomHex32()
                val groupDropId = StandalonePgpEngine.deriveDropId(groupReadToken)
                val groupKey = GroupCrypto.generateGroupKey()
                val members = contacts.filter { selectedDropIds.contains(it.dropId) }.map {
                    GroupMember(it.dropId, it.alias, it.publicKeyArmored, it.fingerprint)
                }
                onCreateGroup(
                    GroupChat(
                        id = groupId,
                        name = groupName.trim(),
                        groupDropId = groupDropId,
                        groupReadToken = groupReadToken,
                        sharedKeyBase64 = groupKey,
                        members = members,
                        isAdmin = true
                    )
                )
            }
        )
    }
}
