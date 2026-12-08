package com.ghostkey.app.ui.screens.chats

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rememberPulseProgress
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.shredAndDeleteFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Telegram-style in-app camera panel inside [AttachmentPickerSheet]:
 * - Top bar: Back + Flash mode toggle (Off / Auto / On)
 * - Viewfinder: Tap-to-focus animated ring + shutter flash
 * - Thumb-zone bottom controls: Flip Camera, Shutter, Photo/Video pill
 * - Post-capture quick photo review (Retake shreds temp file / Use Photo adds to selection)
 */
@Composable
fun InAppCameraPanel(
    onBack: () -> Unit,
    onCaptured: (Uri) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val scope = rememberCoroutineScope()
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    val cameraProviderState = remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val boundCameraState = remember { mutableStateOf<Camera?>(null) }
    val imageCaptureState = remember { mutableStateOf<ImageCapture?>(null) }
    val videoCaptureState = remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    val recordingState = remember { mutableStateOf<Recording?>(null) }
    val recordingFileState = remember { mutableStateOf<File?>(null) }
    val discardVideoState = remember { mutableStateOf(false) }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var isVideoMode by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var panelDisposed by remember { mutableStateOf(false) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var reviewPhotoFile by remember { mutableStateOf<File?>(null) }

    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTapGen by remember { mutableIntStateOf(0) }
    val focusRingScale = remember { Animatable(1.35f) }
    val focusRingAlpha = remember { Animatable(0f) }

    LaunchedEffect(focusTapGen) {
        if (focusTapGen == 0) return@LaunchedEffect
        focusRingScale.snapTo(1.35f)
        focusRingAlpha.snapTo(1f)
        focusRingScale.animateTo(1f, tween(200))
        delay(420L)
        focusRingAlpha.animateTo(0f, tween(180))
        focusPoint = null
    }

    BackHandler(enabled = true) {
        val pending = reviewPhotoFile
        if (pending != null) {
            shredAndDeleteFile(pending)
            reviewPhotoFile = null
        } else {
            if (isRecording) {
                discardVideoState.value = true
                recordingState.value?.stop()
            }
            shredAndDeleteFile(recordingFileState.value)
            onBack()
        }
    }

    val flipRotation by animateFloatAsState(
        targetValue = if (lensFacing == CameraSelector.LENS_FACING_FRONT) 180f else 0f,
        animationSpec = GhostSprings.Snappy,
        label = "CameraFlip"
    )
    val flashAlpha by animateFloatAsState(
        targetValue = if (showShutterFlash) 0.72f else 0f,
        animationSpec = tween(110),
        label = "ShutterFlash"
    )
    val recDotScale = rememberPulseProgress(
        enabled = isRecording,
        min = 0.7f,
        max = 1.3f,
        durationMs = 550,
        label = "CameraRecDot"
    )

    LaunchedEffect(showShutterFlash) {
        if (showShutterFlash) {
            delay(110L)
            showShutterFlash = false
        }
    }

    LaunchedEffect(flashMode) {
        imageCaptureState.value?.flashMode = flashMode
    }

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(isRecording) {
        if (!isRecording) {
            recordingElapsedMs = 0L
            return@LaunchedEffect
        }
        val startedAt = System.currentTimeMillis()
        while (isRecording) {
            recordingElapsedMs = System.currentTimeMillis() - startedAt
            delay(500L)
        }
    }

    DisposableEffect(lifecycleOwner, previewView, lensFacing) {
        panelDisposed = false
        cameraReady = false
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (panelDisposed) return@addListener
            try {
                val provider = providerFuture.get()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(flashMode)
                    .build()
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.SD))
                    .build()
                val videoCapture = VideoCapture.withOutput(recorder)
                provider.unbindAll()
                val camera = try {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageCapture,
                        videoCapture
                    )
                } catch (_: IllegalArgumentException) {
                    // Fallback for LEGACY/LIMITED Camera2 devices that only support 2 concurrent surfaces
                    provider.unbindAll()
                    if (isVideoMode) {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
                    } else {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                    }
                }
                boundCameraState.value = camera
                cameraProviderState.value = provider
                imageCaptureState.value = imageCapture
                videoCaptureState.value = videoCapture
                cameraReady = true
                errorMessage = null
            } catch (exception: Exception) {
                errorMessage = exception.localizedMessage ?: strings.attachmentCameraPermission
            }
        }, mainExecutor)
        onDispose {
            panelDisposed = true
            discardVideoState.value = true
            recordingState.value?.stop()
            shredAndDeleteFile(recordingFileState.value)
            shredAndDeleteFile(reviewPhotoFile)
            cameraProviderState.value?.unbindAll()
        }
    }

    fun createCaptureFile(extension: String): File {
        val directory = File(context.cacheDir, "camera").apply { mkdirs() }
        return File(directory, "capture_${System.currentTimeMillis()}.$extension")
    }

    fun startVideoRecording() {
        val capture = videoCaptureState.value ?: return
        val file = createCaptureFile("mp4")
        val pending = capture.output.prepareRecording(
            context,
            FileOutputOptions.Builder(file).build()
        ).withAudioEnabled()
        discardVideoState.value = false
        recordingFileState.value = file
        recordingState.value = pending.start(mainExecutor) { event ->
            if (event is VideoRecordEvent.Finalize) {
                isRecording = false
                recordingState.value = null
                if (!event.hasError() && !discardVideoState.value && !panelDisposed) {
                    onCaptured(Uri.fromFile(file))
                } else {
                    shredAndDeleteFile(file)
                    if (event.hasError() && !discardVideoState.value) {
                        errorMessage = event.cause?.localizedMessage ?: strings.attachmentCameraPermission
                    }
                }
                recordingFileState.value = null
            }
        }
        isRecording = true
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!panelDisposed) {
            if (granted) startVideoRecording()
            else errorMessage = strings.attachmentMicrophonePermission
        }
    }

    fun stopOrStartVideo() {
        if (isRecording) {
            recordingState.value?.stop()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startVideoRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.84f)
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp)
        ) {
        // Top minimal chrome: Back + Flash toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                haptics.tap()
                if (isRecording) {
                    discardVideoState.value = true
                    recordingState.value?.stop()
                }
                shredAndDeleteFile(recordingFileState.value)
                onBack()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backBtn, tint = palette.textPrimary)
            }
            Spacer(Modifier.weight(1f))
            if (!isVideoMode) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                    },
                    enabled = !isRecording
                ) {
                    Icon(
                        imageVector = when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> ExtraIcons.FlashOn
                            ImageCapture.FLASH_MODE_AUTO -> ExtraIcons.FlashAuto
                            else -> ExtraIcons.FlashOff
                        },
                        contentDescription = when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> strings.flashOnLabel
                            ImageCapture.FLASH_MODE_AUTO -> strings.flashAutoLabel
                            else -> strings.flashOffLabel
                        },
                        tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) palette.textSecondary else palette.accent
                    )
                }
            }
        }

        // Viewfinder with Tap-to-Focus Ring
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black)
                .pointerInput(cameraReady) {
                    detectTapGestures { tapOffset ->
                        if (!cameraReady) return@detectTapGestures
                        haptics.tick()
                        focusPoint = tapOffset
                        focusTapGen += 1
                        val point = previewView.meteringPointFactory.createPoint(tapOffset.x, tapOffset.y)
                        val action = FocusMeteringAction.Builder(point).build()
                        runCatching { boundCameraState.value?.cameraControl?.startFocusAndMetering(action) }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
            focusPoint?.let { pt ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val alpha = focusRingAlpha.value
                    if (alpha > 0.01f) {
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = 28.dp.toPx() * focusRingScale.value,
                            center = pt,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }
            }
            if (flashAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = flashAlpha))
                )
            }
            if (!cameraReady && errorMessage == null) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
            }
            if (errorMessage != null) {
                Text(
                    errorMessage.orEmpty(),
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(18.dp)
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = isRecording,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .graphicsLayer {
                                scaleX = recDotScale
                                scaleY = recDotScale
                            }
                            .clip(CircleShape)
                            .background(palette.error)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = GhostKeyUtils.formatDurationMmSs(recordingElapsedMs),
                        color = Color.White,
                        style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        // Thumb-Zone Bottom Controls: Flip Camera | Shutter | Photo/Video Mode Switch
        val shutterInteraction = remember { MutableInteractionSource() }
        val shutterBg by animateColorAsState(
            targetValue = if (isRecording) palette.error else palette.accent,
            animationSpec = tween(200),
            label = "ShutterBg"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    enabled = !isRecording,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceVariant)
                ) {
                    Icon(
                        imageVector = AppIcons.FlipCamera,
                        contentDescription = strings.flipCameraLabel,
                        tint = if (!isRecording) palette.textPrimary else palette.textTertiary,
                        modifier = Modifier.graphicsLayer { rotationY = flipRotation }
                    )
                }
            }

            if (isVideoMode) {
                IconButton(
                    onClick = {
                        haptics.heavy()
                        stopOrStartVideo()
                    },
                    enabled = cameraReady,
                    interactionSource = shutterInteraction,
                    modifier = Modifier
                        .size(68.dp)
                        .pressBounce(shutterInteraction, pressedScale = 0.88f)
                        .clip(CircleShape)
                        .background(shutterBg)
                ) {
                    val stopCorner by animateDpAsState(if (isRecording) 5.dp else 14.dp, GhostSprings.snappy(), label = "StopShape")
                    if (isRecording) {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(stopCorner)).background(Color.White))
                    } else {
                        Icon(AppIcons.Videocam, contentDescription = strings.attachmentStartVideo, tint = palette.accentText, modifier = Modifier.size(28.dp))
                    }
                }
            } else {
                IconButton(
                    onClick = {
                        haptics.cameraShutter()
                        showShutterFlash = true
                        val file = createCaptureFile("jpg")
                        val output = ImageCapture.OutputFileOptions.Builder(file).build()
                        imageCaptureState.value?.takePicture(
                            output,
                            mainExecutor,
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    haptics.confirm()
                                    if (panelDisposed) shredAndDeleteFile(file)
                                    else reviewPhotoFile = file
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    haptics.reject()
                                    shredAndDeleteFile(file)
                                    errorMessage = exception.localizedMessage ?: strings.attachmentCameraPermission
                                }
                            }
                        )
                    },
                    enabled = cameraReady,
                    interactionSource = shutterInteraction,
                    modifier = Modifier
                        .size(68.dp)
                        .pressBounce(shutterInteraction, pressedScale = 0.88f)
                        .clip(CircleShape)
                        .background(palette.accent)
                ) {
                    Icon(AppIcons.CameraAlt, contentDescription = strings.attachmentTakePhoto, tint = palette.accentText, modifier = Modifier.size(28.dp))
                }
            }

            // Thumb-zone Photo / Video mode pill
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.surfaceVariant)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (!isVideoMode) palette.accent else Color.Transparent)
                            .clickable(enabled = !isRecording) {
                                haptics.tick()
                                isVideoMode = false
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            strings.attachmentPhotoMode,
                            color = if (!isVideoMode) palette.accentText else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isVideoMode) palette.accent else Color.Transparent)
                            .clickable(enabled = !isRecording) {
                                haptics.tick()
                                isVideoMode = true
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            strings.attachmentVideoMode,
                            color = if (isVideoMode) palette.accentText else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        }

        // Post-Capture Quick Review Overlay (keeps PreviewView mounted underneath so CameraX stays bound cleanly)
        val pendingPhoto = reviewPhotoFile
        if (pendingPhoto != null) {
            val previewBitmap by produceState<Bitmap?>(initialValue = null, pendingPhoto.absolutePath) {
                value = withContext(Dispatchers.IO) {
                    decodeSampledRotatedBitmap(pendingPhoto.absolutePath, 1440)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.surface)
                    .padding(bottom = 14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            shredAndDeleteFile(pendingPhoto)
                            reviewPhotoFile = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(strings.retakePhotoBtn, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            reviewPhotoFile = null
                            onCaptured(Uri.fromFile(pendingPhoto))
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentText),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.usePhotoBtn, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun decodeSampledRotatedBitmap(path: String, maxDimPx: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val opts = BitmapFactory.Options().apply {
        inSampleSize = GhostKeyUtils.calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
    }
    val raw = BitmapFactory.decodeFile(path, opts) ?: return@runCatching null
    val orientation = runCatching {
        ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) raw else {
        val m = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (rotated !== raw) raw.recycle()
        rotated
    }
}.getOrNull()
