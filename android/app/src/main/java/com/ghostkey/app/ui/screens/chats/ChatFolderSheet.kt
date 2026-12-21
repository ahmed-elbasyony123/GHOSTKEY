package com.ghostkey.app.ui.screens.chats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.data.ChatFolder
import com.ghostkey.app.data.ChatFolderCodec
import com.ghostkey.app.data.ChatSummary
import com.ghostkey.app.ui.components.AvatarView
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme

@Composable
internal fun ChatFolderEditorSheet(
    existingFolder: ChatFolder?,
    allChats: List<ChatSummary>,
    initialSelectedIds: Set<String> = emptySet(),
    onSave: (name: String, chatIds: Set<String>) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    var folderName by remember(existingFolder) {
        mutableStateOf(existingFolder?.name ?: "")
    }
    var selectedChatIds by remember(existingFolder, initialSelectedIds) {
        mutableStateOf(existingFolder?.chatIds ?: initialSelectedIds)
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = if (existingFolder != null) strings.chatFoldersEditTitle else strings.chatFoldersCreateTitle,
        headerIcon = ExtraIcons.Folder,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        val cardBorder = if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.divider
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = folderName,
                onValueChange = { if (it.length <= ChatFolderCodec.MAX_FOLDER_NAME_LEN) folderName = it },
                label = { Text(strings.chatFoldersNameLabel) },
                placeholder = { Text(strings.chatFoldersNamePlaceholder, color = palette.textTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider,
                    focusedContainerColor = palette.background,
                    unfocusedContainerColor = palette.background,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.chatFoldersSelectChatsLabel,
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
                        text = "${selectedChatIds.size} ${strings.selectedCountSuffix}",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(0.75.dp, cardBorder, RoundedCornerShape(14.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (allChats.isEmpty()) {
                    Text(
                        text = strings.noChatsInFilterTitle,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                } else {
                    allChats.forEach { chat ->
                        val checked = chat.chatId in selectedChatIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.tick()
                                    selectedChatIds = if (checked) {
                                        selectedChatIds - chat.chatId
                                    } else {
                                        selectedChatIds + chat.chatId
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(
                                title = chat.title,
                                seed = chat.chatId,
                                avatarBase64 = chat.avatarBase64,
                                isGroup = chat.isGroup,
                                isSavedMessages = chat.isSelfChat,
                                isVerifiedRing = chat.isVerified,
                                size = 34.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = chat.title,
                                color = palette.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    haptics.tick()
                                    selectedChatIds = if (isChecked) {
                                        selectedChatIds + chat.chatId
                                    } else {
                                        selectedChatIds - chat.chatId
                                    }
                                }
                            )
                        }
                    }
                }
            }

            if (existingFolder != null && onDelete != null) {
                OutlinedButton(
                    onClick = {
                        haptics.heavy()
                        onDelete()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.error.copy(alpha = if (palette.isDark) 0.6f else 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.error.copy(alpha = 0.08f),
                        contentColor = palette.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(ExtraIcons.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.chatFoldersDeleteBtn, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            PrimaryActionButton(
                text = strings.saveBtn,
                enabled = folderName.trim().isNotEmpty(),
                onClick = {
                    haptics.confirm()
                    onSave(folderName.trim(), selectedChatIds)
                    onDismiss()
                }
            )
        }
    }
}

@Composable
internal fun ManageChatFoldersSheet(
    folders: List<ChatFolder>,
    onCreateNew: () -> Unit,
    onEditFolder: (ChatFolder) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    val isRtl = GhostTheme.isRtl
    fun formatFolderChatCount(count: Int): String = if (isRtl) {
        when {
            count == 0 -> "0 محادثات"
            count == 1 -> "محادثة واحدة"
            count == 2 -> "محادثتان"
            count in 3..10 -> "$count محادثات"
            else -> "$count محادثة"
        }
    } else {
        if (count == 1) "1 chat" else "$count chats"
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.chatFoldersTitle,
        headerIcon = ExtraIcons.Folder,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        val cardBorder = if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.divider
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (folders.isEmpty()) {
                Text(
                    text = strings.chatFoldersEmptyHint,
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(0.75.dp, cardBorder, RoundedCornerShape(14.dp))
                        .verticalScroll(rememberScrollState())
                ) {
                    folders.forEachIndexed { idx, folder ->
                        if (idx > 0) {
                            HorizontalDivider(color = palette.divider.copy(alpha = 0.55f), thickness = 0.6.dp)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tap()
                                    onEditFolder(folder)
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(ExtraIcons.Folder, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.name,
                                    color = palette.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatFolderChatCount(folder.chatIds.size),
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            IconButton(onClick = {
                                haptics.tap()
                                onEditFolder(folder)
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = {
                                haptics.heavy()
                                onDeleteFolder(folder.id)
                            }) {
                                Icon(ExtraIcons.DeleteOutline, contentDescription = null, tint = palette.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (folders.size < ChatFolderCodec.MAX_CHAT_FOLDERS) {
                PrimaryActionButton(
                    text = strings.chatFoldersNewBtn,
                    onClick = {
                        haptics.tap()
                        onCreateNew()
                    }
                )
            }
        }
    }
}

@Composable
internal fun AddToFolderSheet(
    folders: List<ChatFolder>,
    selectedChatIds: Set<String>,
    onToggleFolder: (folderId: String, include: Boolean) -> Unit,
    onCreateFolderWithSelected: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.chatFoldersAddToFolderAction,
        headerIcon = ExtraIcons.Folder,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (folders.isEmpty()) {
                Text(
                    text = strings.chatFoldersEmptyHint,
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(0.75.dp, palette.divider.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .verticalScroll(rememberScrollState())
                ) {
                    folders.forEachIndexed { idx, folder ->
                        if (idx > 0) {
                            HorizontalDivider(color = palette.divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                        }
                        val allIncluded = selectedChatIds.isNotEmpty() && selectedChatIds.all { it in folder.chatIds }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tick()
                                    onToggleFolder(folder.id, !allIncluded)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(ExtraIcons.Folder, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = folder.name,
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            if (allIncluded) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            if (folders.size < ChatFolderCodec.MAX_CHAT_FOLDERS) {
                FilledTonalButton(
                    onClick = {
                        haptics.tap()
                        onCreateFolderWithSelected()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.chatFoldersNewBtn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
