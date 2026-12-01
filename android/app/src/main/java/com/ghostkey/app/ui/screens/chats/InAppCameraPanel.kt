package com.ghostkey.app.ui.screens.chats

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.shredAndDeleteFile
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun InAppCameraPanel(
    onBack: () -> Unit,
    onCaptured: (Uri) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val cameraProviderState = remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val imageCaptureState = remember { mutableStateOf<ImageCapture?>(null) }
    val videoCaptureState = remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    val recordingState = remember { mutableStateOf<Recording?>(null) }
    val recordingFileState = remember { mutableStateOf<File?>(null) }
    val discardVideoState = remember { mutableStateOf(false) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var isVideoMode by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var panelDisposed by remember { mutableStateOf(false) }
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
                    .build()
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.SD))
                    .build()
                val videoCapture = VideoCapture.withOutput(recorder)
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageCapture,
                    videoCapture
                )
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.84f)
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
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
            // Clean segmented pill mode switch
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
                        .clickable(enabled = !isRecording) { isVideoMode = false }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        strings.attachmentPhotoMode,
                        color = if (!isVideoMode) palette.accentText else palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isVideoMode) palette.accent else Color.Transparent)
                        .clickable(enabled = !isRecording) { isVideoMode = true }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        strings.attachmentVideoMode,
                        color = if (isVideoMode) palette.accentText else palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else {
                        CameraSelector.LENS_FACING_BACK
                    }
                },
                enabled = !isRecording
            ) {
                Icon(
                    imageVector = AppIcons.FlipCamera,
                    contentDescription = "Switch camera",
                    tint = if (!isRecording) palette.textPrimary else palette.textTertiary
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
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
            if (isRecording) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color.Red))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = GhostKeyUtils.formatDurationMmSs(recordingElapsedMs),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isVideoMode) {
                IconButton(
                    onClick = ::stopOrStartVideo,
                    enabled = cameraReady,
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(if (isRecording) palette.error else palette.accent)
                ) {
                    if (isRecording) {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(Color.White))
                    } else {
                        Icon(AppIcons.Videocam, contentDescription = strings.attachmentStartVideo, tint = palette.accentText, modifier = Modifier.size(28.dp))
                    }
                }
            } else {
                IconButton(
                    onClick = {
                        val file = createCaptureFile("jpg")
                        val output = ImageCapture.OutputFileOptions.Builder(file).build()
                        imageCaptureState.value?.takePicture(
                            output,
                            mainExecutor,
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    if (panelDisposed) shredAndDeleteFile(file) else onCaptured(Uri.fromFile(file))
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    shredAndDeleteFile(file)
                                    errorMessage = exception.localizedMessage ?: strings.attachmentCameraPermission
                                }
                            }
                        )
                    },
                    enabled = cameraReady,
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                ) {
                    Icon(AppIcons.CameraAlt, contentDescription = strings.attachmentTakePhoto, tint = palette.accentText, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}
