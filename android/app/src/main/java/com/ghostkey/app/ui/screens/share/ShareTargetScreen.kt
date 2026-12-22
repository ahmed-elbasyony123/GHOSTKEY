package com.ghostkey.app.ui.screens.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    ) -> Unit,
    initialSelectedContactIds: Set<String> = emptySet(),
    initialSelectedGroupIds: Set<String> = emptySet()
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isRtl = GhostTheme.isRtl
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()
    val inputBorder = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider
    val inputFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = inputBorder,
        focusedContainerColor = palette.background,
        unfocusedContainerColor = palette.background,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary
    )
    val previewThumb by produceState<Bitmap?>(initialValue = null, payload.mediaUris) {
        val firstUri = payload.mediaUris.firstOrNull()
        value = if (firstUri == null) null else withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(firstUri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()
        }
    }

    BackHandler(enabled = !isSending) {
        onDismiss()
    }

    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf(ShareTargetFilter.ALL) }
    var selectedContactIds by remember { mutableStateOf(initialSelectedContactIds) }
    var selectedGroupIds by remember { mutableStateOf(initialSelectedGroupIds) }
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
                val selectedLabel = if (isRtl) {
                    when {
                        totalSelected == 1 -> "محدد واحد"
                        totalSelected == 2 -> "محددان"
                        totalSelected in 3..10 -> "$totalSelected محددين"
                        else -> "$totalSelected محدداً"
                    }
                } else {
                    "$totalSelected ${strings.selectedCountSuffix}"
                }
                Text(
                    text = if (totalSelected > 0) {
                        selectedLabel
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
                colors = inputFieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareFilterChip(
                    label = "${strings.shareTargetTabAll} (${sendableContacts.size + sendableGroups.size})",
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
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 18.dp)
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
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, palette.background.copy(alpha = 0.96f))
                        )
                    )
            )
            }
        }

        HorizontalDivider(color = palette.divider, thickness = 1.dp)

        // Bottom Preview, Protection Toggle, Caption & Send Dock
        val attachedCountLabel = remember(payload.mediaUris.size, isRtl) {
            val n = payload.mediaUris.size
            if (isRtl) {
                when {
                    n == 1 -> "عنصر واحد جاهز للتشفير والإرسال"
                    n == 2 -> "عنصران جاهزان للتشفير والإرسال"
                    n in 3..10 -> "$n عناصر جاهزة للتشفير والإرسال"
                    else -> "$n عنصراً جاهزاً للتشفير والإرسال"
                }
            } else {
                if (n == 1) "1 item ready to encrypt & send" else "$n items ready to encrypt & send"
            }
        }
        Surface(
            color = if (palette.isDark) palette.surfaceElevated else palette.surface,
            shadowElevation = if (palette.isDark) 0.dp else 4.dp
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (payload.mediaUris.isNotEmpty()) {
                            Box(
                                modifier = Modifier.size(42.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.accentSoft)
                                        .border(0.75.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val thumb = previewThumb
                                    if (thumb != null) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = AppIcons.Image,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                if (payload.mediaUris.size > 1) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                            .border(1.5.dp, palette.surfaceVariant, CircleShape)
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${payload.mediaUris.size}",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else {
                            Icon(
                                imageVector = AppIcons.Chat,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = if (payload.mediaUris.isNotEmpty()) {
                                attachedCountLabel
                            } else {
                                strings.shareTargetTextPreviewLabel
                            },
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            lineHeight = 15.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (payload.mediaUris.isNotEmpty()) {
                        val isRamOnly = !allowSave
                        val activeGreen = if (palette.isDark) palette.connected else Color(0xFF15803D)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isRamOnly) palette.connectedSoft else palette.surfaceVariant)
                                .border(
                                    1.dp,
                                    if (isRamOnly) activeGreen.copy(alpha = 0.5f) else palette.divider,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !isSending) {
                                    haptics.tap()
                                    allowSave = !allowSave
                                }
                                .padding(horizontal = 9.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (isRamOnly) activeGreen else palette.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isRamOnly) strings.mediaProtectedRamOnlyChip else strings.mediaAllowSaveChip,
                                color = if (isRamOnly) activeGreen else palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            // Compact visual toggle pill so users immediately recognize interactivity
                            Box(
                                modifier = Modifier
                                    .size(width = 32.dp, height = 18.dp)
                                    .clip(CircleShape)
                                    .background(if (isRamOnly) activeGreen else palette.textTertiary.copy(alpha = 0.45f))
                                    .padding(3.dp),
                                contentAlignment = if (isRamOnly) Alignment.CenterEnd else Alignment.CenterStart
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = captionText,
                        onValueChange = { captionText = it },
                        enabled = !isSending,
                        maxLines = 2,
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
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.textSecondary.copy(alpha = 0.36f),
                            focusedContainerColor = if (palette.isDark) palette.background else Color.White,
                            unfocusedContainerColor = if (palette.isDark) palette.background else Color.White,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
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
                        ),
                        modifier = Modifier.heightIn(min = 52.dp)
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
        text = title,
        color = palette.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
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
    val verifiedTextColor = if (!palette.isDark && isVerified) Color(0xFF15803D) else palette.connected
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle)
            .background(
                if (selected) palette.accentSoft.copy(alpha = if (palette.isDark) 0.32f else 0.22f)
                else Color.Transparent
            )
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
            isVerifiedRing = false,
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
                color = if (isVerified) verifiedTextColor else palette.textSecondary,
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
