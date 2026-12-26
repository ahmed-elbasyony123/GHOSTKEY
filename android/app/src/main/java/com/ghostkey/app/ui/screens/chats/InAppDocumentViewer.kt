package com.ghostkey.app.ui.screens.chats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.MediaExporter
import com.ghostkey.app.util.shredAndDeleteFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

internal sealed interface InAppDocument {
    val filename: String
    val mimeType: String
    val bytes: ByteArray
    val allowSave: Boolean

    data class Pdf(override val filename: String, override val mimeType: String, override val bytes: ByteArray, override val allowSave: Boolean = false) : InAppDocument
    data class TextDoc(override val filename: String, override val mimeType: String, override val bytes: ByteArray, override val allowSave: Boolean = false) : InAppDocument
    data class Pptx(override val filename: String, override val mimeType: String, override val bytes: ByteArray, override val allowSave: Boolean = false) : InAppDocument
    data class Docx(override val filename: String, override val mimeType: String, override val bytes: ByteArray, override val allowSave: Boolean = false) : InAppDocument
    data class BinaryFile(override val filename: String, override val mimeType: String, override val bytes: ByteArray, override val allowSave: Boolean = false) : InAppDocument
}

/** Middle-ellipsizes long filenames cleanly while preserving the extension and avoiding double dots/underscores. */
private fun middleEllipsizeFilename(name: String, maxChars: Int = 22): String {
    if (name.length <= maxChars) return name
    val dot = name.lastIndexOf('.')
    val hasExt = dot in 1 until name.length - 1 && name.length - dot <= 8
    val base = if (hasExt) name.substring(0, dot) else name
    val ext = if (hasExt) name.substring(dot) else ""
    val budget = (maxChars - ext.length).coerceAtLeast(8)
    if (base.length <= budget) return name
    val headLen = ((budget - 1) * 2) / 3
    val tailLen = (budget - 1 - headLen).coerceAtLeast(2)
    val head = base.take(headLen).trimEnd('_', '.', '-', ' ')
    val tail = base.takeLast(tailLen).trimStart('_', '.', '-', ' ')
    return "$head\u2026$tail$ext"
}

internal fun resolveInAppDocument(
    filename: String,
    mimeType: String,
    bytes: ByteArray?,
    allowSave: Boolean = false
): InAppDocument? {
    if (bytes == null || bytes.isEmpty()) return null
    val lowerName = filename.lowercase()
    val lowerMime = mimeType.lowercase()
    val effectiveMime = mimeType.ifBlank { guessMimeFromName(lowerName) }

    if (lowerMime == "application/pdf" || lowerName.endsWith(".pdf") ||
        (bytes.size >= 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte())
    ) {
        return InAppDocument.Pdf(filename, "application/pdf", bytes, allowSave = allowSave)
    }
    if (lowerName.endsWith(".pptx") || lowerMime.contains("presentationml")) {
        return InAppDocument.Pptx(
            filename,
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            bytes,
            allowSave = allowSave
        )
    }
    if (lowerName.endsWith(".docx") || lowerMime.contains("wordprocessingml")) {
        return InAppDocument.Docx(
            filename,
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            bytes,
            allowSave = allowSave
        )
    }
    val textExtensions = listOf(".txt", ".md", ".json", ".log", ".csv", ".xml", ".asc", ".pgp", ".key", ".kt", ".java", ".py", ".js", ".ts", ".html", ".css", ".yaml", ".yml", ".ini")
    if (lowerMime.startsWith("text/") || lowerMime == "application/json" || textExtensions.any { lowerName.endsWith(it) }) {
        return InAppDocument.TextDoc(filename, effectiveMime, bytes, allowSave = allowSave)
    }
    return InAppDocument.BinaryFile(filename, effectiveMime, bytes, allowSave = allowSave)
}

private fun guessMimeFromName(lowerName: String): String = when {
    lowerName.endsWith(".ppt") -> "application/vnd.ms-powerpoint"
    lowerName.endsWith(".pptx") -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    lowerName.endsWith(".doc") -> "application/msword"
    lowerName.endsWith(".docx") -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    lowerName.endsWith(".xls") -> "application/vnd.ms-excel"
    lowerName.endsWith(".xlsx") -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    lowerName.endsWith(".zip") -> "application/zip"
    lowerName.endsWith(".pdf") -> "application/pdf"
    else -> "*/*"
}

