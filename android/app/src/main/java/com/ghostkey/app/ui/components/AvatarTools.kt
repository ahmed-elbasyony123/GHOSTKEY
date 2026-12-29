package com.ghostkey.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.min

/**
 * Fullscreen pinch-to-zoom Avatar Viewer for viewing any contact's or user's profile picture.
 */
@Composable
fun AvatarViewerOverlay(
    avatarBase64: String,
    title: String,
    subtitle: String? = null,
    isVerified: Boolean = false,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    var visible by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    val bitmap by produceState<Bitmap?>(initialValue = null, avatarBase64) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val raw = Base64.decode(avatarBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(raw, 0, raw.size)
            }.getOrNull()
        }
    }

    LaunchedEffect(Unit) { visible = true }

    BackHandler(enabled = true) {
        haptics.tap()
        onDismiss()
    }

    Popup(
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(120f)
            .background(Color.Black.copy(alpha = 0.96f))
            .onSizeChanged { boxSize = it }
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.92f, animationSpec = tween(140)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                haptics.tick()
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.4f
                                }
                            },
                            onTap = {
                                if (scale <= 1.05f) {
                                    haptics.tap()
                                    onDismiss()
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            if (nextScale > 1.02f) {
                                val maxX = (boxSize.width * (nextScale - 1f)) / 2f
                                val maxY = (boxSize.height * (nextScale - 1f)) / 2f
                                offset = Offset(
                                    (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    val img = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = img,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                    )
                } else {
                    CircularProgressIndicator(color = palette.accent, strokeWidth = 2.5.dp)
                }
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                haptics.tap()
                onDismiss()
            }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.backBtn,
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isVerified) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = AppIcons.VerifiedUser,
                            contentDescription = strings.peerVerifiedBadge,
                            tint = palette.connected,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr)
                    )
                }
            }
        }
    }
    }
}

/**
 * In-app Circular Avatar Cropper with EXIF rotation correction, pinch-to-zoom,
 * smooth drag positioning, circular cutout mask, optional "Use Original" bypass,
 * and 512x512 EXIF-stripped JPEG output.
 */
