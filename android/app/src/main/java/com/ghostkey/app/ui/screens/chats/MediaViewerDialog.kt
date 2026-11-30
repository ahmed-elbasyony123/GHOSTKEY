package com.ghostkey.app.ui.screens.chats

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface as MaterialSurface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ghostkey.app.ui.theme.GhostTheme
import kotlin.math.max
import kotlin.math.min

sealed interface MediaViewerContent {
    data class Image(val bytes: ByteArray, val title: String) : MediaViewerContent
    data class Video(val bytes: ByteArray, val title: String) : MediaViewerContent
}

@Composable
fun MediaViewerDialog(
    content: MediaViewerContent,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            when (content) {
                is MediaViewerContent.Image -> FullscreenImage(content.bytes, content.title)
                is MediaViewerContent.Video -> FullscreenVideo(content.bytes, content.title)
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = GhostTheme.strings.mediaViewerClose,
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun FullscreenImage(bytes: ByteArray, title: String) {
    val strings = GhostTheme.strings
    val bitmap = remember(bytes) { decodeViewerBitmap(bytes) }
    var scale by remember(bytes) { mutableFloatStateOf(1f) }
    var offset by remember(bytes) { mutableStateOf(Offset.Zero) }

    if (bitmap == null) {
        Text(
            text = strings.mediaViewerImageError,
            color = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .wrapContentSize(Alignment.Center)
        )
        return
    }

    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = title,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(bytes) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = nextScale
                    if (nextScale <= 1f) {
                        offset = Offset.Zero
                    } else {
                        val fitScale = min(
                            size.width / bitmap.width.toFloat(),
                            size.height / bitmap.height.toFloat()
                        )
                        val maxX = max(0f, (bitmap.width * fitScale * nextScale - size.width) / 2f)
                        val maxY = max(0f, (bitmap.height * fitScale * nextScale - size.height) / 2f)
                        offset = Offset(
                            (offset.x + pan.x).coerceIn(-maxX, maxX),
                            (offset.y + pan.y).coerceIn(-maxY, maxY)
                        )
                    }
                }
            }
            .pointerInput(bytes) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        scale = 2.5f
                    }
                })
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
    )
}

@Composable
private fun FullscreenVideo(bytes: ByteArray, title: String) {
    val strings = GhostTheme.strings
    var player by remember(bytes) { mutableStateOf<MediaPlayer?>(null) }
    var videoSurface by remember(bytes) { mutableStateOf<Surface?>(null) }
    var isReady by remember(bytes) { mutableStateOf(false) }
    var isPlaying by remember(bytes) { mutableStateOf(false) }
    var hasError by remember(bytes) { mutableStateOf(false) }
    var durationMs by remember(bytes) { mutableLongStateOf(0L) }
    var positionMs by remember(bytes) { mutableLongStateOf(0L) }

    AndroidView(
        factory = { viewContext ->
            TextureView(viewContext).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surfaceTexture: android.graphics.SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        val oldSurface = videoSurface
                        val newSurface = Surface(surfaceTexture)
                        videoSurface = newSurface
                        player?.let { runCatching { it.setSurface(newSurface) } }
                        oldSurface?.release()
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surfaceTexture: android.graphics.SurfaceTexture,
                        width: Int,
                        height: Int
                    ) = Unit

                    override fun onSurfaceTextureDestroyed(
                        surfaceTexture: android.graphics.SurfaceTexture
                    ): Boolean {
                        player?.let { runCatching { it.setSurface(null) } }
                        videoSurface?.release()
                        videoSurface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(
                        surfaceTexture: android.graphics.SurfaceTexture
                    ) = Unit
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    )

    DisposableEffect(bytes) {
        val source = MemoryVideoDataSource(bytes)
        val mediaPlayer = MediaPlayer()
        var released = false
        player = mediaPlayer
        mediaPlayer.setOnPreparedListener {
            durationMs = it.duration.toLong().coerceAtLeast(0L)
            isReady = true
            videoSurface?.let { surface -> it.setSurface(surface) }
        }
        mediaPlayer.setOnCompletionListener {
            isPlaying = false
            positionMs = 0L
            it.seekTo(0)
        }
        mediaPlayer.setOnErrorListener { _, _, _ ->
            hasError = true
            isPlaying = false
            true
        }
        try {
            mediaPlayer.setDataSource(source)
            mediaPlayer.prepareAsync()
        } catch (_: Exception) {
            hasError = true
            mediaPlayer.release()
            released = true
            player = null
        }

        onDispose {
            if (!released) mediaPlayer.release()
            source.close()
            if (player === mediaPlayer) player = null
        }
    }

    LaunchedEffect(player, isPlaying) {
        while (isPlaying) {
            positionMs = player?.currentPosition?.toLong()?.coerceAtLeast(0L) ?: 0L
            kotlinx.coroutines.delay(250L)
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(start = 16.dp, top = 18.dp, end = 64.dp)
        )

        when {
            hasError -> Text(strings.mediaViewerVideoError, color = Color.White)
            !isReady -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White)
                Spacer(modifier = Modifier.height(12.dp))
                Text(strings.mediaViewerLoading, color = Color.White, fontSize = 13.sp)
            }
            else -> MaterialSurface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                IconButton(
                    onClick = {
                        val currentPlayer = player ?: return@IconButton
                        if (isPlaying) {
                            currentPlayer.pause()
                            isPlaying = false
                        } else if (videoSurface != null) {
                            currentPlayer.start()
                            isPlaying = true
                        }
                    },
                    enabled = videoSurface != null
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) strings.mediaViewerPause else strings.mediaViewerPlay,
                        tint = Color.White
                    )
                }
            }
        }

        if (isReady && !hasError) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Slider(
                    value = positionMs.toFloat().coerceIn(0f, max(1f, durationMs.toFloat())),
                    onValueChange = { value ->
                        positionMs = value.toLong()
                        player?.seekTo(positionMs.toInt())
                    },
                    valueRange = 0f..max(1f, durationMs.toFloat()),
                    enabled = durationMs > 0,
                    modifier = Modifier.semantics {
                        contentDescription = strings.mediaViewerSeek
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatMediaTime(positionMs), color = Color.White, fontSize = 12.sp)
                    Text(formatMediaTime(durationMs), color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }
}

private class MemoryVideoDataSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0 || position >= bytes.size.toLong()) return -1
        val count = minOf(size, bytes.size - position.toInt())
        System.arraycopy(bytes, position.toInt(), buffer, offset, count)
        return count
    }

    override fun getSize(): Long = bytes.size.toLong()

    override fun close() = Unit
}

private fun decodeViewerBitmap(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > 2560 || bounds.outHeight / sample > 2560) {
        sample *= 2
    }
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
    )
}

private fun formatMediaTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1_000L).coerceAtLeast(0L)
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
