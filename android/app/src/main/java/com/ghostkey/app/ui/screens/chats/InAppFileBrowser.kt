package com.ghostkey.app.ui.screens.chats

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ghostkey.app.MainActivity
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal data class BrowsableFileItem(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val modifiedSec: Long,
    val mimeType: String,
    val isDirectory: Boolean = false,
    val fileObj: File? = null,
    val durationMs: Long = 0L
)

private enum class FileTypeFilter { ALL, DOCS, ARCHIVES, AUDIO }

private val DOC_EXTENSIONS = setOf(
    "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx",
    "odt", "odp", "ods", "txt", "md", "rtf", "csv",
    "json", "xml", "asc", "pgp", "key"
)
private val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "iso")
private val AUDIO_EXTENSIONS = setOf("mp3", "ogg", "wav", "m4a", "mp4a", "flac", "aac", "opus", "amr", "wma")
private val ALLOWED_ALL_EXTENSIONS = DOC_EXTENSIONS + ARCHIVE_EXTENSIONS + AUDIO_EXTENSIONS + setOf("apk")

private val JUNK_EXTENSIONS = setOf(
    "db", "db-wal", "db-shm", "nomedia", "tmp", "temp", "bak", "cache", "thumb", "thm", "ini", "cfg"
)

private fun isJunkOrSystemFile(name: String): Boolean {
    val lower = name.lowercase(Locale.US)
    if (lower.startsWith(".")) return true
    if (lower == "thumbs.db" || lower == "thumbnail.db" || lower.contains("thumbnail")) return true
    val ext = lower.substringAfterLast('.', "")
    if (ext in JUNK_EXTENSIONS || ext.startsWith("crypt")) return true
    return false
}

private fun isAudioFile(item: BrowsableFileItem): Boolean {
    if (item.isDirectory) return false
    val ext = item.name.substringAfterLast('.', "").lowercase(Locale.US)
    return ext in AUDIO_EXTENSIONS || item.mimeType.startsWith("audio/", ignoreCase = true)
}

