package com.ghostkey.app.ui.screens.share

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.data.Contact
import com.ghostkey.app.data.GroupChat
import com.ghostkey.app.data.canSendDirectContent
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.AvatarView
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.IncomingSharePayload

private enum class ShareTargetFilter { ALL, CONTACTS, GROUPS }

/**
 * WhatsApp-style full-screen Share Target picker for external `ACTION_SEND` / `ACTION_SEND_MULTIPLE`
 * intents, allowing multi-selection across both verified/ready Contacts and encrypted Groups.
 */
@Composable
internal fun ShareTargetScreen(
    payload: IncomingSharePayload,
    contacts: List<Contact>,
    groups: List<GroupChat>,
    savedMessagesEnabled: Boolean,
    isSending: Boolean,
    onDismiss: () -> Unit,
    onSend: (
        selectedContactDropIds: Set<String>,
        selectedGroupIds: Set<String>,
        captionOrText: String,
        allowSave: Boolean
    ) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    BackHandler(enabled = !isSending) {
        onDismiss()
    }

    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf(ShareTargetFilter.ALL) }
    var selectedContactIds by remember { mutableStateOf(emptySet<String>()) }
    var selectedGroupIds by remember { mutableStateOf(emptySet<String>()) }
    var captionText by remember(payload) { mutableStateOf(payload.text) }
    var allowSave by remember(payload) { mutableStateOf(false) }

    val sendableContacts = remember(contacts, savedMessagesEnabled, searchQuery) {
        val query = searchQuery.trim()
        contacts
            .filter { contact ->
                contact.canSendDirectContent() && (!contact.isSelfChat || savedMessagesEnabled)
            }
            .filter { contact ->
                if (query.isEmpty()) true
                else {
                    val label = if (contact.isSelfChat) strings.savedMessagesTitle else contact.alias
                    label.contains(query, ignoreCase = true)
                }
            }
            .sortedByDescending { it.isSelfChat }
    }

    val sendableGroups = remember(groups, searchQuery) {
        val query = searchQuery.trim()
        groups.filter { group ->
            if (query.isEmpty()) true else group.name.contains(query, ignoreCase = true)
        }
    }

    val showContacts = filterTab != ShareTargetFilter.GROUPS && sendableContacts.isNotEmpty()
    val showGroups = filterTab != ShareTargetFilter.CONTACTS && sendableGroups.isNotEmpty()
    val totalSelected = selectedContactIds.size + selectedGroupIds.size

    val selectedLabels = remember(selectedContactIds, selectedGroupIds, contacts, groups, strings) {
        val contactNames = contacts
            .filter { it.dropId in selectedContactIds }
            .map { if (it.isSelfChat) strings.savedMessagesTitle else it.alias }
        val groupNames = groups
            .filter { it.id in selectedGroupIds }
            .map { it.name }
        (contactNames + groupNames).joinToString(" · ")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .systemBarsPadding()
            .imePadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (!isSending) onDismiss() },
                enabled = !isSending
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.cancelBtn,
                    tint = palette.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.shareTargetTitle,
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (totalSelected > 0) {
                        "$totalSelected ${strings.selectedCountSuffix}"
                    } else {
                        strings.shareTargetSubtitle
                    },
                    color = if (totalSelected > 0) palette.accent else palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (totalSelected > 0) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }

        // Search + Filter Chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                enabled = !isSending,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.cancelBtn,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                },
                placeholder = {
                    Text(
                        text = strings.shareTargetSearchPlaceholder,
                        fontSize = 13.sp,
                        color = palette.textTertiary
                    )
                },
                textStyle = LocalTextStyle.current.copy(
                    fontSize = 14.sp,
                    textDirection = TextDirection.Content
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareFilterChip(
                    label = strings.shareTargetTabAll,
                    selected = filterTab == ShareTargetFilter.ALL,
                    onClick = { filterTab = ShareTargetFilter.ALL },
                    modifier = Modifier.weight(1f)
                )
                ShareFilterChip(
                    label = "${strings.shareTargetTabContacts} (${sendableContacts.size})",
                    selected = filterTab == ShareTargetFilter.CONTACTS,
                    onClick = { filterTab = ShareTargetFilter.CONTACTS },
                    modifier = Modifier.weight(1f)
                )
                ShareFilterChip(
                    label = "${strings.shareTargetTabGroups} (${sendableGroups.size})",
                    selected = filterTab == ShareTargetFilter.GROUPS,
                    onClick = { filterTab = ShareTargetFilter.GROUPS },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)

        // Recipients List
        if (!showContacts && !showGroups) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.shareTargetEmpty,
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (showContacts) {
                    item(key = "header_contacts") {
                        SectionHeader(title = strings.shareTargetTabContacts)
                    }
                    items(sendableContacts, key = { "c_${it.dropId}" }) { contact ->
                        val isSelected = contact.dropId in selectedContactIds
                        val displayTitle = if (contact.isSelfChat) strings.savedMessagesTitle else contact.alias
                        val subtitle = when {
                            contact.isSelfChat -> strings.savedMessagesSubtitle
                            contact.isVerified -> strings.peerVerifiedBadge
                            else -> strings.peerUnverifiedBadge
                        }
                        RecipientSelectRow(
                            title = displayTitle,
                            subtitle = subtitle,
                            seed = contact.dropId,
                            avatarBase64 = if (contact.isSelfChat) null else contact.avatarBase64,
                            isGroup = false,
                            isSavedMessages = contact.isSelfChat,
                            isVerified = contact.isVerified && !contact.isSelfChat,
                            selected = isSelected,
                            enabled = !isSending,
                            onToggle = {
                                haptics.tap()
                                selectedContactIds = if (isSelected) {
                                    selectedContactIds - contact.dropId
                                } else {
                                    selectedContactIds + contact.dropId
                                }
                            }
                        )
                    }
                }

                if (showGroups) {
                    item(key = "header_groups") {
                        SectionHeader(title = strings.shareTargetTabGroups)
                    }
                    items(sendableGroups, key = { "g_${it.id}" }) { group ->
                        val isSelected = group.id in selectedGroupIds
                        RecipientSelectRow(
                            title = group.name,
                            subtitle = "${group.members.size} ${strings.membersSuffix}",
                            seed = group.id,
                            avatarBase64 = null,
                            isGroup = true,
                            isSavedMessages = false,
                            isVerified = false,
                            selected = isSelected,
                            enabled = !isSending,
                            onToggle = {
                                haptics.tap()
                                selectedGroupIds = if (isSelected) {
                                    selectedGroupIds - group.id
                                } else {
                                    selectedGroupIds + group.id
                                }
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)

        // Bottom Preview, Protection Toggle, Caption & Send Dock
        Surface(
            color = palette.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (payload.mediaUris.isNotEmpty()) AppIcons.AttachFile else AppIcons.Chat,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (payload.mediaUris.isNotEmpty()) {
                                "${payload.mediaUris.size} ${strings.shareTargetItemsAttachedSuffix}"
                            } else {
                                strings.shareTargetTextPreviewLabel
                            },
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (payload.mediaUris.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (allowSave) palette.surfaceVariant else palette.connectedSoft)
                                .border(
                                    1.dp,
                                    if (allowSave) palette.divider else palette.connected.copy(alpha = 0.4f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = !isSending) {
                                    haptics.tap()
                                    allowSave = !allowSave
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (allowSave) palette.textSecondary else palette.connected,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (allowSave) strings.mediaAllowSaveChip else strings.mediaProtectedRamOnlyChip,
                                color = if (allowSave) palette.textSecondary else palette.connected,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (selectedLabels.isNotEmpty()) {
                    Text(
                        text = selectedLabels,
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = captionText,
                        onValueChange = { captionText = it },
                        enabled = !isSending,
                        maxLines = 3,
                        placeholder = {
                            Text(
                                text = strings.shareTargetCaptionPlaceholder,
                                fontSize = 13.sp,
                                color = palette.textTertiary
                            )
                        },
                        textStyle = LocalTextStyle.current.copy(
                            fontSize = 14.sp,
                            textDirection = TextDirection.Content
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = {
                            haptics.confirm()
                            onSend(selectedContactIds, selectedGroupIds, captionText, allowSave)
                        },
                        enabled = totalSelected > 0 && !isSending,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = Color.White
                        )
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = strings.shareTargetSendBtn,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (totalSelected > 0) {
                                    "${strings.shareTargetSendBtn} ($totalSelected)"
                                } else {
                                    strings.shareTargetSendBtn
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accentSoft else palette.surfaceVariant)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.divider,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    val palette = GhostTheme.colors
    Text(
        text = title.uppercase(),
        color = palette.textTertiary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun RecipientSelectRow(
    title: String,
    subtitle: String,
    seed: String,
    avatarBase64: String?,
    isGroup: Boolean,
    isSavedMessages: Boolean,
    isVerified: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val palette = GhostTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle)
            .background(if (selected) palette.accentSoft.copy(alpha = 0.45f) else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AvatarView(
            title = title,
            seed = seed,
            avatarBase64 = avatarBase64,
            isGroup = isGroup,
            isSavedMessages = isSavedMessages,
            isVerifiedRing = isVerified,
            size = 44.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = if (isVerified) palette.connected else palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) palette.accent else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (selected) palette.accent else palette.textTertiary,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
