package com.ghostkey.app.ui.screens.chats

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.border
import com.ghostkey.app.MainActivity
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.deleteTemporaryCameraMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_MEDIA_SELECTION = 10

private enum class AttachmentSheetMode { GALLERY, FILES }

private data class GalleryAsset(
    val uri: Uri,
    val mimeType: String,
    val displayName: String,
    val album: String,
    val dateAdded: Long
) {
    val isVideo: Boolean get() = mimeType.startsWith("video/")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentPickerSheet(
    onDismiss: () -> Unit,
    onSendMedia: (List<Uri>) -> Unit,
    canShareContacts: Boolean,
    canCreatePoll: Boolean = true,
    onOpenFiles: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenPoll: () -> Unit
) {
    val context = LocalContext.current
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    var hasMediaAccess by remember { mutableStateOf(hasMediaAccess(context)) }
    var assets by remember { mutableStateOf<List<GalleryAsset>>(emptyList()) }
    var selectedUris by remember { mutableStateOf(emptyList<Uri>()) }
    var selectedAlbum by remember { mutableStateOf(strings.attachmentAllMedia) }
    var albumMenuExpanded by remember { mutableStateOf(false) }
    var sheetMode by remember { mutableStateOf(AttachmentSheetMode.GALLERY) }
    var showCamera by remember { mutableStateOf(false) }
    var showSelectionLimit by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_MEDIA_SELECTION)
    ) { picked ->
        if (picked.isNotEmpty()) selectedUris = picked.take(MAX_MEDIA_SELECTION)
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasMediaAccess = result.values.any { it }
        if (!hasMediaAccess && sheetMode == AttachmentSheetMode.GALLERY) {
            MainActivity.isExternalPickerActive = true
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        showCamera = granted
        cameraError = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasMediaAccess) {
            mediaPermissionLauncher.launch(mediaPermissions())
        }
    }

    LaunchedEffect(hasMediaAccess) {
        assets = if (hasMediaAccess) withContext(Dispatchers.IO) {
            loadGalleryAssets(context)
        } else {
            emptyList()
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = {
            selectedUris.forEach(::deleteTemporaryCameraMedia)
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = palette.surface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = palette.textTertiary.copy(alpha = 0.6f)
            )
        }
    ) {
        if (showCamera) {
            InAppCameraPanel(
                onBack = { showCamera = false },
                onCaptured = { uri ->
                    if (selectedUris.size < MAX_MEDIA_SELECTION) {
                        selectedUris = selectedUris + uri
                        showSelectionLimit = false
                    } else {
                        deleteTemporaryCameraMedia(uri)
                        showSelectionLimit = true
                    }
                    showCamera = false
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (sheetMode == AttachmentSheetMode.FILES) {
                        Text(
                            text = strings.attachmentFiles,
                            color = palette.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        Box {
                            TextButton(onClick = { albumMenuExpanded = true }) {
                                Text(
                                    selectedAlbum,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = palette.textSecondary
                                )
                            }
                            DropdownMenu(
                                expanded = albumMenuExpanded,
                                onDismissRequest = { albumMenuExpanded = false },
                                modifier = Modifier.background(palette.surface)
                            ) {
                                val albumOptions = remember(assets, strings.attachmentAllMedia) {
                                    listOf(strings.attachmentAllMedia, strings.attachmentPhotos, strings.attachmentVideos) +
                                        assets.map { it.album }.filter(String::isNotBlank).distinct().sorted()
                                }
                                albumOptions.distinct().forEach { album ->
                                    DropdownMenuItem(
                                        text = { Text(album, color = palette.textPrimary) },
                                        onClick = {
                                            selectedAlbum = album
                                            albumMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (selectedUris.isNotEmpty()) {
                        Text(
                            "${selectedUris.size} ${strings.attachmentSelectedSuffix}",
                            color = palette.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                if (cameraError) {
                    Text(
                        strings.attachmentCameraPermission,
                        color = palette.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                AnimatedVisibility(
                    visible = selectedUris.isNotEmpty(),
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                ) {
                    SelectedMediaStrip(
                        uris = selectedUris,
                        onMove = { from, to ->
                            if (to in selectedUris.indices) {
                                selectedUris = selectedUris.toMutableList().apply {
                                    add(to, removeAt(from))
                                }
                            }
                        },
                        onRemove = { uri ->
                            deleteTemporaryCameraMedia(uri)
                            selectedUris = selectedUris - uri
                        }
                    )
                }

                val visibleAssets = remember(assets, selectedAlbum, strings) {
                    when (selectedAlbum) {
                        strings.attachmentPhotos -> assets.filterNot(GalleryAsset::isVideo)
                        strings.attachmentVideos -> assets.filter(GalleryAsset::isVideo)
                        strings.attachmentAllMedia -> assets
                        else -> assets.filter { it.album == selectedAlbum }
                    }
                }

                AnimatedContent(
                    targetState = sheetMode,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    label = "AttachmentTabSwitch"
                ) { mode ->
                    if (mode == AttachmentSheetMode.FILES) {
                        InAppFileBrowser(
                            selectedUris = selectedUris,
                            onToggleSelectUri = { uri ->
                                if (uri in selectedUris) {
                                    selectedUris = selectedUris - uri
                                } else if (selectedUris.size < MAX_MEDIA_SELECTION) {
                                    selectedUris = selectedUris + uri
                                    showSelectionLimit = false
                                } else {
                                    showSelectionLimit = true
                                }
                            },
                            onSwitchToGallery = { sheetMode = AttachmentSheetMode.GALLERY },
                            onOpenSystemPicker = onOpenFiles
                        )
                    } else if (visibleAssets.isEmpty() && !hasMediaAccess) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                strings.attachmentPermissionRationale,
                                color = palette.textSecondary,
                                fontSize = 14.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            TextButton(
                                onClick = {
                                    MainActivity.isExternalPickerActive = true
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                }
                            ) {
                                Text(strings.attachmentUsePhotoPicker, color = palette.accent)
                            }
                        }
                    } else if (visibleAssets.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(strings.attachmentNoMedia, color = palette.textSecondary, fontSize = 14.sp)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(3.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            item(key = "camera-tile") {
                                CameraTile(
                                    onClick = {
                                        cameraError = false
                                        if (ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.CAMERA
                                            ) == PackageManager.PERMISSION_GRANTED
                                        ) {
                                            showCamera = true
                                        } else {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    }
                                )
                            }
                            items(visibleAssets, key = { it.uri.toString() }) { asset ->
                                val selectedIndex = selectedUris.indexOf(asset.uri)
                                MediaGridTile(
                                    asset = asset,
                                    selectedIndex = selectedIndex,
                                    onClick = {
                                        if (selectedIndex >= 0) {
                                            selectedUris = selectedUris - asset.uri
                                        } else if (selectedUris.size < MAX_MEDIA_SELECTION) {
                                            selectedUris = selectedUris + asset.uri
                                            showSelectionLimit = false
                                        } else {
                                            showSelectionLimit = true
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                if (showSelectionLimit) {
                    Text(
                        strings.attachmentSelectionLimit,
                        color = palette.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                AnimatedVisibility(
                    visible = selectedUris.isNotEmpty(),
                    enter = expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(150)) + fadeOut(tween(120))
                ) {
                    val haptics = rememberGhostHaptics()
                    Button(
                        onClick = {
                            haptics.confirm()
                            val uris = selectedUris
                            selectedUris = emptyList()
                            onSendMedia(uris)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.accentText
                        )
                    ) {
                        Text("${strings.attachmentSend} (${selectedUris.size})", fontWeight = FontWeight.SemiBold)
                    }
                }

                AttachmentActionRow(
                    activeMode = sheetMode,
                    onGallery = {
                        sheetMode = AttachmentSheetMode.GALLERY
                        selectedAlbum = strings.attachmentAllMedia
                    },
                    onFiles = { sheetMode = AttachmentSheetMode.FILES },
                    onContacts = onOpenContacts,
                    canShareContacts = canShareContacts,
                    canCreatePoll = canCreatePoll,
                    onVoice = onOpenVoice,
                    onPoll = onOpenPoll
                )
            }
        }
    }
}

@Composable
private fun AttachmentActionRow(
    activeMode: AttachmentSheetMode,
    onGallery: () -> Unit,
    onFiles: () -> Unit,
    onContacts: () -> Unit,
    canShareContacts: Boolean,
    canCreatePoll: Boolean,
    onVoice: () -> Unit,
    onPoll: () -> Unit
) {
    val strings = GhostTheme.strings
    val palette = GhostTheme.colors
    Surface(color = palette.surfaceVariant.copy(alpha = 0.65f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AttachmentAction(strings.attachmentGallery, AppIcons.Image, onGallery, active = activeMode == AttachmentSheetMode.GALLERY, modifier = Modifier.weight(1f))
            AttachmentAction(strings.attachmentFiles, AppIcons.AttachFile, onFiles, active = activeMode == AttachmentSheetMode.FILES, modifier = Modifier.weight(1f))
            AttachmentAction(strings.attachmentContacts, AppIcons.PersonAdd, onContacts, enabled = canShareContacts, modifier = Modifier.weight(1f))
            AttachmentAction(strings.attachmentVoice, AppIcons.Mic, onVoice, modifier = Modifier.weight(1f))
            if (canCreatePoll) {
                AttachmentAction(strings.attachmentPolls, AppIcons.PollChart, onPoll, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AttachmentAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressBounce(interactionSource, pressedScale = 0.90f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, interactionSource = interactionSource, indication = null) {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    when {
                        active -> palette.accent
                        enabled -> palette.accent.copy(alpha = 0.13f)
                        else -> palette.textTertiary.copy(alpha = 0.10f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = when {
                    active -> palette.accentText
                    enabled -> palette.accent
                    else -> palette.textTertiary
                },
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            label,
            color = when {
                active -> palette.accent
                enabled -> palette.textPrimary
                else -> palette.textTertiary
            },
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CameraTile(onClick: () -> Unit) {
    val palette = GhostTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.CameraAlt, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
            }
            Text(GhostTheme.strings.attachmentPhotoMode, color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun MediaGridTile(
    asset: GalleryAsset,
    selectedIndex: Int,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    val isSelected = selectedIndex >= 0
    val tileScale by animateFloatAsState(
        targetValue = if (isSelected) 0.91f else 1f,
        animationSpec = GhostSprings.Bouncy,
        label = "MediaTileScale"
    )
    val tileCorner by animateDpAsState(
        targetValue = if (isSelected) 12.dp else 6.dp,
        animationSpec = GhostSprings.snappy(),
        label = "MediaTileCorner"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (isSelected) palette.accent else Color.Black.copy(alpha = 0.28f),
        animationSpec = tween(180),
        label = "MediaBadgeBg"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(RoundedCornerShape(tileCorner))
            .clickable {
                haptics.tick()
                onClick()
            }
    ) {
        MediaThumbnail(asset.uri, asset.isVideo, Modifier.fillMaxSize())
        if (asset.isVideo) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp),
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).size(14.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(badgeBg)
                .border(
                    width = 1.5.dp,
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.9f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = isSelected,
                enter = scaleIn(initialScale = 0.3f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(120)),
                exit = scaleOut(targetScale = 0.3f) + fadeOut(tween(100))
            ) {
                if (selectedIndex >= 0) {
                    Text("${selectedIndex + 1}", color = palette.accentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SelectedMediaStrip(
    uris: List<Uri>,
    onMove: (Int, Int) -> Unit,
    onRemove: (Uri) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        itemsIndexed(uris, key = { _, uri -> uri.toString() }) { index, uri ->
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
            ) {
                MediaThumbnail(uri, isVideoUri(uri), Modifier.fillMaxSize())
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.64f))
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.ChevronLeft,
                        contentDescription = GhostTheme.strings.attachmentMoveEarlier,
                        tint = if (index > 0) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(enabled = index > 0) { onMove(index, index - 1) }
                    )
                    Icon(
                        imageVector = AppIcons.ChevronRight,
                        contentDescription = GhostTheme.strings.attachmentMoveLater,
                        tint = if (index < uris.lastIndex) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(enabled = index < uris.lastIndex) { onMove(index, index + 1) }
                    )
                }
                IconButton(
                    onClick = { onRemove(uri) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(22.dp)
                        .background(Color.Black.copy(alpha = 0.62f), CircleShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = GhostTheme.strings.attachmentRemove, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun MediaThumbnail(uri: Uri, isVideo: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val palette = GhostTheme.colors
    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { loadThumbnail(context, uri, isVideo) }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(modifier.background(palette.surfaceVariant), contentAlignment = Alignment.Center) {
            if (isVideo) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun hasMediaAccess(context: Context): Boolean {
    val required = mediaPermissions()
    return required.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
}

private fun loadGalleryAssets(context: Context): List<GalleryAsset> {
    val resolver = context.contentResolver
    val result = mutableListOf<GalleryAsset>()
    val collections = buildList {
        if (canReadMediaType(context, Manifest.permission.READ_MEDIA_IMAGES)) {
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        }
        if (canReadMediaType(context, Manifest.permission.READ_MEDIA_VIDEO)) {
            add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        }
    }
    val projection = arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.MIME_TYPE,
        MediaStore.MediaColumns.DATE_ADDED,
        MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME
    )
    for (collection in collections) {
        try {
            resolver.query(collection, projection, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val albumColumn = cursor.getColumnIndex(MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME)
                while (cursor.moveToNext() && result.size < 300) {
                    val id = cursor.getLong(idColumn)
                    val mime = cursor.getString(mimeColumn) ?: continue
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    result += GalleryAsset(
                        uri = contentUri,
                        mimeType = mime,
                        displayName = cursor.getString(nameColumn).orEmpty(),
                        album = albumColumn.takeIf { it >= 0 }?.let(cursor::getString).orEmpty(),
                        dateAdded = cursor.getLong(dateColumn)
                    )
                }
            }
        } catch (_: SecurityException) {
            continue
        }
    }
    return result.sortedByDescending(GalleryAsset::dateAdded).take(300)
}

private fun canReadMediaType(context: Context, mediaPermission: String): Boolean {
    val hasSpecificPermission =
        ContextCompat.checkSelfPermission(context, mediaPermission) == PackageManager.PERMISSION_GRANTED
    val hasSelectedMediaPermission = Build.VERSION.SDK_INT >= 34 &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) == PackageManager.PERMISSION_GRANTED
    return if (Build.VERSION.SDK_INT >= 33) {
        hasSpecificPermission || hasSelectedMediaPermission
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }
}

private fun loadThumbnail(context: Context, uri: Uri, isVideo: Boolean): Bitmap? {
    return try {
        if (uri.scheme == "file") {
            val path = uri.path ?: return null
            if (isVideo) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ThumbnailUtils.createVideoThumbnail(File(path), Size(180, 180), null)
                } else {
                    @Suppress("DEPRECATION")
                    ThumbnailUtils.createVideoThumbnail(path, MediaStore.Video.Thumbnails.MINI_KIND)
                }
            } else {
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 })
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, Size(180, 180), null)
        } else {
            @Suppress("DEPRECATION")
            if (isVideo) {
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver,
                    ContentUris.parseId(uri),
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            } else {
                MediaStore.Images.Thumbnails.getThumbnail(
                    context.contentResolver,
                    ContentUris.parseId(uri),
                    MediaStore.Images.Thumbnails.MINI_KIND,
                    null
                )
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun isVideoUri(uri: Uri): Boolean =
    uri.toString().substringBefore('?').endsWith(".mp4", ignoreCase = true) ||
        uri.toString().substringBefore('?').endsWith(".webm", ignoreCase = true)