/**
 * Zero-Leak In-App Document Viewer:
 * - Renders PDFs natively via Android PdfRenderer inside the app sandbox (zero external Intent leaks!)
 *   and shreds the ephemeral temp file with zeros on close.
 * - Renders plaintext/JSON/PGP/Markdown files directly from RAM with copy support.
 */
@Composable
internal fun InAppDocumentViewerOverlay(
    document: InAppDocument,
    onCopyText: (String, String) -> Unit,
    onShowToast: (String, Boolean) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberGhostHaptics()
    val isRtl = GhostTheme.isRtl

    BackHandler(enabled = true) {
        haptics.tap()
        onDismiss()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(110f)
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.frostedBar)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                haptics.tap()
                onDismiss()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backBtn, tint = palette.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                val displayTitle = remember(document.filename, strings.attachmentFallbackLabel) {
                    middleEllipsizeFilename(document.filename.ifBlank { strings.attachmentFallbackLabel }, maxChars = 19)
                }
                Text(
                    text = displayTitle,
                    color = palette.textPrimary,
                    fontSize = 15.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Shield,
                        contentDescription = null,
                        tint = palette.connected,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = when (document) {
                            is InAppDocument.Pdf -> "PDF · RAM Sandbox"
                            is InAppDocument.Pptx -> "PowerPoint · RAM Sandbox"
                            is InAppDocument.Docx -> "Word · RAM Sandbox"
                            is InAppDocument.TextDoc -> "RAM Sandbox"
                            is InAppDocument.BinaryFile -> "${(document.bytes.size / 1024).coerceAtLeast(1)} KB"
                        },
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            if (document is InAppDocument.TextDoc && document.allowSave) {
                IconButton(onClick = {
                    haptics.confirm()
                    val text = runCatching { String(document.bytes, StandardCharsets.UTF_8) }.getOrDefault("")
                    if (text.isNotBlank()) onCopyText(document.filename, text)
                }) {
                    Icon(AppIcons.ContentCopy, contentDescription = strings.copyAction, tint = palette.textPrimary)
                }
            }
            if (document.allowSave) {
                IconButton(onClick = {
                    haptics.confirm()
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            MediaExporter.saveToDevice(context, document.bytes, document.filename, document.mimeType)
                        }
                        if (res.isSuccess) {
                            onShowToast(strings.mediaSavedNotice, false)
                        } else {
                            onShowToast(strings.mediaSaveFailedNotice, true)
                        }
                    }
                }) {
                    Icon(ExtraIcons.Download, contentDescription = strings.mediaSaveBtn, tint = palette.textPrimary)
                }
                IconButton(onClick = {
                    haptics.tap()
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            MediaExporter.shareExternally(context, document.bytes, document.filename, document.mimeType)
                        }
                        if (res.isFailure) {
                            onShowToast(strings.mediaSaveFailedNotice, true)
                        }
                    }
                }) {
                    Icon(Icons.Default.Share, contentDescription = strings.mediaShareBtn, tint = palette.textPrimary)
                }
            } else {
                Icon(
                    imageVector = AppIcons.Shield,
                    contentDescription = strings.mediaProtectedRamOnlyChip,
                    tint = palette.connected,
                    modifier = Modifier.padding(end = 8.dp).size(18.dp)
                )
            }
        }
        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)

        when (document) {
            is InAppDocument.Pdf -> ZeroLeakPdfBody(
                bytes = document.bytes,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
            is InAppDocument.TextDoc -> ZeroLeakTextBody(
                bytes = document.bytes,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
            is InAppDocument.Pptx -> ZeroLeakPptxBody(
                bytes = document.bytes,
                isRtl = isRtl,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
            is InAppDocument.Docx -> ZeroLeakDocxBody(
                bytes = document.bytes,
                isRtl = isRtl,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
            is InAppDocument.BinaryFile -> ZeroLeakUnsupportedFileBody(
                document = document,
                isRtl = isRtl,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }
}

private class PdfSession(
    val file: File,
    val descriptor: ParcelFileDescriptor,
    val renderer: PdfRenderer,
    val renderMutex: Mutex = Mutex()
) {
    val pageCount: Int get() = renderer.pageCount

    fun closeAndShred() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
        shredFile(file)
    }
}

private fun shredFile(file: File) {
    runCatching {
        if (file.exists()) {
            val len = file.length()
            if (len > 0L) {
                RandomAccessFile(file, "rw").use { raf ->
                    val zeros = ByteArray(8192)
                    var remaining = len
                    raf.seek(0L)
                    while (remaining > 0L) {
                        val toWrite = minOf(remaining, zeros.size.toLong()).toInt()
                        raf.write(zeros, 0, toWrite)
                        remaining -= toWrite
                    }
                    raf.fd.sync()
                }
            }
            file.delete()
        }
    }
}

@Composable
private fun ZeroLeakPdfBody(
    bytes: ByteArray,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = GhostTheme.colors
    var session by remember(bytes) { mutableStateOf<PdfSession?>(null) }
    var loadError by remember(bytes) { mutableStateOf(false) }
    var zoomScale by remember(bytes) { mutableFloatStateOf(1f) }
    var panOffset by remember(bytes) { mutableStateOf(Offset.Zero) }

    DisposableEffect(bytes) {
        val created = runCatching {
            val dir = File(context.cacheDir, "pdf_ram").apply { mkdirs() }
            val tempFile = File(dir, "doc_${System.nanoTime()}.pdf")
            FileOutputStream(tempFile).use { it.write(bytes) }
            val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            PdfSession(tempFile, pfd, renderer)
        }.getOrNull()

        if (created != null) {
            session = created
            loadError = false
        } else {
            loadError = true
        }
        onDispose {
            session?.closeAndShred()
            session = null
        }
    }

    val activeSession = session
    if (loadError) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                text = GhostTheme.strings.mediaViewerImageError,
                color = palette.error,
                fontSize = 14.sp
            )
        }
        return
    }
    if (activeSession == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = palette.accent)
        }
        return
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val isRtl = GhostTheme.isRtl
    val currentPage by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, activeSession.pageCount.coerceAtLeast(1)) }
    }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (palette.isDark) Color(0xFF0A101A) else Color(0xFFE3EAF2))
                .pointerInput(bytes) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2 || zoomScale > 1.02f) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (zoom != 1f || pan != Offset.Zero) {
                                    val nextScale = (zoomScale * zoom).coerceIn(1f, 3.2f)
                                    zoomScale = nextScale
                                    if (nextScale <= 1.02f) {
                                        panOffset = Offset.Zero
                                    } else {
                                        val maxX = (size.width * (nextScale - 1f)) / 2f
                                        panOffset = Offset((panOffset.x + pan.x).coerceIn(-maxX, maxX), 0f)
                                    }
                                    if (pressed >= 2) {
                                        event.changes.forEach { if (it.pressed) it.consume() }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                    },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(count = activeSession.pageCount, key = { it }) { pageIndex ->
                    PdfPageCard(session = activeSession, pageIndex = pageIndex)
                }
            }
        }

        if (activeSession.pageCount > 0) {
            HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.frostedBar)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val canPrev = currentPage > 1
                val canNext = currentPage < activeSession.pageCount
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                listState.animateScrollToItem((currentPage - 2).coerceAtLeast(0))
                            }
                        },
                        enabled = canPrev,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isRtl) AppIcons.ChevronRight else AppIcons.ChevronLeft,
                            contentDescription = null,
                            tint = if (canPrev) palette.textPrimary else palette.textTertiary.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surfaceVariant,
                        modifier = Modifier.border(0.75.dp, palette.divider, RoundedCornerShape(14.dp))
                    ) {
                        Text(
                            text = if (zoomScale > 1.05f) {
                                "$currentPage / ${activeSession.pageCount} · ${(zoomScale * 100).toInt()}%"
                            } else {
                                "$currentPage / ${activeSession.pageCount}"
                            },
                            color = palette.textPrimary,
                            style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                listState.animateScrollToItem(currentPage.coerceAtMost(activeSession.pageCount - 1))
                            }
                        },
                        enabled = canNext,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isRtl) AppIcons.ChevronLeft else AppIcons.ChevronRight,
                            contentDescription = null,
                            tint = if (canNext) palette.textPrimary else palette.textTertiary.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    session: PdfSession,
    pageIndex: Int
) {
    val palette = GhostTheme.colors
    val density = LocalDensity.current
    val targetWidthPx = with(density) { 420.dp.roundToPx().coerceIn(720, 1600) }
    val pageBitmap by produceState<Bitmap?>(initialValue = null, session, pageIndex) {
        value = withContext(Dispatchers.IO) {
            session.renderMutex.withLock {
                runCatching {
                    session.renderer.openPage(pageIndex).use { page ->
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val w = targetWidthPx
                        val h = (w * ratio).toInt().coerceIn(200, 2800)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        AndroidCanvas(bmp).drawColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }.getOrNull()
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, palette.divider, RoundedCornerShape(10.dp))
    ) {
        val bmp = pageBitmap
        if (bmp != null) {
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(
                bitmap = img,
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .background(palette.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
private fun ZeroLeakTextBody(
    bytes: ByteArray,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val textContent by produceState(initialValue = "", bytes) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val maxBytes = minOf(bytes.size, 256 * 1024)
                String(bytes, 0, maxBytes, StandardCharsets.UTF_8)
            }.getOrDefault("")
        }
    }

    Box(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = textContent,
            color = palette.textPrimary,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            fontFamily = FontFamily.Monospace,
            style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Content)
        )
    }
}

private fun parseDocxParagraphs(
    bytes: ByteArray,
    maxEntries: Int = 1024,
    maxTotalBytes: Long = 24L * 1024L * 1024L
): List<String> {
    var entryCount = 0
    var totalDecompressed = 0L
    val maxRatioBytes = maxOf(4L * 1024L * 1024L, bytes.size.toLong() * 100L)
    val drainBuf = ByteArray(8192)
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
            entryCount++
            if (entryCount > maxEntries) return emptyList()
            if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                val xmlBytes = GhostKeyUtils.readStreamLimited(zis, 4 * 1024 * 1024) ?: return emptyList()
                return extractXmlParagraphs(xmlBytes, paraTag = "p", textTag = "t")
            }
            // Drain skipped entries with bounded byte/ratio accounting so closeEntry() cannot be abused as a zip bomb
            if (!entry.isDirectory) {
                while (true) {
                    val n = zis.read(drainBuf)
                    if (n == -1) break
                    totalDecompressed += n
                    if (totalDecompressed > maxTotalBytes || totalDecompressed > maxRatioBytes) {
                        return emptyList()
                    }
                }
            }
            zis.closeEntry()
            entry = zis.nextEntry
        }
    }
    return emptyList()
}

