package com.ghostkey.app.ui.screens.chats

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class BrowsableFileItem(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val modifiedSec: Long,
    val mimeType: String,
    val isDirectory: Boolean = false,
    val fileObj: File? = null
)

/**
 * Telegram-style in-app file browser inside [AttachmentPickerSheet]:
 * - Top quick shortcuts: Internal Storage, GhostKey App Folder, Gallery, plus optional Android fallback
 * - Recent Files list directly below (via MediaStore.Files + accessible directories) with multi-select
 * - Full subfolder navigation without leaving GhostKey
 */
@Composable
internal fun InAppFileBrowser(
    selectedUris: List<Uri>,
    onToggleSelectUri: (Uri) -> Unit,
    onSwitchToGallery: () -> Unit,
    onOpenSystemPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    var currentDir by remember { mutableStateOf<File?>(null) }
    var currentDirLabel by remember { mutableStateOf<String?>(null) }

    val recentFiles by produceState<List<BrowsableFileItem>>(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) { loadRecentDocuments(context) }
    }

    val folderEntries by produceState<List<BrowsableFileItem>>(initialValue = emptyList(), currentDir) {
        val dir = currentDir
        value = if (dir == null) emptyList()
        else withContext(Dispatchers.IO) { listDirectoryContents(dir) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (currentDir != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    haptics.tap()
                    val parent = currentDir?.parentFile
                    val rootStorage = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
                    if (parent != null && rootStorage != null && parent.absolutePath.startsWith(rootStorage.absolutePath) && currentDir != rootStorage) {
                        currentDir = parent
                        currentDirLabel = parent.name.ifBlank { strings.fileBrowserInternalStorage }
                    } else {
                        currentDir = null
                        currentDirLabel = null
                    }
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backBtn, tint = palette.textPrimary)
                }
                Text(
                    text = currentDirLabel ?: currentDir?.name.orEmpty(),
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = palette.divider)

            if (folderEntries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(strings.fileBrowserNoFiles, color = palette.textSecondary, fontSize = 14.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(folderEntries, key = { it.fileObj?.absolutePath ?: it.uri.toString() }) { entry ->
                        FileItemRow(
                            item = entry,
                            selectedIndex = selectedUris.indexOf(entry.uri),
                            onClick = {
                                if (entry.isDirectory && entry.fileObj != null) {
                                    haptics.tap()
                                    currentDir = entry.fileObj
                                    currentDirLabel = entry.name
                                } else {
                                    haptics.tick()
                                    onToggleSelectUri(entry.uri)
                                }
                            }
                        )
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item(key = "shortcut-internal") {
                    FileShortcutRow(
                        title = strings.fileBrowserInternalStorage,
                        subtitle = strings.fileBrowserInternalSubtitle,
                        icon = AppIcons.Memory,
                        badgeBg = Color(0xFF4BA3E3),
                        onClick = {
                            haptics.tap()
                            val extRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
                            if (extRoot != null && extRoot.exists()) {
                                currentDir = extRoot
                                currentDirLabel = strings.fileBrowserInternalStorage
                            }
                        }
                    )
                }
                item(key = "shortcut-app") {
                    FileShortcutRow(
                        title = strings.fileBrowserAppFolder,
                        subtitle = strings.fileBrowserAppSubtitle,
                        icon = AppIcons.Shield,
                        badgeBg = Color(0xFF52A87E),
                        onClick = {
                            haptics.tap()
                            val appRoot = context.getExternalFilesDir(null) ?: context.filesDir
                            currentDir = appRoot
                            currentDirLabel = strings.fileBrowserAppFolder
                        }
                    )
                }
                item(key = "shortcut-gallery") {
                    FileShortcutRow(
                        title = strings.fileBrowserGalleryShortcut,
                        subtitle = strings.fileBrowserGallerySubtitle,
                        icon = AppIcons.Image,
                        badgeBg = Color(0xFF8E74D6),
                        onClick = {
                            haptics.tap()
                            onSwitchToGallery()
                        }
                    )
                }
                item(key = "shortcut-system") {
                    FileShortcutRow(
                        title = strings.fileBrowserSystemPicker,
                        subtitle = strings.fileBrowserSystemSubtitle,
                        icon = AppIcons.AttachFile,
                        badgeBg = palette.textSecondary,
                        onClick = {
                            haptics.tap()
                            onOpenSystemPicker()
                        }
                    )
                }

                item(key = "recent-header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = strings.fileBrowserRecentFiles,
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (recentFiles.isEmpty()) {
                    item(key = "recent-empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(strings.fileBrowserNoFiles, color = palette.textSecondary, fontSize = 13.sp)
                        }
                    }
                } else {
                    items(recentFiles, key = { it.uri.toString() }) { entry ->
                        FileItemRow(
                            item = entry,
                            selectedIndex = selectedUris.indexOf(entry.uri),
                            onClick = {
                                haptics.tick()
                                onToggleSelectUri(entry.uri)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileShortcutRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeBg: Color,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FileItemRow(
    item: BrowsableFileItem,
    selectedIndex: Int,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val isSelected = selectedIndex >= 0
    val ext = item.name.substringAfterLast('.', "").uppercase(Locale.US).take(4)
    val badgeColor = when {
        item.isDirectory -> Color(0xFF4BA3E3)
        ext in setOf("PDF") -> Color(0xFFE05A47)
        ext in setOf("ZIP", "RAR", "7Z", "GZ", "TAR") -> Color(0xFFE09F3E)
        ext in setOf("DOC", "DOCX", "TXT", "MD") -> Color(0xFF3E8EDE)
        ext in setOf("MP3", "OGG", "WAV", "M4A", "FLAC") -> Color(0xFF8E74D6)
        else -> Color(0xFF52A87E)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) palette.selectionHighlight else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(badgeColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            if (item.isDirectory) {
                Icon(AppIcons.Save, contentDescription = null, tint = badgeColor, modifier = Modifier.size(20.dp))
            } else {
                Text(
                    text = ext.ifBlank { "FILE" },
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val detail = if (item.isDirectory) {
                "Folder"
            } else {
                "${formatBytes(item.sizeBytes)} · ${formatShortDate(item.modifiedSec)}"
            }
            Text(
                text = detail,
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }

        if (!item.isDirectory) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) palette.accent else Color.Transparent)
                    .border(1.5.dp, if (isSelected) palette.accent else palette.textTertiary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSelected,
                    enter = scaleIn(initialScale = 0.3f, animationSpec = GhostSprings.Bouncy) + fadeIn(),
                    exit = scaleOut(targetScale = 0.3f) + fadeOut()
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

private fun listDirectoryContents(dir: File): List<BrowsableFileItem> {
    val files = dir.listFiles()?.toList().orEmpty()
    return files
        .filter { !it.name.startsWith(".") }
        .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        .take(250)
        .map { file ->
            BrowsableFileItem(
                uri = Uri.fromFile(file),
                name = file.name,
                sizeBytes = file.length(),
                modifiedSec = file.lastModified() / 1000L,
                mimeType = "",
                isDirectory = file.isDirectory,
                fileObj = file
            )
        }
}

private fun loadRecentDocuments(context: Context): List<BrowsableFileItem> {
    val result = mutableListOf<BrowsableFileItem>()
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
        MediaStore.Files.getContentUri("external")
    }
    val projection = arrayOf(
        MediaStore.Files.FileColumns._ID,
        MediaStore.Files.FileColumns.DISPLAY_NAME,
        MediaStore.Files.FileColumns.SIZE,
        MediaStore.Files.FileColumns.DATE_MODIFIED,
        MediaStore.Files.FileColumns.MIME_TYPE
    )
    runCatching {
        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Files.FileColumns.SIZE} > 0",
            null,
            "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
            val modCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
            val mimeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
            while (cursor.moveToNext() && result.size < 80) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: continue
                if (name.startsWith(".")) continue
                val size = cursor.getLong(sizeCol)
                val modified = cursor.getLong(modCol)
                val mime = mimeCol.takeIf { it >= 0 }?.let(cursor::getString).orEmpty()
                result += BrowsableFileItem(
                    uri = ContentUris.withAppendedId(collection, id),
                    name = name,
                    sizeBytes = size,
                    modifiedSec = modified,
                    mimeType = mime
                )
            }
        }
    }
    if (result.isEmpty()) {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        downloads?.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }
            ?.sortedByDescending { it.lastModified() }
            ?.take(40)
            ?.forEach { f ->
                result += BrowsableFileItem(
                    uri = Uri.fromFile(f),
                    name = f.name,
                    sizeBytes = f.length(),
                    modifiedSec = f.lastModified() / 1000L,
                    mimeType = ""
                )
            }
    }
    return result
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576f)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

private fun formatShortDate(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(epochSec * 1000L))
}