@Composable
fun AvatarCropperOverlay(
    sourceUri: Uri,
    onCancel: () -> Unit,
    onUseOriginal: (Uri) -> Unit = {},
    onCropped: (Uri) -> Unit
) {
    val context = LocalContext.current
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val scope = rememberCoroutineScope()

    var scale by remember(sourceUri) { mutableFloatStateOf(1f) }
    var offset by remember(sourceUri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var isSaving by remember { mutableStateOf(false) }

    val sourceBitmap by produceState<Bitmap?>(initialValue = null, sourceUri) {
        value = withContext(Dispatchers.IO) {
            decodeOrientedBitmap(context, sourceUri, 1600)
        }
    }

    BackHandler(enabled = !isSaving) {
        haptics.tap()
        onCancel()
    }

    Popup(
        onDismissRequest = { if (!isSaving) onCancel() },
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(130f)
            .background(Color(0xFF060A12))
    ) {
        val bmp = sourceBitmap
        if (bmp == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
        } else {
            val imgBitmap = remember(bmp) { bmp.asImageBitmap() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(bmp, containerSize) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val cropDiameter = min(containerSize.width, containerSize.height) * 0.78f
                            val baseScale = if (bmp.width > 0 && bmp.height > 0 && cropDiameter > 0f) {
                                maxOf(cropDiameter / bmp.width, cropDiameter / bmp.height)
                            } else 1f
                            val nextScale = (scale * zoom).coerceIn(1f, 5f)
                            val drawnW = bmp.width * baseScale * nextScale
                            val drawnH = bmp.height * baseScale * nextScale
                            val maxOffsetX = ((drawnW - cropDiameter) / 2f).coerceAtLeast(0f)
                            val maxOffsetY = ((drawnH - cropDiameter) / 2f).coerceAtLeast(0f)
                            scale = nextScale
                            offset = Offset(
                                (offset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                (offset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                            )
                        }
                    }
                    .pointerInput(bmp) {
                        detectTapGestures(
                            onDoubleTap = {
                                haptics.tick()
                                scale = if (scale > 1.3f) 1f else 2.2f
                                if (scale == 1f) offset = Offset.Zero
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val cropDiameterPx = min(containerSize.width, containerSize.height) * 0.78f
                val baseScale = if (bmp.width > 0 && bmp.height > 0 && cropDiameterPx > 0f) {
                    maxOf(cropDiameterPx / bmp.width, cropDiameterPx / bmp.height)
                } else 1f
                val density = androidx.compose.ui.platform.LocalDensity.current
                val baseWidthDp = with(density) { (bmp.width * baseScale).toDp() }
                val baseHeightDp = with(density) { (bmp.height * baseScale).toDp() }

                Image(
                    bitmap = imgBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .size(baseWidthDp, baseHeightDp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )

                // Dark scrim with transparent circular cutout
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                ) {
                    val radius = min(size.width, size.height) * 0.39f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawRect(Color.Black.copy(alpha = 0.68f))
                    drawCircle(
                        color = Color.Transparent,
                        radius = radius,
                        center = center,
                        blendMode = BlendMode.Clear
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    if (!isSaving) {
                        haptics.tap()
                        onCancel()
                    }
                }
            ) {
                Icon(Icons.Default.Close, contentDescription = strings.cancelBtn, tint = Color.White)
            }
            Text(
                text = strings.editAvatarHint,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Button(
                onClick = {
                    val currentBmp = sourceBitmap ?: return@Button
                    if (isSaving) return@Button
                    isSaving = true
                    haptics.confirm()
                    scope.launch {
                        val croppedUri = withContext(Dispatchers.IO) {
                            renderCroppedAvatar(
                                context = context,
                                bitmap = currentBmp,
                                containerSize = containerSize,
                                scale = scale,
                                offset = offset
                            )
                        }
                        isSaving = false
                        if (croppedUri != null) onCropped(croppedUri) else onCancel()
                    }
                },
                enabled = sourceBitmap != null && !isSaving,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.accentText
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = palette.accentText
                    )
                } else {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.saveBtn, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
            }
        }

        // Bottom bar: optional Use Original bypass so cropping is never forced
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    if (!isSaving) {
                        haptics.confirm()
                        onUseOriginal(sourceUri)
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(22.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Text(strings.usePhotoBtn, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
            }
        }
    }
    }
}

private fun decodeOrientedBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
        sample *= 2
    }
    val raw = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return@runCatching null

    val orientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return@runCatching raw
    }
    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
        if (it !== raw) raw.recycle()
    }
}.getOrNull()

private fun renderCroppedAvatar(
    context: Context,
    bitmap: Bitmap,
    containerSize: IntSize,
    scale: Float,
    offset: Offset
): Uri? = runCatching {
    val outSize = 512
    val cropDiameter = min(containerSize.width, containerSize.height) * 0.78f
    if (cropDiameter <= 0f || bitmap.width <= 0 || bitmap.height <= 0) return@runCatching null

    val baseScale = maxOf(cropDiameter / bitmap.width, cropDiameter / bitmap.height)
    val totalScale = baseScale * scale
    val outScale = outSize / cropDiameter

    val output = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(output)
    val matrix = Matrix().apply {
        postTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
        postScale(totalScale * outScale, totalScale * outScale)
        postTranslate(outSize / 2f + offset.x * outScale, outSize / 2f + offset.y * outScale)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(bitmap, matrix, paint)

    val dir = File(context.cacheDir, "avatars").apply { mkdirs() }
    val outFile = File(dir, "avatar_crop_${System.currentTimeMillis()}.jpg")
    FileOutputStream(outFile).use { stream ->
        output.compress(Bitmap.CompressFormat.JPEG, 92, stream)
    }
    output.recycle()
    Uri.fromFile(outFile)
}.getOrNull()

fun shredAvatarCacheDirectory(context: Context) {
    runCatching {
        val dir = File(context.cacheDir, "avatars")
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                com.ghostkey.app.util.shredAndDeleteFile(file)
            } else {
                file.deleteRecursively()
            }
        }
        dir.delete()
    }
}