private fun checkAllFilesAccess(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

private fun checkAudioAccess(context: Context): Boolean {
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
}

/**
 * Telegram-style in-app file browser inside [AttachmentPickerSheet]:
 * - Inline live search bar across Recent Files and any browsed subfolder
 * - Clickable horizontal breadcrumbs for subfolder navigation
 * - Clean file-type filter chips (All, Docs, Archives, Audio) excluding system/cache junk
 * - Telegram-style circular blue Play/Pause audio preview directly on every audio row
 * - Direct MediaStore Audio + SQL-filtered Docs/Archives + deep storage scan when granted
 */
@Composable
internal fun InAppFileBrowser(
    selectedUris: List<Uri>,
    onToggleSelectUri: (Uri) -> Unit,
    onSwitchToGallery: () -> Unit,
    onOpenSystemPicker: () -> Unit,
    modifier: Modifier = Modifier,
    previewRecentFiles: List<BrowsableFileItem>? = null,
    previewHasAllFilesAccess: Boolean? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    var currentRoot by remember { mutableStateOf<File?>(null) }
    var currentDir by remember { mutableStateOf<File?>(null) }
    var rootLabel by remember { mutableStateOf<String?>(null) }
    var activeFilter by remember { mutableStateOf(FileTypeFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    var hasAllFilesAccess by remember { mutableStateOf(previewHasAllFilesAccess ?: checkAllFilesAccess()) }
    var hasAudioAccess by remember { mutableStateOf(checkAudioAccess(context)) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    // Telegram-style in-row Audio Preview Player
    var playingUri by remember { mutableStateOf<Uri?>(null) }
    var isAudioPlaying by remember { mutableStateOf(false) }
    var audioProgress by remember { mutableFloatStateOf(0f) }
    var audioPosMs by remember { mutableIntStateOf(0) }
    var audioDurMs by remember { mutableIntStateOf(0) }
    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopAudioPreview() {
        runCatching {
            mediaPlayerRef.value?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayerRef.value = null
        playingUri = null
        isAudioPlaying = false
        audioProgress = 0f
        audioPosMs = 0
        audioDurMs = 0
    }

    fun toggleAudioPreview(item: BrowsableFileItem) {
        if (playingUri == item.uri) {
            val mp = mediaPlayerRef.value
            if (mp != null) {
                runCatching {
                    if (mp.isPlaying) {
                        mp.pause()
                        isAudioPlaying = false
                    } else {
                        mp.start()
                        isAudioPlaying = true
                    }
                }
                return
            }
        }
        stopAudioPreview()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(context, item.uri)
                prepare()
                setOnCompletionListener {
                    isAudioPlaying = false
                    audioProgress = 0f
                    audioPosMs = 0
                }
                start()
            }
            mediaPlayerRef.value = mp
            playingUri = item.uri
            isAudioPlaying = true
            audioDurMs = mp.duration.coerceAtLeast(0)
            audioPosMs = 0
            audioProgress = 0f
        }.onFailure {
            stopAudioPreview()
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopAudioPreview() }
    }

    LaunchedEffect(playingUri, isAudioPlaying) {
        while (playingUri != null && isAudioPlaying) {
            val mp = mediaPlayerRef.value
            if (mp != null) {
                runCatching {
                    val dur = mp.duration.coerceAtLeast(1)
                    val pos = mp.currentPosition.coerceIn(0, dur)
                    audioDurMs = dur
                    audioPosMs = pos
                    audioProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
            }
            delay(180L)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = previewHasAllFilesAccess ?: checkAllFilesAccess()
                hasAudioAccess = checkAudioAccess(context)
                reloadNonce++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioAccess = granted || checkAudioAccess(context)
        reloadNonce++
    }

    fun requestAudioPermission() {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        audioPermissionLauncher.launch(perm)
    }

    fun openAllFilesAccessSettings() {
        MainActivity.isExternalPickerActive = true
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    val recentFiles by produceState<List<BrowsableFileItem>>(
        initialValue = previewRecentFiles ?: emptyList(),
        hasAllFilesAccess,
        hasAudioAccess,
        reloadNonce,
        previewRecentFiles
    ) {
        value = previewRecentFiles ?: withContext(Dispatchers.IO) {
            loadRecentDocuments(context, hasAllFilesAccess, hasAudioAccess)
        }
    }

    val folderEntries by produceState<List<BrowsableFileItem>>(
        initialValue = emptyList(),
        currentDir,
        hasAllFilesAccess,
        reloadNonce
    ) {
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

    val cleanQuery = searchQuery.trim().lowercase(Locale.US)

    Column(modifier = modifier.fillMaxSize()) {
        // Inline Search Input (always 1-tap accessible like Telegram's search field)
        FileSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = strings.searchFilesPlaceholder
        )

        if (currentDir != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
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

            val filteredFolder = remember(folderEntries, activeFilter, cleanQuery) {
                folderEntries.filter { entry ->
                    val matchesType = entry.isDirectory || matchesFileFilter(entry, activeFilter)
                    val matchesSearch = cleanQuery.isEmpty() || entry.name.lowercase(Locale.US).contains(cleanQuery)
                    matchesType && matchesSearch
                }
            }

            if (filteredFolder.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(strings.fileBrowserNoFiles, color = palette.textSecondary, fontSize = 14.sp)
                        if (!hasAllFilesAccess) {
                            Button(
                                onClick = {
                                    haptics.tap()
                                    openAllFilesAccessSettings()
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(strings.allowAllFilesBtn, fontSize = 13.sp)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filteredFolder, key = { it.fileObj?.absolutePath ?: it.uri.toString() }) { entry ->
                        val isThisPlaying = playingUri == entry.uri && isAudioPlaying
                        val isThisActive = playingUri == entry.uri
                        FileItemRow(
                            item = entry,
                            selectedIndex = selectedUris.indexOf(entry.uri),
                            isAudioPlaying = isThisPlaying,
                            audioProgress = if (isThisActive) audioProgress else 0f,
                            audioPosMs = if (isThisActive) audioPosMs else 0,
                            audioDurMs = if (isThisActive && audioDurMs > 0) audioDurMs else entry.durationMs.toInt(),
                            onToggleAudioPlay = {
                                haptics.tap()
                                toggleAudioPreview(entry)
                            },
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
            val filteredRecent = remember(recentFiles, activeFilter, cleanQuery) {
                recentFiles.filter { item ->
                    matchesFileFilter(item, activeFilter) &&
                        (cleanQuery.isEmpty() || item.name.lowercase(Locale.US).contains(cleanQuery))
                }
            }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (cleanQuery.isEmpty()) {
                    item(key = "shortcut-internal") {
                        FileShortcutRow(
                            title = strings.fileBrowserInternalStorage,
                            subtitle = strings.fileBrowserInternalSubtitle,
                            icon = AppIcons.Memory,
                            badgeBg = Color(0xFF4BA3E3),
                            onClick = {
                                haptics.tap()
                                if (!hasAllFilesAccess) {
                                    openAllFilesAccessSettings()
                                } else {
                                    val extRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
                                    if (extRoot != null && extRoot.exists()) {
                                        currentRoot = extRoot
                                        currentDir = extRoot
                                        rootLabel = strings.fileBrowserInternalStorage
                                    }
                                }
                            }
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = palette.divider.copy(alpha = 0.55f),
                            modifier = Modifier.padding(start = 72.dp)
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
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = palette.divider.copy(alpha = 0.55f),
                            modifier = Modifier.padding(start = 72.dp)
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
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = palette.divider.copy(alpha = 0.55f),
                            modifier = Modifier.padding(start = 72.dp)
                        )
                    }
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
                }

                item(key = "recent-header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceVariant.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.fileBrowserRecentFiles,
                                color = palette.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (selectedUris.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.accentSoft)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "${selectedUris.size} ${strings.selectedCountSuffix}",
                                        color = palette.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        FileFilterChipsRow(
                            selected = activeFilter,
                            onSelect = { filter ->
                                haptics.tick()
                                activeFilter = filter
                                if (filter == FileTypeFilter.AUDIO && !hasAudioAccess) {
                                    requestAudioPermission()
                                }
                            }
                        )
                    }
                }

                val needsAudioPermission = activeFilter == FileTypeFilter.AUDIO && !hasAudioAccess
                val needsAllFilesPermission = (activeFilter == FileTypeFilter.DOCS || activeFilter == FileTypeFilter.ARCHIVES || activeFilter == FileTypeFilter.ALL) && !hasAllFilesAccess

                if (filteredRecent.isEmpty()) {
                    item(key = "recent-empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when {
                                needsAudioPermission -> {
                                    Text(
                                        text = strings.allowAudioRationale,
                                        color = palette.textSecondary,
                                        fontSize = 13.sp
                                    )
                                    Button(
                                        onClick = {
                                            haptics.tap()
                                            requestAudioPermission()
                                        },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(strings.allowAudioAccessBtn, fontSize = 13.sp)
                                    }
                                }
                                needsAllFilesPermission -> {
                                    Text(
                                        text = strings.allowAllFilesRationale,
                                        color = palette.textSecondary,
                                        fontSize = 13.sp
                                    )
                                    Button(
                                        onClick = {
                                            haptics.tap()
                                            openAllFilesAccessSettings()
                                        },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(strings.allowAllFilesBtn, fontSize = 13.sp)
                                    }
                                }
                                else -> {
                                    Text(strings.fileBrowserNoFiles, color = palette.textSecondary, fontSize = 13.sp)
                                }
                            }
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
                    if (needsAudioPermission) {
                        item(key = "audio-banner") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.accentSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = strings.allowAudioRationale,
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(onClick = {
                                        haptics.tap()
                                        requestAudioPermission()
                                    }) {
                                        Text(strings.allowAudioAccessBtn, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    } else if (needsAllFilesPermission && filteredRecent.size < 8) {
                        item(key = "all-files-banner") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.accentSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = strings.allowAllFilesRationale,
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(onClick = {
                                        haptics.tap()
                                        openAllFilesAccessSettings()
                                    }) {
                                        Text(strings.allowAllFilesBtn, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }

                    items(filteredRecent, key = { it.uri.toString() }) { entry ->
                        val isThisPlaying = playingUri == entry.uri && isAudioPlaying
                        val isThisActive = playingUri == entry.uri
                        FileItemRow(
                            item = entry,
                            selectedIndex = selectedUris.indexOf(entry.uri),
                            isAudioPlaying = isThisPlaying,
                            audioProgress = if (isThisActive) audioProgress else 0f,
                            audioPosMs = if (isThisActive) audioPosMs else 0,
                            audioDurMs = if (isThisActive && audioDurMs > 0) audioDurMs else entry.durationMs.toInt(),
                            onToggleAudioPlay = {
                                haptics.tap()
                                toggleAudioPreview(entry)
                            },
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
private fun FileSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String
) {
    val palette = GhostTheme.colors
    val barBorder = if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.divider.copy(alpha = 0.85f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceVariant)
            .border(1.dp, barBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.textTertiary,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    textDirection = TextDirection.Content
                ),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") }
            )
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
            val chipBorder = if (isSelected) null else BorderStroke(
                1.dp,
                if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.divider.copy(alpha = 0.85f)
            )
            Surface(
                onClick = { onSelect(filter) },
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) palette.accent else palette.surfaceVariant,
                border = chipBorder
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
    isAudioPlaying: Boolean = false,
    audioProgress: Float = 0f,
    audioPosMs: Int = 0,
    audioDurMs: Int = 0,
    onToggleAudioPlay: () -> Unit = {},
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isSelected = selectedIndex >= 0
    val isAudio = isAudioFile(item)
    val ext = item.name.substringAfterLast('.', "").uppercase(Locale.US).take(4)
    val badgeColor = when {
        item.isDirectory -> Color(0xFF4BA3E3)
        ext == "PDF" -> Color(0xFFE05A47)
        ext in setOf("PPT", "PPTX", "ODP") -> Color(0xFFD9643A)
        ext in setOf("ZIP", "RAR", "7Z", "GZ", "TAR", "TGZ", "ISO") -> Color(0xFFE09F3E)
        ext in setOf("DOC", "DOCX", "TXT", "MD", "XLS", "XLSX", "ODT", "ODS") -> Color(0xFF3E8EDE)
        isAudio -> palette.accent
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
        if (isAudio) {
            // Telegram-style circular blue Play/Pause preview button with progress ring
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable(onClick = onToggleAudioPlay),
                contentAlignment = Alignment.Center
            ) {
                if (audioProgress > 0f) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.85f),
                            startAngle = -90f,
                            sweepAngle = audioProgress * 360f,
                            useCenter = false,
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                Icon(
                    imageVector = if (isAudioPlaying) AppIcons.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isAudioPlaying) strings.mediaViewerPause else strings.mediaViewerPlay,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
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
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            val dotIdx = if (!item.isDirectory) item.name.lastIndexOf('.') else -1
            val hasExt = dotIdx in 1 until item.name.length - 1 && item.name.length - dotIdx <= 6
            val baseName = if (hasExt) item.name.substring(0, dotIdx) else item.name
            val extPart = if (hasExt) item.name.substring(dotIdx) else ""
            val isRtlName = baseName.any { ch ->
                val dir = Character.getDirectionality(ch)
                dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
            }
            if (isRtlName && extPart.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = baseName.trimEnd('.'),
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    CompositionLocalProvider(
                        LocalLayoutDirection provides LayoutDirection.Ltr
                    ) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = palette.surfaceVariant,
                            border = BorderStroke(0.5.dp, palette.divider.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = extPart,
                                color = palette.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = item.name,
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val detail = when {
                item.isDirectory -> strings.folderLabel
                isAudio && audioDurMs > 0 -> {
                    val durLabel = if (isAudioPlaying || audioPosMs > 0) {
                        "${formatDurationMs(audioPosMs)} / ${formatDurationMs(audioDurMs)}"
                    } else {
                        formatDurationMs(audioDurMs)
                    }
                    "$durLabel · ${formatBytes(item.sizeBytes, strings)}"
                }
                else -> "${formatBytes(item.sizeBytes, strings)} · ${formatShortDate(item.modifiedSec, GhostTheme.isRtl)}"
            }
            Text(
                text = detail,
                color = if (isAudio && isAudioPlaying) palette.accent else palette.textSecondary,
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
    if (isJunkOrSystemFile(item.name)) return false
    val ext = item.name.substringAfterLast('.', "").lowercase(Locale.US)
    return when (filter) {
        FileTypeFilter.ALL -> ext in ALLOWED_ALL_EXTENSIONS || item.mimeType.startsWith("audio/", ignoreCase = true)
        FileTypeFilter.DOCS -> ext in DOC_EXTENSIONS
        FileTypeFilter.ARCHIVES -> ext in ARCHIVE_EXTENSIONS
        FileTypeFilter.AUDIO -> ext in AUDIO_EXTENSIONS || item.mimeType.startsWith("audio/", ignoreCase = true)
    }
}

private fun listDirectoryContents(dir: File): List<BrowsableFileItem> {
    val files = dir.listFiles()?.toList().orEmpty()
    return files
        .filter { f -> !f.name.startsWith(".") && (f.isDirectory || !isJunkOrSystemFile(f.name)) }
        .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        .take(350)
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

private fun loadRecentDocuments(
    context: Context,
    hasAllFilesAccess: Boolean,
    hasAudioAccess: Boolean
): List<BrowsableFileItem> {
    val merged = linkedMapOf<String, BrowsableFileItem>()

    fun addItem(item: BrowsableFileItem) {
        if (isJunkOrSystemFile(item.name)) return
        val dedupeKey = "${item.name.lowercase(Locale.US)}|${item.sizeBytes}"
        if (dedupeKey !in merged) merged[dedupeKey] = item
    }

    // 1. Direct filesystem scan across external storage (skipping .hidden and Android/data|obb cache)
    if (hasAllFilesAccess) {
        val extRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        val appDir = context.getExternalFilesDir(null)
        val scanned = mutableListOf<File>()

        fun walkClean(dir: File, depth: Int) {
            if (depth > 4 || !dir.exists() || !dir.isDirectory) return
            dir.listFiles()?.forEach { f ->
                val lower = f.name.lowercase(Locale.US)
                if (lower.startsWith(".") || lower == "thumbnails" || lower == "cache" || lower == "obb" || lower == "data") {
                    return@forEach
                }
                if (f.isDirectory) {
                    walkClean(f, depth + 1)
                } else if (f.isFile && f.length() > 0L && !isJunkOrSystemFile(f.name)) {
                    val ext = lower.substringAfterLast('.', "")
                    if (ext in ALLOWED_ALL_EXTENSIONS) {
                        scanned.add(f)
                    }
                }
            }
        }

        extRoot?.let { walkClean(it, 0) }
        appDir?.let { walkClean(it, 0) }
        scanned.sortedByDescending { it.lastModified() }.take(300).forEach { f ->
            addItem(
                BrowsableFileItem(
                    uri = Uri.fromFile(f),
                    name = f.name,
                    sizeBytes = f.length(),
                    modifiedSec = f.lastModified() / 1000L,
                    mimeType = "",
                    fileObj = f
                )
            )
        }
    }

    // 2. Direct MediaStore.Audio query (works on Android 13+ as soon as READ_MEDIA_AUDIO is granted)
    if (hasAudioAccess) {
        val audioCollection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val audioProj = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DURATION
        )
        runCatching {
            context.contentResolver.query(
                audioCollection,
                audioProj,
                "${MediaStore.Audio.Media.SIZE} > 0",
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                var count = 0
                while (cursor.moveToNext() && count < 120) {
                    val name = cursor.getString(nameCol) ?: continue
                    if (isJunkOrSystemFile(name)) continue
                    addItem(
                        BrowsableFileItem(
                            uri = ContentUris.withAppendedId(audioCollection, cursor.getLong(idCol)),
                            name = name,
                            sizeBytes = cursor.getLong(sizeCol),
                            modifiedSec = cursor.getLong(modCol),
                            mimeType = mimeCol.takeIf { it >= 0 }?.let(cursor::getString).orEmpty(),
                            durationMs = durCol.takeIf { it >= 0 }?.let(cursor::getLong) ?: 0L
                        )
                    )
                    count++
                }
            }
        }
    }

    // 3. Targeted SQL MediaStore.Files query strictly for known document/archive extensions (never wastes rows on .crypt14 / .db / thumbnails)
    val filesCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
        MediaStore.Files.getContentUri("external")
    }
    val filesProj = arrayOf(
        MediaStore.Files.FileColumns._ID,
        MediaStore.Files.FileColumns.DISPLAY_NAME,
        MediaStore.Files.FileColumns.SIZE,
        MediaStore.Files.FileColumns.DATE_MODIFIED,
        MediaStore.Files.FileColumns.MIME_TYPE
    )
    val targetExts = DOC_EXTENSIONS + ARCHIVE_EXTENSIONS
    val extLikes = targetExts.joinToString(" OR ") { ext ->
        "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.$ext'"
    }
    val selection = "${MediaStore.Files.FileColumns.SIZE} > 0 AND ($extLikes)"
    runCatching {
        context.contentResolver.query(
            filesCollection,
            filesProj,
            selection,
            null,
            "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
            val modCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
            val mimeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
            var count = 0
            while (cursor.moveToNext() && count < 150) {
                val name = cursor.getString(nameCol) ?: continue
                if (isJunkOrSystemFile(name)) continue
                addItem(
                    BrowsableFileItem(
                        uri = ContentUris.withAppendedId(filesCollection, cursor.getLong(idCol)),
                        name = name,
                        sizeBytes = cursor.getLong(sizeCol),
                        modifiedSec = cursor.getLong(modCol),
                        mimeType = mimeCol.takeIf { it >= 0 }?.let(cursor::getString).orEmpty()
                    )
                )
                count++
            }
        }
    }

    return merged.values.sortedByDescending { it.modifiedSec }.take(300)
}

private fun formatDurationMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}

private fun formatBytes(bytes: Long, strings: com.ghostkey.app.ui.strings.AppStrings): String = when {
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f %s", bytes / 1_048_576f, strings.unitMegabytes)
    bytes >= 1024 -> "${bytes / 1024} ${strings.unitKilobytes}"
    else -> "$bytes ${strings.unitBytes}"
}

private fun formatShortDate(epochSec: Long, isRtl: Boolean): String {
    if (epochSec <= 0L) return ""
    val date = Date(epochSec * 1000L)
    if (!isRtl) {
        return SimpleDateFormat("MMM d", Locale.US).format(date)
    }
    val cal = Calendar.getInstance().apply { time = date }
    val arMonths = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val month = arMonths[cal.get(Calendar.MONTH).coerceIn(0, 11)]
    return "$day $month"
}
