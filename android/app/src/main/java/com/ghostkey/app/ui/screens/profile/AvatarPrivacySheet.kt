package com.ghostkey.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.data.AvatarPrivacyConfig
import com.ghostkey.app.data.AvatarPrivacyMode
import com.ghostkey.app.data.Contact
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.strings.AppStrings
import com.ghostkey.app.ui.theme.GhostTheme

internal fun formatAvatarPrivacySummary(config: AvatarPrivacyConfig, strings: AppStrings): String = when (config.mode) {
    AvatarPrivacyMode.ALL_VERIFIED -> strings.avatarPrivacyAllVerified
    AvatarPrivacyMode.NOBODY -> strings.avatarPrivacyNobody
    AvatarPrivacyMode.ALLOW_LIST -> "${strings.avatarPrivacyAllowList} (${config.selectedDropIds.size})"
    AvatarPrivacyMode.BLOCK_LIST -> "${strings.avatarPrivacyBlockList} (${config.selectedDropIds.size})"
}

@Composable
internal fun AvatarPrivacySheet(
    currentConfig: AvatarPrivacyConfig,
    contacts: List<Contact>,
    onSave: (AvatarPrivacyConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    var selectedMode by remember(currentConfig) { mutableStateOf(currentConfig.mode) }
    var selectedDropIds by remember(currentConfig) { mutableStateOf(currentConfig.selectedDropIds) }

    val verifiedContacts = remember(contacts) {
        contacts.filter { !it.isSelfChat && it.isVerified }
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.avatarPrivacyTitle,
        subtitle = strings.avatarPrivacySubtitle,
        headerIcon = AppIcons.Shield,
        headerIconTint = palette.connected,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.connectedSoft)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.VerifiedUser,
                    contentDescription = null,
                    tint = palette.connected,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = strings.avatarPrivacyUnverifiedNote,
                    color = palette.textPrimary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.weight(1f)
                )
            }

            val modes = listOf(
                AvatarPrivacyMode.ALL_VERIFIED to strings.avatarPrivacyAllVerified,
                AvatarPrivacyMode.ALLOW_LIST to strings.avatarPrivacyAllowList,
                AvatarPrivacyMode.BLOCK_LIST to strings.avatarPrivacyBlockList,
                AvatarPrivacyMode.NOBODY to strings.avatarPrivacyNobody
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(0.75.dp, palette.divider, RoundedCornerShape(14.dp))
                    .padding(vertical = 4.dp)
            ) {
                modes.forEachIndexed { idx, (mode, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tick()
                                selectedMode = mode
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedMode == mode,
                            onClick = {
                                haptics.tick()
                                selectedMode = mode
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = palette.accent,
                                unselectedColor = palette.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = if (selectedMode == mode) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (idx < modes.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = palette.divider.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }

            if (selectedMode == AvatarPrivacyMode.ALLOW_LIST || selectedMode == AvatarPrivacyMode.BLOCK_LIST) {
                val cleanCount = remember(verifiedContacts, selectedDropIds) {
                    verifiedContacts.count { it.dropId in selectedDropIds }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.avatarPrivacySelectedContactsLabel,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "$cleanCount ${strings.avatarPrivacySelectedSuffix}",
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(0.75.dp, palette.divider, RoundedCornerShape(14.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp)
                ) {
                    if (verifiedContacts.isEmpty()) {
                        Text(
                            text = strings.avatarPrivacyNoVerifiedHint,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    } else {
                        verifiedContacts.forEachIndexed { idx, contact ->
                            val checked = contact.dropId in selectedDropIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptics.tick()
                                        selectedDropIds = if (checked) {
                                            selectedDropIds - contact.dropId
                                        } else {
                                            selectedDropIds + contact.dropId
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isNowChecked ->
                                        haptics.tick()
                                        selectedDropIds = if (isNowChecked) {
                                            selectedDropIds + contact.dropId
                                        } else {
                                            selectedDropIds - contact.dropId
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = palette.accent,
                                        uncheckedColor = palette.textSecondary,
                                        checkmarkColor = palette.accentText
                                    )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = contact.alias,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (idx < verifiedContacts.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.6.dp,
                                    color = palette.divider.copy(alpha = 0.55f),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }
                    }
                }
            }

            PrimaryActionButton(
                text = strings.saveBtn,
                onClick = {
                    haptics.confirm()
                    val cleanIds = if (selectedMode == AvatarPrivacyMode.ALLOW_LIST || selectedMode == AvatarPrivacyMode.BLOCK_LIST) {
                        selectedDropIds.intersect(verifiedContacts.map { it.dropId }.toSet())
                    } else {
                        emptySet()
                    }
                    onSave(AvatarPrivacyConfig(selectedMode, cleanIds))
                    onDismiss()
                }
            )
        }
    }
}
