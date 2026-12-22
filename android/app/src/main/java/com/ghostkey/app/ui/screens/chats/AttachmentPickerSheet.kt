package com.ghostkey.app.ui.screens.chats

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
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
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
import com.ghostkey.app.MainActivity
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostBitmapCache
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.ghostShimmer
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostRadii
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
    onSendMedia: (List<Uri>, String, Boolean) -> Unit,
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
    val haptics = rememberGhostHaptics()
    var hasMediaAccess by remember { mutableStateOf(hasMediaAccess(context)) }
    var assets by remember { mutableStateOf<List<GalleryAsset>>(emptyList()) }
    var selectedUris by remember { mutableStateOf(emptyList<Uri>()) }
    var capturedCameraUris by remember { mutableStateOf(emptySet<Uri>()) }
    var captionText by remember { mutableStateOf("") }
    var allowRecipientSave by remember { mutableStateOf(false) }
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
            capturedCameraUris.forEach { deleteTemporaryCameraMedia(context, it) }
            capturedCameraUris = emptySet()
            onDismiss()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = GhostRadii.sheet, topEnd = GhostRadii.sheet),
        containerColor = palette.surfaceElevated,
        scrimColor = palette.scrim,
        windowInsets = WindowInsets(0, 0, 0, 0),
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
                        capturedCameraUris = capturedCameraUris + uri
                        showSelectionLimit = false
                    } else {
                        deleteTemporaryCameraMedia(context, uri)
                        showSelectionLimit = true
                    }
                    showCamera = false
                }
            )
        } else {
            val targetHeightFraction = if (
                sheetMode == AttachmentSheetMode.GALLERY &&
                hasMediaAccess &&
                assets.size <= 8 &&
                selectedUris.isEmpty()
            ) 0.56f else 0.84f
            val heightFraction by animateFloatAsState(
                targetValue = targetHeightFraction,
                animationSpec = tween(220),
                label = "AttachmentSheetHeight"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(heightFraction)
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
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
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (albumMenuExpanded) 180f else 0f,
                            animationSpec = GhostSprings.Snappy,
                            label = "AlbumChevron"
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.tap()
                                    albumMenuExpanded = !albumMenuExpanded
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                selectedAlbum,
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (selectedUris.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.accentSoft
                        ) {
                            Text(
                                "${selectedUris.size} ${strings.attachmentSelectedSuffix}",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            capturedCameraUris.forEach { deleteTemporaryCameraMedia(context, it) }
                            capturedCameraUris = emptySet()
                            onDismiss()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.closeBtn,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Inline animated album chip strip
                AnimatedVisibility(
                    visible = albumMenuExpanded && sheetMode == AttachmentSheetMode.GALLERY,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                ) {
                    val albumOptions = remember(
                        assets,
                        strings.attachmentAllMedia,
                        strings.attachmentPhotos,
                        strings.attachmentVideos
                    ) {
                        listOf(strings.attachmentAllMedia, strings.attachmentPhotos, strings.attachmentVideos) +
                            assets.map { it.album }.filter(String::isNotBlank).distinct().sorted()
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(albumOptions.distinct()) { _, album ->
                            val active = album == selectedAlbum
                            Surface(
                                onClick = {
                                    haptics.tick()
                                    selectedAlbum = album
                                    albumMenuExpanded = false
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (active) palette.accent else palette.surfaceVariant
                            ) {
                                Text(
                                    text = album,
                                    color = if (active) palette.accentText else palette.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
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
                                    haptics.reject()
                                    showSelectionLimit = true
                                }
                            },
                            onSwitchToGallery = { sheetMode = AttachmentSheetMode.GALLERY },
                            onOpenSystemPicker = onOpenFiles
                        )
                    } else if (!hasMediaAccess && visibleAssets.isEmpty()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp),
                                contentPadding = PaddingValues(3.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                item(key = "camera-tile") {
                                    CameraTile(
                                        onClick = {
                                            haptics.tap()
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
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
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
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tap()
                                            mediaPermissionLauncher.launch(mediaPermissions())
                                        }
                                    ) {
                                        Text(strings.allowMediaAccessBtn, color = palette.textPrimary)
                                    }
                                    TextButton(
                                        onClick = {
                                            haptics.tap()
                                            MainActivity.isExternalPickerActive = true
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                        }
                                    ) {
                                        Text(strings.attachmentUsePhotoPicker, color = palette.accent)
                                    }
                                }
                            }
                        }
                    } else if (visibleAssets.isEmpty()) {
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
                                        haptics.tap()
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
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .padding(12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(strings.attachmentNoMedia, color = palette.textSecondary, fontSize = 14.sp)
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 3.dp, end = 3.dp, top = 3.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            item(key = "camera-tile") {
                                CameraTile(
                                    onClick = {
                                        haptics.tap()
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
                                            haptics.reject()
                                            showSelectionLimit = true
                                        }
                                    }
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(18.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, palette.surfaceElevated.copy(alpha = 0.92f))
                                    )
                                )
                        )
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

                // Thumb-zone: Selected strip + Caption & Send OR Attachment Action Bar
                AnimatedVisibility(
                    visible = selectedUris.isNotEmpty(),
                    enter = expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(150)) + fadeOut(tween(120))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface)
                    ) {
                        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                        SelectedMediaStrip(
                            uris = selectedUris,
                            onMove = { from, to ->
                                if (to in selectedUris.indices) {
                                    haptics.tick()
                                    selectedUris = selectedUris.toMutableList().apply {
                                        add(to, removeAt(from))
                                    }
                                }
                            },
                            onRemove = { uri ->
                                haptics.tick()
                                if (uri in capturedCameraUris) {
                                    deleteTemporaryCameraMedia(context, uri)
                                    capturedCameraUris = capturedCameraUris - uri
                                }
                                selectedUris = selectedUris - uri
                            }
                        )
                    }
                }

                AnimatedContent(
                    targetState = selectedUris.isNotEmpty(),
                    transitionSpec = {
                        (fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Bottom)) togetherWith
                            (fadeOut(tween(140)) + shrinkVertically(shrinkTowards = Alignment.Bottom))
                    },
                    label = "BottomAttachmentOrSend"
                ) { hasSelection ->
                    if (hasSelection) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.surface)
                        ) {
                            // View-Once-style RAM protection toggle row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (allowRecipientSave) palette.accentSoft else palette.connectedSoft,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            haptics.tick()
                                            allowRecipientSave = !allowRecipientSave
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (allowRecipientSave) com.ghostkey.app.ui.icons.ExtraIcons.Download else AppIcons.Shield,
                                            contentDescription = null,
                                            tint = if (allowRecipientSave) palette.accent else palette.connected,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (allowRecipientSave) strings.mediaAllowSaveChip else strings.mediaProtectedRamOnlyChip,
                                            color = if (allowRecipientSave) palette.accent else palette.connected,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Text(
                                    text = if (allowRecipientSave) strings.mediaAllowSaveHint else strings.mediaProtectedHint,
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = captionText,
                                    onValueChange = { captionText = it },
                                    placeholder = {
                                        Text(
                                            strings.captionPlaceholder,
                                            color = palette.textTertiary,
                                            fontSize = 14.sp,
                                            style = TextStyle(textDirection = TextDirection.Content)
                                        )
                                    },
                                    textStyle = TextStyle(fontSize = 14.5.sp, textDirection = TextDirection.Content),
                                    maxLines = 3,
                                    shape = RoundedCornerShape(22.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = palette.surfaceVariant.copy(alpha = 0.55f),
                                        unfocusedContainerColor = palette.surfaceVariant.copy(alpha = 0.55f),
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        focusedTextColor = palette.textPrimary,
                                        unfocusedTextColor = palette.textPrimary
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Box(contentAlignment = Alignment.TopEnd) {
                                    val sendInteraction = remember { MutableInteractionSource() }
                                    IconButton(
                                        onClick = {
                                            haptics.confirm()
                                            val uris = selectedUris
                                            val cap = captionText
                                            val allowSave = allowRecipientSave
                                            selectedUris = emptyList()
                                            capturedCameraUris = emptySet()
                                            captionText = ""
                                            allowRecipientSave = false
                                            onSendMedia(uris, cap, allowSave)
                                            onDismiss()
                                        },
                                    interactionSource = sendInteraction,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .pressBounce(sendInteraction, pressedScale = 0.88f)
                                        .clip(CircleShape)
                                        .background(palette.accent)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = strings.attachmentSend,
                                        tint = palette.accentText,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                        .clip(CircleShape)
                                        .background(palette.connected)
                                        .border(1.dp, palette.surface, CircleShape)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = selectedUris.size.toString(),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            }
                        }
                    } else {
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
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
                        enabled -> if (palette.isDark) palette.surfaceVariant else palette.accent.copy(alpha = 0.14f)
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
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .pressBounce(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surfaceVariant)
            .border(
                0.75.dp,
                if (palette.isDark) Color.White.copy(alpha = 0.14f) else palette.divider,
                RoundedCornerShape(6.dp)
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.CameraAlt, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
            }
            Text(
                text = if (GhostTheme.isRtl) "الكاميرا" else "Camera",
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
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
        targetValue = if (isSelected) palette.accent else Color.Black.copy(alpha = 0.58f),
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
                .size(23.dp)
                .clip(CircleShape)
                .background(badgeBg)
                .border(0.75.dp, Color.Black.copy(alpha = 0.45f), CircleShape)
                .padding(0.75.dp)
                .border(
                    width = 1.5.dp,
                    color = Color.White,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.animation.AnimatedVisibility(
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
    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(86.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(uris, key = { _, uri -> uri.toString() }) { index, uri ->
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
            ) {
                MediaThumbnail(uri, isVideoUri(context, uri), Modifier.fillMaxSize())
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
                        imageVector = if (isRtl) AppIcons.ChevronRight else AppIcons.ChevronLeft,
                        contentDescription = GhostTheme.strings.attachmentMoveEarlier,
                        tint = if (index > 0) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(enabled = index > 0) { onMove(index, index - 1) }
                            .padding(2.dp)
                    )
                    Icon(
                        imageVector = if (isRtl) AppIcons.ChevronLeft else AppIcons.ChevronRight,
                        contentDescription = GhostTheme.strings.attachmentMoveLater,
                        tint = if (index < uris.lastIndex) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(enabled = index < uris.lastIndex) { onMove(index, index + 1) }
                            .padding(2.dp)
                    )
                }
                IconButton(
                    onClick = { onRemove(uri) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(26.dp)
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
    val cacheKey = remember(uri) { "thumb_${uri}" }
    val cached = remember(cacheKey) { GhostBitmapCache.get(cacheKey) }
    var loadDone by remember(uri) { mutableStateOf(cached != null) }
    val imageBitmap by produceState(initialValue = cached, uri) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                loadThumbnail(context, uri, isVideo)?.asImageBitmap()?.also {
                    GhostBitmapCache.put(cacheKey, it)
                }
            }
            loadDone = true
        }
    }
    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap!!,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else if (!loadDone) {
        Box(modifier.ghostShimmer(), contentAlignment = Alignment.Center) {
            if (isVideo) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
            }
        }
    } else {
        Box(
            modifier = modifier.background(palette.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isVideo) Icons.Default.PlayArrow else AppIcons.AttachFile,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp)
            )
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
        var countForCollection = 0
        try {
            resolver.query(collection, projection, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val albumColumn = cursor.getColumnIndex(MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME)
                while (cursor.moveToNext() && countForCollection < 200) {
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
                    countForCollection++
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
                    ThumbnailUtils.createVideoThumbnail(File(path), Size(360, 360), null)
                } else {
                    @Suppress("DEPRECATION")
                    ThumbnailUtils.createVideoThumbnail(path, MediaStore.Video.Thumbnails.MINI_KIND)
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 360 || bounds.outHeight / sample > 360) {
                    sample *= 2
                }
                val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: return null
                rotateBitmapByExif(bmp, path)
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, Size(360, 360), null)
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

private fun rotateBitmapByExif(bitmap: Bitmap, path: String): Bitmap {
    val orientation = runCatching {
        ExifInterface(path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) return bitmap
    val matrix = android.graphics.Matrix().apply { postRotate(degrees) }
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (rotated !== bitmap) bitmap.recycle()
    return rotated
}

private fun isVideoUri(context: Context, uri: Uri): Boolean {
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
    if (mime?.startsWith("video/", ignoreCase = true) == true) return true
    val raw = uri.toString().substringBefore('?')
    return raw.endsWith(".mp4", ignoreCase = true) || raw.endsWith(".webm", ignoreCase = true)
}
