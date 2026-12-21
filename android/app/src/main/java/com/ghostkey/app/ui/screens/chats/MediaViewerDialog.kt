package com.ghostkey.app.ui.screens.chats

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.MediaExporter
import com.ghostkey.app.util.MemoryMediaDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

sealed interface MediaViewerContent {
    data class Image(
        val bytes: ByteArray,
        val title: String,
        val subtitle: String? = null,
        val mimeType: String = "image/webp",
        val allowSave: Boolean = false
    ) : MediaViewerContent
    data class Video(
        val bytes: ByteArray,
        val title: String,
        val subtitle: String? = null,
        val mimeType: String = "video/mp4",
        val allowSave: Boolean = false
    ) : MediaViewerContent
}

@Composable
fun MediaViewerDialog(
    content: MediaViewerContent,
    onShowToast: (String, Boolean) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    MediaViewerDialog(
        items = listOf(content),
        initialIndex = 0,
        onShowToast = onShowToast,
        onDismiss = onDismiss
    )
}

/**
 * Fullscreen media viewer modeled directly after Telegram:
 * - Multi-item HorizontalPager across chat photos & videos (locked automatically when zoomed)
 * - Async bitmap decoding off main thread
 * - True edge-to-edge immersive window with vertical velocity-fling dismissal + threshold detent haptic
 * - Double-tap zoom + pinch-to-zoom on images; double-tap +/-5s seek + LTR thin scrubber on videos
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaViewerDialog(
    items: List<MediaViewerContent>,
    initialIndex: Int = 0,
    onShowToast: (String, Boolean) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return
    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { items.size })
    val haptics = rememberGhostHaptics()

    var visible by remember(items) { mutableStateOf(false) }
    var isDismissing by remember(items) { mutableStateOf(false) }
    var chromeVisible by remember(items) { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val swipeOffsetY = remember(items) { Animatable(0f) }
    val canSwipeToDismiss = remember(items) { mutableStateOf(true) }
    var crossedDismissDetent by remember(items) { mutableStateOf(false) }

    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }

    val dismissNow: () -> Unit = {
        if (!isDismissing) {
            haptics.tap()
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

    LaunchedEffect(items) {
        visible = true
    }

    val activeItem = items[pagerState.currentPage]
    val title = when (activeItem) {
        is MediaViewerContent.Image -> activeItem.title
        is MediaViewerContent.Video -> activeItem.title
    }
    val subtitle = when (activeItem) {
        is MediaViewerContent.Image -> activeItem.subtitle
        is MediaViewerContent.Video -> activeItem.subtitle
    }
    val pageCounter = if (items.size > 1) "${pagerState.currentPage + 1} / ${items.size}" else null

    val isDarkTheme = GhostTheme.colors.isDark
    val view = LocalView.current
    DisposableEffect(view, isDarkTheme) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
        onDispose {
            val w = (view.context as? Activity)?.window
            if (w != null) {
                val controller = WindowCompat.getInsetsController(w, view)
                controller.isAppearanceLightStatusBars = !isDarkTheme
                controller.isAppearanceLightNavigationBars = !isDarkTheme
            }
        }
    }

    BackHandler(enabled = true) {
        dismissNow()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
    ) {
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.95f, animationSpec = tween(180)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.93f, animationSpec = tween(150))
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
                                onDragStart = {
                                    tracker.resetTracking()
                                    crossedDismissDetent = false
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    val nextY = swipeOffsetY.value + dragAmount
                                    if (!crossedDismissDetent && abs(nextY) >= dismissThresholdPx) {
                                        crossedDismissDetent = true
                                        haptics.detent()
                                    } else if (crossedDismissDetent && abs(nextY) < dismissThresholdPx * 0.85f) {
                                        crossedDismissDetent = false
                                    }
                                    scope.launch { swipeOffsetY.snapTo(nextY) }
                                },
                                onDragEnd = {
                                    crossedDismissDetent = false
                                    val velocityY = tracker.calculateVelocity().y
                                    val cur = swipeOffsetY.value
                                    if (abs(cur) >= dismissThresholdPx || abs(velocityY) >= 750f) {
                                        haptics.tap()
                                        flingDismiss(if (abs(cur) > 12f) cur else velocityY)
                                    } else {
                                        scope.launch {
                                            swipeOffsetY.animateTo(
                                                0f,
                                                spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    crossedDismissDetent = false
                                    scope.launch {
                                        swipeOffsetY.animateTo(
                                            0f,
                                            spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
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
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = canSwipeToDismiss.value && !isDismissing,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (val pageItem = items[page]) {
                            is MediaViewerContent.Image -> FullscreenImage(
                                bytes = pageItem.bytes,
                                title = pageItem.title,
                                modifier = Modifier.fillMaxSize(),
                                onSingleTap = {
                                    haptics.tick()
                                    chromeVisible = !chromeVisible
                                },
                                onSwipeEnabledChange = { canSwipeToDismiss.value = it }
                            )
                            is MediaViewerContent.Video -> FullscreenVideo(
                                bytes = pageItem.bytes,
                                isActivePage = page == pagerState.currentPage,
                                controlsVisible = chromeVisible && dragDistance < 12f,
                                onControlsVisibilityChange = { chromeVisible = it },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                val context = LocalContext.current
                val strings = GhostTheme.strings
                AnimatedVisibility(
                    visible = chromeVisible && dragDistance < 12f && !isDismissing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150))
                ) {
                    val itemAllowSave = when (activeItem) {
                        is MediaViewerContent.Image -> activeItem.allowSave
                        is MediaViewerContent.Video -> activeItem.allowSave
                    }
                    MediaViewerTopBar(
                        title = title,
                        subtitle = if (activeItem is MediaViewerContent.Video) subtitle else null,
                        pageCounter = pageCounter,
                        allowSave = itemAllowSave,
                        onSave = {
                            scope.launch {
                                val (bytes, name, mime) = when (activeItem) {
                                    is MediaViewerContent.Image -> Triple(activeItem.bytes, activeItem.title, activeItem.mimeType)
                                    is MediaViewerContent.Video -> Triple(activeItem.bytes, activeItem.title, activeItem.mimeType)
                                }
                                val res = withContext(Dispatchers.IO) {
                                    MediaExporter.saveToDevice(context, bytes, name, mime)
                                }
                                if (res.isSuccess) {
                                    onShowToast(strings.mediaSavedNotice, false)
                                } else {
                                    onShowToast(strings.mediaSaveFailedNotice, true)
                                }
                            }
                        },
                        onShare = {
                            scope.launch {
                                val (bytes, name, mime) = when (activeItem) {
                                    is MediaViewerContent.Image -> Triple(activeItem.bytes, activeItem.title, activeItem.mimeType)
                                    is MediaViewerContent.Video -> Triple(activeItem.bytes, activeItem.title, activeItem.mimeType)
                                }
                                val res = withContext(Dispatchers.IO) {
                                    MediaExporter.shareExternally(context, bytes, name, mime)
                                }
                                if (res.isFailure) {
                                    onShowToast(strings.mediaSaveFailedNotice, true)
                                }
                            }
                        },
                        onDismiss = dismissNow
                    )
                }

                if (activeItem is MediaViewerContent.Image) {
                    AnimatedVisibility(
                        visible = chromeVisible && dragDistance < 12f && !isDismissing && !subtitle.isNullOrBlank(),
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(150))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                    )
                                )
                                .navigationBarsPadding()
                                .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 22.dp)
                        ) {
                            Text(
                                text = subtitle.orEmpty(),
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaViewerTopBar(
    title: String,
    subtitle: String?,
    pageCounter: String?,
    allowSave: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                val dotIdx = title.lastIndexOf('.')
                val hasExt = dotIdx in 1 until title.length - 1 && title.length - dotIdx <= 6
                val baseName = if (hasExt) title.substring(0, dotIdx) else title
                val extPart = if (hasExt) title.substring(dotIdx) else ""
                val isRtlName = baseName.any { ch ->
                    val dir = Character.getDirectionality(ch)
                    dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
                }
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isRtlName) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = baseName.trimEnd('.'),
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (extPart.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                MaterialSurface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White.copy(alpha = 0.15f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        0.5.dp,
                                        Color.White.copy(alpha = 0.25f)
                                    )
                                ) {
                                    Text(
                                        text = extPart,
                                        color = Color.White.copy(alpha = 0.92f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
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
            if (allowSave) {
                IconButton(onClick = onSave) {
                    Icon(
                        imageVector = ExtraIcons.Download,
                        contentDescription = strings.mediaSaveBtn,
                        tint = Color.White
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = strings.mediaShareBtn,
                        tint = Color.White
                    )
                }
            } else {
                MaterialSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.connected.copy(alpha = 0.25f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.24f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Shield,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = strings.mediaProtectedRamOnlyChip,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            if (!pageCounter.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(6.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    MaterialSurface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.24f))
                    ) {
                        Text(
                            text = "\u2066$pageCounter\u2069",
                            color = Color.White,
                            style = TabularMonoStyle.copy(fontSize = 11.5.sp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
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
    val bitmapState by produceState<Pair<Boolean, Bitmap?>>(initialValue = false to null, bytes) {
        val decoded = withContext(Dispatchers.Default) { decodeViewerBitmap(bytes) }
        value = true to decoded
    }
    val (decodedDone, bitmap) = bitmapState

    val scope = rememberCoroutineScope()
    val scaleAnim = remember(bytes) { Animatable(1f) }
    val offsetXAnim = remember(bytes) { Animatable(0f) }
    val offsetYAnim = remember(bytes) { Animatable(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    if (!decodedDone) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
        }
        return
    }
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
                        val pressedCount = event.changes.count { it.pressed }
                        val curScale = scaleAnim.value
                        // Only intercept when pinching (2+ fingers) or already zoomed in;
                        // at scale == 1f with 1 finger, let HorizontalPager & vertical swipe-to-dismiss handle drags cleanly!
                        if (pressedCount >= 2 || curScale > 1.02f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoom != 1f || pan != Offset.Zero) {
                                val nextScale = (curScale * zoom).coerceIn(1f, 5f)
                                if (curScale > 1.02f && nextScale <= 1.02f) {
                                    haptics.scrubTick()
                                }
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
                                event.changes.forEach { if (it.pressed) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(bytes) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { tapOffset ->
                        haptics.confirm()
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
    isActivePage: Boolean,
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
    var seekFlashText by remember(bytes) { mutableStateOf<String?>(null) }
    var playbackSpeed by remember(bytes) { mutableFloatStateOf(1f) }
    var fillScreen by remember(bytes) { mutableStateOf(false) }
    val latestControlsVisible by rememberUpdatedState(controlsVisible)
    val latestOnControlsChange by rememberUpdatedState(onControlsVisibilityChange)
    val latestPositionMs by rememberUpdatedState(positionMs)
    val latestIsReady by rememberUpdatedState(isReady)

    LaunchedEffect(isActivePage) {
        if (!isActivePage && isPlaying) {
            runCatching { player?.pause() }
            isPlaying = false
        }
    }

    LaunchedEffect(seekFlashText) {
        if (seekFlashText != null) {
            delay(650L)
            seekFlashText = null
        }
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
            if (isActivePage) {
                runCatching {
                    mp.start()
                    isPlaying = true
                }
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
        haptics.tap()
        if (isPlaying) {
            runCatching { currentPlayer.pause() }
            isPlaying = false
        } else if (videoSurface != null) {
            runCatching { currentPlayer.start() }
            isPlaying = true
        }
    }

    fun toggleMute() {
        haptics.tick()
        val next = !isMuted
        isMuted = next
        val vol = if (next) 0f else 1f
        player?.let { runCatching { it.setVolume(vol, vol) } }
    }

    fun cyclePlaybackSpeed() {
        haptics.tick()
        val next = when (playbackSpeed) {
            1f -> 1.5f
            1.5f -> 2f
            2f -> 0.5f
            else -> 1f
        }
        playbackSpeed = next
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            player?.let { mp ->
                runCatching {
                    val wasPlaying = mp.isPlaying
                    mp.playbackParams = mp.playbackParams.setSpeed(next)
                    if (!wasPlaying) mp.pause()
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier.pointerInput(bytes, durationMs) {
            detectTapGestures(
                onTap = {
                    haptics.tick()
                    latestOnControlsChange(!latestControlsVisible)
                },
                onDoubleTap = { offset ->
                    val curPlayer = player ?: return@detectTapGestures
                    if (!latestIsReady || durationMs <= 0L) return@detectTapGestures
                    val forward = offset.x > size.width / 2f
                    val deltaMs = if (forward) 5_000L else -5_000L
                    val target = (latestPositionMs + deltaMs).coerceIn(0L, durationMs)
                    haptics.confirm()
                    positionMs = target
                    runCatching { curPlayer.seekTo(target.toInt()) }
                    seekFlashText = if (forward) strings.seekForward5s else strings.seekBackward5s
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
        val (fitWidth, fitHeight) = if (aspectRatio >= boxRatio) {
            maxWidth to (maxWidth / aspectRatio)
        } else {
            (maxHeight * aspectRatio) to maxHeight
        }
        val fillFactor = if (aspectRatio >= boxRatio) {
            (maxHeight.value / fitHeight.value.coerceAtLeast(1f)).coerceIn(1f, 2.6f)
        } else {
            (maxWidth.value / fitWidth.value.coerceAtLeast(1f)).coerceIn(1f, 2.6f)
        }
        val animatedVideoScale by animateFloatAsState(
            targetValue = if (fillScreen) fillFactor else 1f,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "VideoFitFillScale"
        )
        val surfaceWidth = fitWidth
        val surfaceHeight = fitHeight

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
            modifier = Modifier
                .size(surfaceWidth, surfaceHeight)
                .graphicsLayer {
                    scaleX = animatedVideoScale
                    scaleY = animatedVideoScale
                }
        )

        androidx.compose.animation.AnimatedVisibility(
            visible = seekFlashText != null,
            enter = scaleIn(initialScale = 0.7f) + fadeIn(tween(120)),
            exit = fadeOut(tween(160))
        ) {
            MaterialSurface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.68f)
            ) {
                Text(
                    text = seekFlashText.orEmpty(),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        when {
            hasError -> Text(strings.mediaViewerVideoError, color = Color.White)
            !isReady -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Text(strings.mediaViewerLoading, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            }
            else -> AnimatedVisibility(
                visible = (controlsVisible || !isPlaying) && seekFlashText == null,
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.85f, animationSpec = tween(150)),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f, animationSpec = tween(150))
            ) {
                MaterialSurface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.48f),
                    modifier = Modifier.size(64.dp)
                ) {
                    IconButton(
                        onClick = ::togglePlayPause,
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
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.58f),
                                    Color.Black.copy(alpha = 0.86f)
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    if (isScrubbing) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            MaterialSurface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.Black.copy(alpha = 0.78f)
                            ) {
                                Text(
                                    text = "${formatMediaTime(positionMs)} / ${formatMediaTime(durationMs)}",
                                    color = Color.White,
                                    style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = ::togglePlayPause,
                            modifier = Modifier.size(40.dp)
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
                            style = TabularMonoStyle.copy(fontSize = 11.5.sp)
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
                            style = TabularMonoStyle.copy(fontSize = 11.5.sp)
                        )
                        // Speed cycle pill (0.5x / 1x / 1.5x / 2x)
                        val speedLabel = if (playbackSpeed == playbackSpeed.toInt().toFloat()) {
                            "${playbackSpeed.toInt()}x"
                        } else {
                            "${playbackSpeed}x"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = if (playbackSpeed != 1f) 0.28f else 0.14f))
                                .clickable { cyclePlaybackSpeed() }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = speedLabel,
                                color = Color.White,
                                style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                        // Fit / Fill aspect toggle
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = if (fillScreen) 0.28f else 0.14f))
                                .clickable {
                                    haptics.tick()
                                    fillScreen = !fillScreen
                                }
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (fillScreen) "FIT" else "FILL",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = ::toggleMute,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (isMuted) AppIcons.VolumeOff else AppIcons.VolumeUp,
                                contentDescription = strings.muteToggleLabel,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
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
    val haptics = rememberGhostHaptics()
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    var lastBucket by remember(durationMs) { mutableIntStateOf(-1) }

    fun updateFromX(x: Float, widthPx: Int, withHaptic: Boolean = false) {
        if (widthPx <= 0 || durationMs <= 0L) return
        val fraction = (x / widthPx.toFloat()).coerceIn(0f, 1f)
        if (withHaptic) {
            val bucket = (fraction * 20).toInt()
            if (bucket != lastBucket) {
                lastBucket = bucket
                haptics.scrubTick()
            }
        }
        onSeek((durationMs * fraction).toLong())
    }

    Canvas(
        modifier = modifier
            .height(28.dp)
            .semantics { contentDescription = seekDescription }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    haptics.scrubTick()
                    updateFromX(offset.x, size.width)
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onScrubbingChange(true)
                        haptics.scrubTick()
                        updateFromX(offset.x, size.width, withHaptic = true)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateFromX(change.position.x, size.width, withHaptic = true)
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

    val sample = GhostKeyUtils.calculateInSampleSize(bounds.outWidth, bounds.outHeight, 2560)
    val raw = BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
    ) ?: return null

    val orientation = runCatching {
        android.media.ExifInterface(java.io.ByteArrayInputStream(bytes))
            .getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )
    }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)

    val matrix = android.graphics.Matrix()
    when (orientation) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return raw
    }
    return runCatching {
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
            if (it !== raw) raw.recycle()
        }
    }.getOrDefault(raw)
}

private fun formatMediaTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}
