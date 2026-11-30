package com.ghostkey.app.ui.screens.chats

import android.Manifest
import android.content.Context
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.theme.GhostTheme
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
    var isRecording by remember { mutableStateOf(false) }
    var isVideoMode by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var panelDisposed by remember { mutableStateOf(false) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        panelDisposed = false
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (panelDisposed) return@addListener
            try {
                val provider = providerFuture.get()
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
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture,
                    videoCapture
                )
                cameraProviderState.value = provider
                imageCaptureState.value = imageCapture
                videoCaptureState.value = videoCapture
                cameraReady = true
            } catch (exception: Exception) {
                errorMessage = exception.localizedMessage ?: strings.attachmentCameraPermission
            }
        }, mainExecutor)
        onDispose {
            panelDisposed = true
            discardVideoState.value = true
            recordingState.value?.stop()
            recordingFileState.value?.delete()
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
                    file.delete()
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
            .fillMaxHeight(0.82f)
            .padding(bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (isRecording) {
                    discardVideoState.value = true
                    recordingState.value?.stop()
                }
                recordingFileState.value?.delete()
                onBack()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backBtn, tint = palette.textPrimary)
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = { isVideoMode = false },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (!isVideoMode) palette.accent else palette.textSecondary
                )
            ) {
                Text(strings.attachmentPhotoMode)
            }
            TextButton(
                onClick = { isVideoMode = true },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (isVideoMode) palette.accent else palette.textSecondary
                )
            ) {
                Text(strings.attachmentVideoMode)
            }
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(48.dp))
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
            if (!cameraReady && errorMessage == null) {
                CircularProgressIndicator(color = Color.White)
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
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color.Red))
                    Spacer(Modifier.width(7.dp))
                    Text(strings.attachmentVideoMode, color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isVideoMode) {
                IconButton(
                    onClick = ::stopOrStartVideo,
                    enabled = cameraReady,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(if (isRecording) palette.error else palette.accent)
                ) {
                    if (isRecording) {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(Color.White))
                    } else {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color.Red))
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
                                    if (panelDisposed) file.delete() else onCaptured(Uri.fromFile(file))
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    file.delete()
                                    errorMessage = exception.localizedMessage ?: strings.attachmentCameraPermission
                                }
                            }
                        )
                    },
                    enabled = cameraReady,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                ) {
                    Icon(AppIcons.CameraAlt, contentDescription = strings.attachmentTakePhoto, tint = palette.accentText)
                }
            }
        }
    }
}