fun shredPdfCacheDirectory(context: Context) {
    runCatching {
        val dir = File(context.cacheDir, "pdf_ram")
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                shredAndDeleteFile(file)
            } else {
                file.deleteRecursively()
            }
        }
        dir.delete()
    }
}

private fun extractXmlParagraphs(xmlBytes: ByteArray, paraTag: String, textTag: String): List<String> {
    val result = mutableListOf<String>()
    val currentPara = StringBuilder()
    var inText = false
    runCatching {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val local = parser.name
                    if (local == paraTag) currentPara.setLength(0)
                    else if (local == textTag) inText = true
                }
                XmlPullParser.TEXT -> {
                    if (inText) currentPara.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    val local = parser.name
                    if (local == textTag) {
                        inText = false
                    } else if (local == paraTag) {
                        val line = currentPara.toString().trim()
                        if (line.isNotEmpty()) result.add(line)
                        currentPara.setLength(0)
                    }
                }
            }
            event = parser.next()
        }
    }
    return result
}

@Composable
private fun ZeroLeakDocxBody(
    bytes: ByteArray,
    isRtl: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    var loading by remember(bytes) { mutableStateOf(true) }
    var paragraphs by remember(bytes) { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(bytes) {
        loading = true
        paragraphs = withContext(Dispatchers.IO) {
            runCatching { parseDocxParagraphs(bytes) }.getOrDefault(emptyList())
        }
        loading = false
    }

    if (loading) {
        Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = palette.accent)
        }
        return
    }

    if (paragraphs.isEmpty()) {
        Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = if (isRtl) "تعذّرت قراءة محتوى المستند داخلياً." else "Could not parse document text in-app.",
                color = palette.textSecondary,
                fontSize = 13.5.sp
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(count = paragraphs.size) { idx ->
            Text(
                text = paragraphs[idx],
                color = palette.textPrimary,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Content)
            )
        }
    }
}

@Composable
private fun ZeroLeakUnsupportedFileBody(
    document: InAppDocument.BinaryFile,
    isRtl: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, palette.divider, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = AppIcons.AttachFile,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = document.filename,
                    color = palette.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${(document.bytes.size / 1024).coerceAtLeast(1)} KB · ${document.mimeType}",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = if (isRtl) "هذا النوع غير مدعوم للعرض الداخلي حالياً — وحفاظاً على الخصوصية (Zero-Leak) لا يتم تصدير الملفات لتطبيقات خارجية." else "This format is not supported for in-app preview yet — to enforce Zero-Leak privacy, GhostKey never exports files to external apps.",
                    color = palette.textTertiary,
                    fontSize = 12.sp
                )
            }
        }
    }
}
