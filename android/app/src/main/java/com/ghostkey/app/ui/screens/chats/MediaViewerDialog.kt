package com.ghostkey.app.ui.screens.chats

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface as MaterialSurface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.MemoryMediaDataSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

sealed interface MediaViewerContent {
    data class Image(val bytes: ByteArray, val title: String, val subtitle: String? = null) : MediaViewerContent
    data class Video(val bytes: ByteArray, val title: String, val subtitle: String? = null) : MediaViewerContent
}

/**
 * Fullscreen media viewer modeled directly after WhatsApp & Telegram:
 * - True edge-to-edge immersive window (transparent behind drag, hides system bars on tap)
 * - Swipe UP or DOWN with velocity-fling dismissal that shrinks & rounds media while revealing chat underneath
 * - Double-tap zooms smoothly into the exact tapped point; pinch-to-zoom + bounded pan
 * - Auto-playing video with custom thin scrubber, play/pause center pill, and mute toggle
 */
@Composable
fun MediaViewerDialog(
    content: MediaViewerContent,
    onDismiss: () -> Unit
) {
    var visible by remember(content) { mutableStateOf(false) }
    var isDismissing by remember(content) { mutableStateOf(false) }
    var chromeVisible by remember(content) { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val swipeOffsetY = remember(content) { Animatable(0f) }
    val canSwipeToDismiss = remember(content) { mutableStateOf(true) }

    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }

    val dismissNow: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            visible = false
            scope.launch {
                delay(160L)
                onDismiss()
            }
        }
    }

    val flingDismiss: (Float) -> Unit = { direction ->
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                val target = (if (direction == 0f) 1f else sign(direction)) * screenHeightPx * 1.05f
                swipeOffsetY.animateTo(target, tween(170, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }

    LaunchedEffect(content) {
        visible = true
    }

    val title = when (content) {
        is MediaViewerContent.Image -> content.title
        is MediaViewerContent.Video -> content.title
    }
    val subtitle = when (content) {
        is MediaViewerContent.Image -> content.subtitle
        is MediaViewerContent.Video -> content.subtitle
    }

    Dialog(
        onDismissRequest = dismissNow,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Configure true transparent immersive window (just like WhatsApp/Telegram)
        val view = LocalView.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            if (dialogWindow != null) {
                dialogWindow.setDimAmount(0f)
                dialogWindow.setBackgroundDrawableResource(android.R.color.transparent)
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                @Suppress("DEPRECATION")
                dialogWindow.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                dialogWindow.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    dialogWindow.attributes = dialogWindow.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            }
            onDispose {
                if (dialogWindow != null) {
                    WindowCompat.getInsetsController(dialogWindow, view)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        // Hide/show system status + navigation bars in sync with chromeVisible
        LaunchedEffect(dialogWindow, chromeVisible) {
            if (dialogWindow != null) {
                val controller = WindowCompat.getInsetsController(dialogWindow, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (chromeVisible) {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f, animationSpec = tween(150))
        ) {
            val dragDistance = abs(swipeOffsetY.value)
            val dragProgress = (dragDistance / 460f).coerceIn(0f, 1f)
            val backdropAlpha = (1f - dragProgress * 0.85f).coerceIn(0f, 1f)
            val dragScale = (1f - dragProgress * 0.14f).coerceIn(0.84f, 1f)
            val cornerRadiusDp = (dragProgress * 22f).dp

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = backdropAlpha))
                    .pointerInput(canSwipeToDismiss.value, isDismissing) {
                        if (canSwipeToDismiss.value && !isDismissing) {
                            val tracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = { tracker.resetTracking() },
                                onVerticalDrag = { change, dragAmount ->
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    scope.launch {
                                        swipeOffsetY.snapTo(swipeOffsetY.value + dragAmount)
                                    }
                                },
                                onDragEnd = {
                                    val velocityY = tracker.calculateVelocity().y
                                    val cur = swipeOffsetY.value
                                    if (abs(cur) >= dismissThresholdPx || abs(velocityY) >= 750f) {
                                        flingDismiss(if (abs(cur) > 12f) cur else velocityY)
                                    } else {
                                        scope.launch {
                                            swipeOffsetY.animateTo(
                                                0f,
                                                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        swipeOffsetY.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                                        )
                                    }
                                }
                            )
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = swipeOffsetY.value
                            scaleX = dragScale
                            scaleY = dragScale
                        }
                        .clip(RoundedCornerShape(cornerRadiusDp)),
                    contentAlignment = Alignment.Center
                ) {
                    when (content) {
                        is MediaViewerContent.Image -> FullscreenImage(
                            bytes = content.bytes,
                            title = content.title,
                            modifier = Modifier.fillMaxSize(),
                            onSingleTap = { chromeVisible = !chromeVisible },
                            onSwipeEnabledChange = { canSwipeToDismiss.value = it }
                        )
                        is MediaViewerContent.Video -> FullscreenVideo(
                            bytes = content.bytes,
                            controlsVisible = chromeVisible && dragDistance < 12f,
                            onControlsVisibilityChange = { chromeVisible = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                AnimatedVisibility(
                    visible = chromeVisible && dragDistance < 12f && !isDismissing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150))
                ) {
                    MediaViewerTopBar(
                        title = title,
                        subtitle = subtitle,
                        onDismiss = dismissNow
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaViewerTopBar(
    title: String,
    subtitle: String?,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.72f),
                        Color.Black.copy(alpha = 0.35f),
                        Color.Transparent
                    )
                )
            )
            .statusBarsPadding()
            .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = GhostTheme.strings.mediaViewerClose,
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FullscreenImage(
    bytes: ByteArray,
    title: String,
    modifier: Modifier,
    onSingleTap: () -> Unit,
    onSwipeEnabledChange: (Boolean) -> Unit
) {
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val bitmap = remember(bytes) { decodeViewerBitmap(bytes) }
    val scope = rememberCoroutineScope()
    val scaleAnim = remember(bytes) { Animatable(1f) }
    val offsetXAnim = remember(bytes) { Animatable(0f) }
    val offsetYAnim = remember(bytes) { Animatable(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    if (bitmap == null) {
        Text(
            text = strings.mediaViewerImageError,
            color = Color.White,
            modifier = modifier.wrapContentSize(Alignment.Center)
        )
        return
    }

    fun clampOffset(rawX: Float, rawY: Float, targetScale: Float): Offset {
        if (targetScale <= 1.01f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val fitScale = min(
            containerSize.width / bitmap.width.toFloat(),
            containerSize.height / bitmap.height.toFloat()
        )
        val maxX = max(0f, (bitmap.width * fitScale * targetScale - containerSize.width) / 2f)
        val maxY = max(0f, (bitmap.height * fitScale * targetScale - containerSize.height) / 2f)
        return Offset(rawX.coerceIn(-maxX, maxX), rawY.coerceIn(-maxY, maxY))
    }

    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = title,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .onSizeChanged { containerSize = it }
            .pointerInput(bytes) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val canceled = event.changes.any { it.isConsumed }
                        if (!canceled) {
                            val activePointers = event.changes.count { it.pressed }
                            val isMultiTouch = activePointers > 1
                            val isZoomed = scaleAnim.value > 1.02f
                            if (isMultiTouch || isZoomed) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val curScale = scaleAnim.value
                                val nextScale = (curScale * zoom).coerceIn(1f, 5f)
                                onSwipeEnabledChange(nextScale <= 1.02f)

                                val center = Offset(size.width / 2f, size.height / 2f)
                                val zoomRatio = if (curScale > 0f) nextScale / curScale else 1f
                                val focusShift = (centroid - center) * (1f - zoomRatio)
                                val target = clampOffset(
                                    offsetXAnim.value * zoomRatio + focusShift.x + pan.x,
                                    offsetYAnim.value * zoomRatio + focusShift.y + pan.y,
                                    nextScale
                                )
                                scope.launch {
                                    scaleAnim.snapTo(nextScale)
                                    offsetXAnim.snapTo(target.x)
                                    offsetYAnim.snapTo(target.y)
                                }
                                if (zoom != 1f || pan != Offset.Zero) {
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(bytes) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { tapOffset ->
                        haptics.tap()
                        scope.launch {
                            val spec = tween<Float>(250, easing = FastOutSlowInEasing)
                            if (scaleAnim.value > 1.05f) {
                                onSwipeEnabledChange(true)
                                launch { scaleAnim.animateTo(1f, spec) }
                                launch { offsetXAnim.animateTo(0f, spec) }
                                launch { offsetYAnim.animateTo(0f, spec) }
                            } else {
                                val targetScale = 2.6f
                                onSwipeEnabledChange(false)
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val target = clampOffset(
                                    (center.x - tapOffset.x) * (targetScale - 1f),
                                    (center.y - tapOffset.y) * (targetScale - 1f),
                                    targetScale
                                )
                                launch { scaleAnim.animateTo(targetScale, spec) }
                                launch { offsetXAnim.animateTo(target.x, spec) }
                                launch { offsetYAnim.animateTo(target.y, spec) }
                            }
                        }
                    }
                )
            }
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
                translationX = offsetXAnim.value
                translationY = offsetYAnim.value
            }
    )
}

@Composable
private fun FullscreenVideo(
    bytes: ByteArray,
    controlsVisible: Boolean,
    onControlsVisibilityChange: (Boolean) -> Unit,
    modifier: Modifier
) {
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    var player by remember(bytes) { mutableStateOf<MediaPlayer?>(null) }
    var videoSurface by remember(bytes) { mutableStateOf<Surface?>(null) }
    var isReady by remember(bytes) { mutableStateOf(false) }
    var isPlaying by remember(bytes) { mutableStateOf(false) }
    var isMuted by remember(bytes) { mutableStateOf(false) }
    var isScrubbing by remember(bytes) { mutableStateOf(false) }
    var hasError by remember(bytes) { mutableStateOf(false) }
    var durationMs by remember(bytes) { mutableLongStateOf(0L) }
    var positionMs by remember(bytes) { mutableLongStateOf(0L) }
    var videoWidth by remember(bytes) { mutableIntStateOf(0) }
    var videoHeight by remember(bytes) { mutableIntStateOf(0) }
    var seekBadgeSec by remember(bytes) { mutableIntStateOf(0) }
    var seekBadgeKey by remember(bytes) { mutableIntStateOf(0) }

    LaunchedEffect(seekBadgeKey) {
        if (seekBadgeKey > 0) {
            delay(650L)
            seekBadgeSec = 0
        }
    }

    fun seekByDelta(deltaMs: Long) {
        if (durationMs <= 0L) return
        val current = player?.currentPosition?.toLong()?.coerceAtLeast(0L) ?: positionMs
        val target = (current + deltaMs).coerceIn(0L, durationMs)
        positionMs = target
        player?.let { runCatching { it.seekTo(target.toInt()) } }
        haptics.tick()
        seekBadgeSec = (deltaMs / 1000L).toInt()
        seekBadgeKey++
    }

    DisposableEffect(bytes) {
        val source = MemoryMediaDataSource(bytes)
        val mediaPlayer = MediaPlayer()
        var released = false
        player = mediaPlayer
        mediaPlayer.setOnPreparedListener { mp ->
            durationMs = mp.duration.toLong().coerceAtLeast(0L)
            isReady = true
            videoSurface?.let { surface -> runCatching { mp.setSurface(surface) } }
            val vol = if (isMuted) 0f else 1f
            runCatching { mp.setVolume(vol, vol) }
            runCatching {
                mp.start()
                isPlaying = true
            }
        }
        mediaPlayer.setOnVideoSizeChangedListener { _, width, height ->
            videoWidth = width
            videoHeight = height
        }
        mediaPlayer.setOnCompletionListener { mp ->
            isPlaying = false
            positionMs = 0L
            runCatching { mp.seekTo(0) }
            onControlsVisibilityChange(true)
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

    LaunchedEffect(player, isPlaying, isScrubbing) {
        while (isPlaying && !isScrubbing) {
            positionMs = player?.currentPosition?.toLong()?.coerceAtLeast(0L) ?: 0L
            delay(150L)
        }
    }

    LaunchedEffect(isPlaying, controlsVisible, isScrubbing) {
        if (isPlaying && controlsVisible && !isScrubbing) {
            delay(2_600L)
            onControlsVisibilityChange(false)
        }
    }

    fun togglePlayPause() {
        val currentPlayer = player ?: return
        if (isPlaying) {
            runCatching { currentPlayer.pause() }
            isPlaying = false
        } else if (videoSurface != null) {
            runCatching { currentPlayer.start() }
            isPlaying = true
        }
    }

    fun toggleMute() {
        val next = !isMuted
        isMuted = next
        val vol = if (next) 0f else 1f
        player?.let { runCatching { it.setVolume(vol, vol) } }
    }

    BoxWithConstraints(
        modifier = modifier.pointerInput(bytes, durationMs) {
            detectTapGestures(
                onTap = { onControlsVisibilityChange(!controlsVisible) },
                onDoubleTap = { tapOffset ->
                    when {
                        tapOffset.x < size.width * 0.40f -> seekByDelta(-10_000L)
                        tapOffset.x > size.width * 0.60f -> seekByDelta(10_000L)
                        else -> togglePlayPause()
                    }
                }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        val aspectRatio = if (videoWidth > 0 && videoHeight > 0) {
            videoWidth.toFloat() / videoHeight.toFloat()
        } else {
            16f / 9f
        }
        val boxRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else aspectRatio
        val (surfaceWidth, surfaceHeight) = if (aspectRatio >= boxRatio) {
            maxWidth to (maxWidth / aspectRatio)
        } else {
            (maxHeight * aspectRatio) to maxHeight
        }

        AndroidView(
            factory = { viewContext ->
                TextureView(viewContext).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surfaceTexture: SurfaceTexture,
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
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) = Unit

                        override fun onSurfaceTextureDestroyed(
                            surfaceTexture: SurfaceTexture
                        ): Boolean {
                            player?.let { runCatching { it.setSurface(null) } }
                            videoSurface?.release()
                            videoSurface = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.size(surfaceWidth, surfaceHeight)
        )

        when {
            hasError -> Text(strings.mediaViewerVideoError, color = Color.White)
            !isReady -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Text(strings.mediaViewerLoading, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            }
            else -> androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible || !isPlaying,
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.85f, animationSpec = tween(150)),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f, animationSpec = tween(150))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    MaterialSurface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier
                            .size(46.dp)
                            .clickable(enabled = durationMs > 0L) { seekByDelta(-10_000L) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("-10s", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    MaterialSurface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                togglePlayPause()
                            },
                            enabled = videoSurface != null,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = if (isPlaying) AppIcons.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) strings.mediaViewerPause else strings.mediaViewerPlay,
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    MaterialSurface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier
                            .size(46.dp)
                            .clickable(enabled = durationMs > 0L) { seekByDelta(10_000L) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("+10s", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = seekBadgeSec != 0,
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.78f, animationSpec = GhostSprings.Bouncy),
            exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(if (seekBadgeSec < 0) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 36.dp)
        ) {
            MaterialSurface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (seekBadgeSec > 0) "+${seekBadgeSec}s" else "${seekBadgeSec}s",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isReady && !hasError && controlsVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black.copy(alpha = 0.82f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = ::togglePlayPause,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) AppIcons.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) strings.mediaViewerPause else strings.mediaViewerPlay,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = formatMediaTime(positionMs),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    ThinVideoScrubber(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        isScrubbing = isScrubbing,
                        seekDescription = strings.mediaViewerSeek,
                        onScrubbingChange = { isScrubbing = it },
                        onSeek = { targetMs ->
                            positionMs = targetMs
                            player?.let { runCatching { it.seekTo(targetMs.toInt()) } }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatMediaTime(durationMs),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    IconButton(
                        onClick = ::toggleMute,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isMuted) AppIcons.VolumeOff else AppIcons.VolumeUp,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinVideoScrubber(
    positionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    seekDescription: String,
    onScrubbingChange: (Boolean) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    fun updateFromX(x: Float, widthPx: Int) {
        if (widthPx <= 0 || durationMs <= 0L) return
        val fraction = (x / widthPx.toFloat()).coerceIn(0f, 1f)
        onSeek((durationMs * fraction).toLong())
    }

    Canvas(
        modifier = modifier
            .height(28.dp)
            .semantics { contentDescription = seekDescription }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    updateFromX(offset.x, size.width)
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onScrubbingChange(true)
                        updateFromX(offset.x, size.width)
                    },
                    onHorizontalDrag = { change, _ ->
                        updateFromX(change.position.x, size.width)
                    },
                    onDragEnd = { onScrubbingChange(false) },
                    onDragCancel = { onScrubbingChange(false) }
                )
            }
    ) {
        val trackHeight = 3.dp.toPx()
        val cy = size.height / 2f
        val thumbRadius = if (isScrubbing) 8.dp.toPx() else 6.dp.toPx()
        val activeX = size.width * progress

        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(0f, cy - trackHeight / 2f),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(0f, cy - trackHeight / 2f),
            size = Size(activeX, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        )
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(activeX.coerceIn(thumbRadius, max(thumbRadius, size.width - thumbRadius)), cy)
        )
    }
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
