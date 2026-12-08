package com.ghostkey.app.ui.screens.chats

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.ghostkey.app.ui.icons.ExtraIcons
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

private enum class FileTypeFilter { ALL, DOCS, ARCHIVES, AUDIO }

/**
 * Telegram-style in-app file browser inside [AttachmentPickerSheet]:
 * - Clickable horizontal breadcrumbs for subfolder navigation
 * - File-type filter chips (All, Docs, Archives, Audio)
 * - Top quick shortcuts: Internal Storage, GhostKey App Folder, Gallery, plus System picker
 * - Recent Files list with multi-select and full haptics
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

    var currentRoot by remember { mutableStateOf<File?>(null) }
    var currentDir by remember { mutableStateOf<File?>(null) }
    var rootLabel by remember { mutableStateOf<String?>(null) }
    var activeFilter by remember { mutableStateOf(FileTypeFilter.ALL) }

    val recentFiles by produceState<List<BrowsableFileItem>>(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) { loadRecentDocuments(context) }
    }

    val folderEntries by produceState<List<BrowsableFileItem>>(initialValue = emptyList(), currentDir) {
        val dir = currentDir
        value = if (dir == null) emptyList()
        else withContext(Dispatchers.IO) { listDirectoryContents(dir) }
    }

    val breadcrumbs = remember(currentRoot, currentDir, rootLabel) {
        val root = currentRoot
        val dir = currentDir
        if (root == null || dir == null) emptyList()
        else buildList {
            var cursor: File? = dir
            val segments = mutableListOf<Pair<String, File>>()
            while (cursor != null && cursor.absolutePath.startsWith(root.absolutePath)) {
                val label = if (cursor == root) (rootLabel ?: root.name) else cursor.name
                segments.add(label to cursor)
                if (cursor == root) break
                cursor = cursor.parentFile
            }
            addAll(segments.reversed())
        }
    }

    BackHandler(enabled = currentDir != null) {
        val parent = currentDir?.parentFile
        val root = currentRoot
        if (parent != null && root != null && parent.absolutePath.startsWith(root.absolutePath) && currentDir != root) {
            currentDir = parent
        } else {
            currentDir = null
            currentRoot = null
            rootLabel = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (currentDir != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    haptics.tap()
                    val parent = currentDir?.parentFile
                    val root = currentRoot
                    if (parent != null && root != null && parent.absolutePath.startsWith(root.absolutePath) && currentDir != root) {
                        currentDir = parent
                    } else {
                        currentDir = null
                        currentRoot = null
                        rootLabel = null
                    }
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backBtn, tint = palette.textPrimary)
                }

                LazyRow(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(end = 10.dp)
                ) {
                    itemsIndexed(breadcrumbs) { idx, (label, folder) ->
                        val isLast = idx == breadcrumbs.lastIndex
                        Text(
                            text = label,
                            color = if (isLast) palette.textPrimary else palette.accent,
                            fontSize = 14.sp,
                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !isLast) {
                                    haptics.tap()
                                    currentDir = folder
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        if (!isLast) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            FileFilterChipsRow(
                selected = activeFilter,
                onSelect = {
                    haptics.tick()
                    activeFilter = it
                }
            )
            HorizontalDivider(color = palette.divider)

            val filteredFolder = remember(folderEntries, activeFilter) {
                folderEntries.filter { it.isDirectory || matchesFileFilter(it, activeFilter) }
            }

            if (filteredFolder.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(strings.fileBrowserNoFiles, color = palette.textSecondary, fontSize = 14.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filteredFolder, key = { it.fileObj?.absolutePath ?: it.uri.toString() }) { entry ->
                        FileItemRow(
                            item = entry,
                            selectedIndex = selectedUris.indexOf(entry.uri),
                            onClick = {
                                if (entry.isDirectory && entry.fileObj != null) {
                                    haptics.tap()
                                    currentDir = entry.fileObj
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
            val filteredRecent = remember(recentFiles, activeFilter) {
                recentFiles.filter { matchesFileFilter(it, activeFilter) }
            }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item(key = "shortcut-system") {
                    FileShortcutRow(
                        title = strings.fileBrowserSystemPicker,
                        subtitle = strings.fileBrowserSystemSubtitle,
                        icon = AppIcons.AttachFile,
                        badgeBg = palette.accent,
                        onClick = {
                            haptics.tap()
                            onOpenSystemPicker()
                        }
                    )
                }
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
                                currentRoot = extRoot
                                currentDir = extRoot
                                rootLabel = strings.fileBrowserInternalStorage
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
                            val appRoot = context.getExternalFilesDir(null)
                            if (appRoot != null && appRoot.exists()) {
                                currentRoot = appRoot
                                currentDir = appRoot
                                rootLabel = strings.fileBrowserAppFolder
                            }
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

                item(key = "recent-header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceVariant.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = strings.fileBrowserRecentFiles,
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
                        )
                        FileFilterChipsRow(
                            selected = activeFilter,
                            onSelect = {
                                haptics.tick()
                                activeFilter = it
                            }
                        )
                    }
                }

                if (filteredRecent.isEmpty()) {
                    item(key = "recent-empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(strings.fileBrowserNoFiles, color = palette.textSecondary, fontSize = 13.sp)
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    onOpenSystemPicker()
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(AppIcons.AttachFile, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.fileBrowserSystemPicker, color = palette.textPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                } else {
                    items(filteredRecent, key = { it.uri.toString() }) { entry ->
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
private fun FileFilterChipsRow(
    selected: FileTypeFilter,
    onSelect: (FileTypeFilter) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val filters = listOf(
        FileTypeFilter.ALL to strings.fileFilterAll,
        FileTypeFilter.DOCS to strings.fileFilterDocs,
        FileTypeFilter.ARCHIVES to strings.fileFilterArchives,
        FileTypeFilter.AUDIO to strings.fileFilterAudio
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(filters) { (filter, label) ->
            val isSelected = filter == selected
            Surface(
                onClick = { onSelect(filter) },
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) palette.accent else palette.surfaceVariant
            ) {
                Text(
                    text = label,
                    color = if (isSelected) palette.accentText else palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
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
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textTertiary
        )
    }
}

@Composable
private fun FileItemRow(
    item: BrowsableFileItem,
    selectedIndex: Int,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isSelected = selectedIndex >= 0
    val ext = item.name.substringAfterLast('.', "").uppercase(Locale.US).take(4)
    val badgeColor = when {
        item.isDirectory -> Color(0xFF4BA3E3)
        ext == "PDF" -> Color(0xFFE05A47)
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
                Icon(ExtraIcons.Folder, contentDescription = null, tint = badgeColor, modifier = Modifier.size(22.dp))
            } else {
                Text(
                    text = ext.ifBlank { "•" },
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
                strings.folderLabel
            } else {
                "${formatBytes(item.sizeBytes, strings)} · ${formatShortDate(item.modifiedSec)}"
            }
            Text(
                text = detail,
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }

        if (item.isDirectory) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textTertiary
            )
        } else {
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

private fun matchesFileFilter(item: BrowsableFileItem, filter: FileTypeFilter): Boolean {
    if (filter == FileTypeFilter.ALL) return true
    val ext = item.name.substringAfterLast('.', "").lowercase(Locale.US)
    return when (filter) {
        FileTypeFilter.ALL -> true
        FileTypeFilter.DOCS -> ext in setOf("pdf", "doc", "docx", "txt", "md", "rtf", "csv", "xls", "xlsx", "ppt", "pptx")
        FileTypeFilter.ARCHIVES -> ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "apk")
        FileTypeFilter.AUDIO -> ext in setOf("mp3", "ogg", "wav", "m4a", "flac", "aac", "opus") || item.mimeType.startsWith("audio/")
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

private fun formatBytes(bytes: Long, strings: com.ghostkey.app.ui.strings.AppStrings): String = when {
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f %s", bytes / 1_048_576f, strings.unitMegabytes)
    bytes >= 1024 -> "${bytes / 1024} ${strings.unitKilobytes}"
    else -> "$bytes ${strings.unitBytes}"
}

private fun formatShortDate(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(epochSec * 1000L))
}
