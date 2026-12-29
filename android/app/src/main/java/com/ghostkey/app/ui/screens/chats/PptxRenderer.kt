package com.ghostkey.app.ui.screens.chats

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Xml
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

private const val EMU_PER_POINT = 12_700f

private data class PptxBox(
    val xFrac: Float,
    val yFrac: Float,
    val wFrac: Float,
    val hFrac: Float
)

private sealed interface PptxFill {
    data class Solid(val color: Color) : PptxFill
    data class LinearGradient(val colors: List<Color>, val angleDeg: Float) : PptxFill
}

private data class PptxRun(
    val text: String,
    val fontSizePt: Float,
    val bold: Boolean,
    val italic: Boolean,
    val underline: Boolean,
    val color: Color
)

private data class PptxParagraph(
    val align: TextAlign,
    val isRtl: Boolean,
    val runs: List<PptxRun>
)

private enum class PptxShapeKind { RECT, ROUND_RECT, ELLIPSE }

private sealed interface PptxElement {
    val box: PptxBox

    data class ShapeText(
        override val box: PptxBox,
        val kind: PptxShapeKind,
        val fill: PptxFill?,
        val strokeColor: Color?,
        val strokePt: Float,
        val anchor: Alignment,
        val padLeftPt: Float,
        val padTopPt: Float,
        val padRightPt: Float,
        val padBottomPt: Float,
        val paragraphs: List<PptxParagraph>
    ) : PptxElement

    data class Picture(
        override val box: PptxBox,
        val bitmap: Bitmap
    ) : PptxElement

    data class Table(
        override val box: PptxBox,
        val colFractions: List<Float>,
        val rows: List<List<TableCell>>
    ) : PptxElement
}

private data class TableCell(
    val text: String,
    val fill: Color?,
    val textColor: Color,
    val bold: Boolean,
    val fontSizePt: Float,
    val align: TextAlign
)

private data class PptxSlidePage(
    val number: Int,
    val backgroundFill: PptxFill,
    val backgroundBitmap: Bitmap?,
    val elements: List<PptxElement>
)

private data class PptxDeck(
    val slideWidthPt: Float,
    val slideHeightPt: Float,
    val slides: List<PptxSlidePage>
) {
    val aspectRatio: Float get() = (slideWidthPt / slideHeightPt.coerceAtLeast(1f)).coerceIn(0.6f, 2.5f)
}

private data class PlaceholderSpec(
    val key: String,
    val box: PptxBox?,
    val defaultFontPt: Float,
    val defaultColor: Color,
    val defaultBold: Boolean,
    val defaultAlign: TextAlign,
    val defaultAnchor: Alignment
)

private data class RawXfrm(
    val x: Long,
    val y: Long,
    val cx: Long,
    val cy: Long
)

private data class TransformScope(
    val offsetX: Long,
    val offsetY: Long,
    val scaleX: Float,
    val scaleY: Float
) {
    fun mapX(emuX: Long): Long = offsetX + (emuX * scaleX).toLong()
    fun mapY(emuY: Long): Long = offsetY + (emuY * scaleY).toLong()
    fun mapW(emuW: Long): Long = (emuW * scaleX).toLong()
    fun mapH(emuH: Long): Long = (emuH * scaleY).toLong()
}

private fun normalizeZipPath(baseDir: String, relativeTarget: String): String {
    val cleaned = relativeTarget.replace('\\', '/')
    val combined = if (cleaned.startsWith("/")) {
        cleaned.removePrefix("/")
    } else if (baseDir.isBlank()) {
        cleaned
    } else {
        "$baseDir/$cleaned"
    }
    val stack = mutableListOf<String>()
    for (part in combined.split('/')) {
        when (part) {
            "", "." -> Unit
            ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            else -> stack.add(part)
        }
    }
    return stack.joinToString("/")
}

private fun relsPathForPart(partPath: String): String {
    val dir = partPath.substringBeforeLast('/', "")
    val name = partPath.substringAfterLast('/')
    return if (dir.isBlank()) "_rels/$name.rels" else "$dir/_rels/$name.rels"
}

private fun parseRelsMap(relBytes: ByteArray?, partPath: String): Map<String, Pair<String, String>> {
    if (relBytes == null) return emptyMap()
    val baseDir = partPath.substringBeforeLast('/', "")
    val result = mutableMapOf<String, Pair<String, String>>()
    runCatching {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(relBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.endsWith("Relationship")) {
                val id = parser.getAttributeValue(null, "Id").orEmpty()
                val type = parser.getAttributeValue(null, "Type").orEmpty()
                val target = parser.getAttributeValue(null, "Target").orEmpty()
                val targetMode = parser.getAttributeValue(null, "TargetMode").orEmpty()
                if (id.isNotBlank() && target.isNotBlank() && !targetMode.equals("External", ignoreCase = true)) {
                    result[id] = type to normalizeZipPath(baseDir, target)
                }
            }
            event = parser.next()
        }
    }
    return result
}

private fun parseThemeColors(themeBytes: ByteArray?): Map<String, Color> {
    val map = mutableMapOf(
        "dk1" to Color(0xFF1A1A1A),
        "lt1" to Color.White,
        "dk2" to Color(0xFF2B3A4A),
        "lt2" to Color(0xFFEAEFF5),
        "accent1" to Color(0xFF22B2F5),
        "accent2" to Color(0xFFF5A623),
        "accent3" to Color(0xFF22B853),
        "accent4" to Color(0xFF6B7FD7),
        "accent5" to Color(0xFFE05A47),
        "accent6" to Color(0xFF4BA3E3),
        "hlink" to Color(0xFF0563C1),
        "folHlink" to Color(0xFF954F72)
    )
    if (themeBytes != null) {
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            parser.setInput(ByteArrayInputStream(themeBytes), "UTF-8")
            var inClrScheme = false
            var currentSlot: String? = null
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name
                        if (name == "clrScheme") {
                            inClrScheme = true
                        } else if (inClrScheme && name in map.keys) {
                            currentSlot = name
                        } else if (currentSlot != null && (name == "srgbClr" || name == "sysClr")) {
                            val hex = parser.getAttributeValue(null, "val")
                                ?.takeIf { name == "srgbClr" }
                                ?: parser.getAttributeValue(null, "lastClr")
                                ?: parser.getAttributeValue(null, "val")
                            parseHexColor(hex)?.let { map[currentSlot!!] = it }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "clrScheme") inClrScheme = false
                        else if (parser.name == currentSlot) currentSlot = null
                    }
                }
                event = parser.next()
            }
        }
    }
    map["tx1"] = map.getValue("dk1")
    map["bg1"] = map.getValue("lt1")
    map["tx2"] = map.getValue("dk2")
    map["bg2"] = map.getValue("lt2")
    return map
}

private fun parseHexColor(raw: String?): Color? {
    val hex = raw?.trim()?.removePrefix("#") ?: return null
    if (hex.length != 6) return null
    val rgb = hex.toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}

private fun applyColorTransforms(base: Color, lumMod: Int?, lumOff: Int?, alphaPct: Int?): Color {
    var r = base.red
    var g = base.green
    var b = base.blue
    if (lumMod != null) {
        val m = lumMod / 100_000f
        r = (r * m).coerceIn(0f, 1f)
        g = (g * m).coerceIn(0f, 1f)
        b = (b * m).coerceIn(0f, 1f)
    }
    if (lumOff != null) {
        val off = lumOff / 100_000f
        r = (r + off).coerceIn(0f, 1f)
        g = (g + off).coerceIn(0f, 1f)
        b = (b + off).coerceIn(0f, 1f)
    }
    val a = if (alphaPct != null) (alphaPct / 100_000f).coerceIn(0f, 1f) else base.alpha
    return Color(r, g, b, a)
}

private fun readColorElement(parser: XmlPullParser, theme: Map<String, Color>): Color? {
    val startDepth = parser.depth
    val tagName = parser.name
    var baseColor: Color? = when (tagName) {
        "srgbClr" -> parseHexColor(parser.getAttributeValue(null, "val"))
        "schemeClr" -> {
            val key = parser.getAttributeValue(null, "val").orEmpty()
            theme[key]
        }
        "sysClr" -> parseHexColor(
            parser.getAttributeValue(null, "lastClr") ?: parser.getAttributeValue(null, "val")
        )
        "prstClr" -> when (parser.getAttributeValue(null, "val")?.lowercase(Locale.US)) {
            "white" -> Color.White
            "black" -> Color.Black
            "red" -> Color.Red
            "blue" -> Color.Blue
            "green" -> Color(0xFF008000)
            "yellow" -> Color.Yellow
            "gray", "grey" -> Color.Gray
            else -> null
        }
        else -> null
    }
    var lumMod: Int? = null
    var lumOff: Int? = null
    var alpha: Int? = null
    while (true) {
        val event = parser.next()
        if (event == XmlPullParser.END_DOCUMENT) break
        if (event == XmlPullParser.END_TAG && parser.depth == startDepth) break
        if (event == XmlPullParser.START_TAG) {
            when (parser.name) {
                "lumMod" -> lumMod = parser.getAttributeValue(null, "val")?.toIntOrNull()
                "lumOff" -> lumOff = parser.getAttributeValue(null, "val")?.toIntOrNull()
                "alpha" -> alpha = parser.getAttributeValue(null, "val")?.toIntOrNull()
            }
        }
    }
    if (baseColor == null) return null
    return applyColorTransforms(baseColor, lumMod, lumOff, alpha)
}

private fun readSolidFill(parser: XmlPullParser, theme: Map<String, Color>): Color? {
    val startDepth = parser.depth
    var result: Color? = null
    while (true) {
        val event = parser.next()
        if (event == XmlPullParser.END_DOCUMENT) break
        if (event == XmlPullParser.END_TAG && parser.depth == startDepth) break
        if (event == XmlPullParser.START_TAG && parser.name in setOf("srgbClr", "schemeClr", "sysClr", "prstClr")) {
            result = readColorElement(parser, theme)
        }
    }
    return result
}

private fun readGradFill(parser: XmlPullParser, theme: Map<String, Color>): PptxFill.LinearGradient? {
    val startDepth = parser.depth
    val stops = mutableListOf<Pair<Int, Color>>()
    var angle = 0f
    while (true) {
        val event = parser.next()
        if (event == XmlPullParser.END_DOCUMENT) break
        if (event == XmlPullParser.END_TAG && parser.depth == startDepth) break
        if (event == XmlPullParser.START_TAG) {
            when (parser.name) {
                "gs" -> {
                    val pos = parser.getAttributeValue(null, "pos")?.toIntOrNull() ?: 0
                    val col = readSolidFill(parser, theme)
                    if (col != null) stops.add(pos to col)
                }
                "lin" -> {
                    val ang = parser.getAttributeValue(null, "ang")?.toIntOrNull() ?: 0
                    angle = ang / 60_000f
                }
            }
        }
    }
    if (stops.isEmpty()) return null
    val ordered = stops.sortedBy { it.first }.map { it.second }
    return if (ordered.size == 1) PptxFill.LinearGradient(listOf(ordered[0], ordered[0]), angle)
    else PptxFill.LinearGradient(ordered, angle)
}

private fun skipElement(parser: XmlPullParser) {
    val targetDepth = parser.depth
    while (true) {
        val event = parser.next()
        if (event == XmlPullParser.END_DOCUMENT) break
        if (event == XmlPullParser.END_TAG && parser.depth == targetDepth) break
    }
}

private fun placeholderKey(type: String?, idx: String?): String? {
    val t = type?.trim()?.takeIf { it.isNotEmpty() }
    val i = idx?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        t != null && i != null -> "t:$t|i:$i"
        t != null -> "t:$t"
        i != null -> "i:$i"
        else -> null
    }
}

private class PptxBitmapCache(private val maxBudgetBytes: Long = 32L * 1024L * 1024L) {
    private val cache = LinkedHashMap<String, Bitmap>()
    private var usedBytes: Long = 0L

    fun getOrDecode(entries: Map<String, ByteArray>, path: String?, maxSample: Int = 1): Bitmap? {
        if (path == null) return null
        val normKey = path.lowercase()
        cache[normKey]?.let { return it }
        if (usedBytes >= maxBudgetBytes) return null
        val bytes = entries[path] ?: entries.entries.firstOrNull { it.key.equals(path, ignoreCase = true) }?.value ?: return null
        val bmp = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = maxSample.coerceAtLeast(1)
            while ((bounds.outWidth / sample) > 1400 || (bounds.outHeight / sample) > 1400) {
                sample *= 2
            }
            val estBytes = (bounds.outWidth.toLong() / sample) * (bounds.outHeight.toLong() / sample) * 4L
            if (estBytes <= 0L || usedBytes + estBytes > maxBudgetBytes) return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull() ?: return null
        usedBytes += bmp.allocationByteCount.toLong().coerceAtLeast(0L)
        cache[normKey] = bmp
        return bmp
    }
}

private fun decodeImage(
    entries: Map<String, ByteArray>,
    path: String?,
    maxSample: Int = 1,
    bitmapCache: PptxBitmapCache? = null
): Bitmap? {
    if (bitmapCache != null) return bitmapCache.getOrDecode(entries, path, maxSample)
    if (path == null) return null
    val bytes = entries[path] ?: entries.entries.firstOrNull { it.key.equals(path, ignoreCase = true) }?.value ?: return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = maxSample.coerceAtLeast(1)
        while ((bounds.outWidth / sample) > 1400 || (bounds.outHeight / sample) > 1400) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}

private data class ParsedPart(
    val bgFill: PptxFill?,
    val bgImagePath: String?,
    val showMasterSp: Boolean,
    val placeholders: Map<String, PlaceholderSpec>,
    val elements: List<PptxElement>
)

private fun parseSlidePart(
    xmlBytes: ByteArray,
    rels: Map<String, Pair<String, String>>,
    entries: Map<String, ByteArray>,
    theme: Map<String, Color>,
    slideWidthEmu: Long,
    slideHeightEmu: Long,
    inheritedPlaceholders: Map<String, PlaceholderSpec>,
    includeNonPlaceholders: Boolean,
    bitmapCache: PptxBitmapCache? = null
): ParsedPart {
    val elements = mutableListOf<PptxElement>()
    val placeholders = mutableMapOf<String, PlaceholderSpec>()
    var bgFill: PptxFill? = null
    var bgImagePath: String? = null
    var showMasterSp = true

    val identity = TransformScope(0L, 0L, 1f, 1f)

    fun toBox(xfrm: RawXfrm, tx: TransformScope): PptxBox? {
        val gx = tx.mapX(xfrm.x)
        val gy = tx.mapY(xfrm.y)
        val gw = tx.mapW(xfrm.cx)
        val gh = tx.mapH(xfrm.cy)
        if (gw <= 0L || gh <= 0L) return null
        return PptxBox(
            xFrac = (gx.toFloat() / slideWidthEmu).coerceIn(-0.1f, 1.1f),
            yFrac = (gy.toFloat() / slideHeightEmu).coerceIn(-0.1f, 1.1f),
            wFrac = (gw.toFloat() / slideWidthEmu).coerceIn(0.005f, 1.2f),
            hFrac = (gh.toFloat() / slideHeightEmu).coerceIn(0.005f, 1.2f)
        )
    }

    fun defaultPlaceholderFontPt(phType: String?): Float = when (phType) {
        "ctrTitle" -> 42f
        "title" -> 34f
        "subTitle" -> 22f
        "dt", "ftr", "sldNum" -> 11f
        else -> 18f
    }

    fun parseXfrm(parser: XmlPullParser): RawXfrm? {
        val d = parser.depth
        var x = 0L
        var y = 0L
        var cx = 0L
        var cy = 0L
        var gotExt = false
        while (true) {
            val ev = parser.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && parser.depth == d) break
            if (ev == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "off" -> {
                        x = parser.getAttributeValue(null, "x")?.toLongOrNull() ?: 0L
                        y = parser.getAttributeValue(null, "y")?.toLongOrNull() ?: 0L
                    }
                    "ext" -> {
                        cx = parser.getAttributeValue(null, "cx")?.toLongOrNull() ?: 0L
                        cy = parser.getAttributeValue(null, "cy")?.toLongOrNull() ?: 0L
                        gotExt = cx > 0L && cy > 0L
                    }
                }
            }
        }
        return if (gotExt) RawXfrm(x, y, cx, cy) else null
    }

    fun parseShape(parser: XmlPullParser, tx: TransformScope) {
        val d = parser.depth
        var phType: String? = null
        var phIdx: String? = null
        var rawXfrm: RawXfrm? = null
        var shapeKind = PptxShapeKind.RECT
        var fill: PptxFill? = null
        var explicitNoFill = false
        var strokeColor: Color? = null
        var strokePt = 0f
        var anchor = Alignment.TopStart
        var padL = 7f
        var padT = 4f
        var padR = 7f
        var padB = 4f
        var listDefFontPt: Float? = null
        var listDefColor: Color? = null
        var listDefBold = false
        var listDefAlign: TextAlign? = null

        data class RawRun(
            val text: String,
            val szPt: Float?,
            val bold: Boolean?,
            val italic: Boolean,
            val underline: Boolean,
            val color: Color?
        )
        data class RawPara(
            val align: TextAlign?,
            val isRtl: Boolean,
            val bullet: String?,
            val defSzPt: Float?,
            val defColor: Color?,
            val defBold: Boolean?,
            val runs: MutableList<RawRun>
        )

        val rawParas = mutableListOf<RawPara>()

        while (true) {
            val ev = parser.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && parser.depth == d) break
            if (ev != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "ph" -> {
                    phType = parser.getAttributeValue(null, "type")
                    phIdx = parser.getAttributeValue(null, "idx")
                }
                "spPr" -> {
                    val spD = parser.depth
                    while (true) {
                        val se = parser.next()
                        if (se == XmlPullParser.END_DOCUMENT) break
                        if (se == XmlPullParser.END_TAG && parser.depth == spD) break
                        if (se != XmlPullParser.START_TAG) continue
                        when (parser.name) {
                            "xfrm" -> rawXfrm = parseXfrm(parser)
                            "prstGeom" -> {
                                val prst = parser.getAttributeValue(null, "prst").orEmpty()
                                shapeKind = when {
                                    prst.contains("round", ignoreCase = true) -> PptxShapeKind.ROUND_RECT
                                    prst.contains("ellipse", ignoreCase = true) || prst.contains("oval", ignoreCase = true) -> PptxShapeKind.ELLIPSE
                                    else -> PptxShapeKind.RECT
                                }
                            }
                            "noFill" -> {
                                explicitNoFill = true
                                fill = null
                            }
                            "solidFill" -> {
                                readSolidFill(parser, theme)?.let { fill = PptxFill.Solid(it) }
                            }
                            "gradFill" -> {
                                readGradFill(parser, theme)?.let { fill = it }
                            }
                            "ln" -> {
                                val wEmu = parser.getAttributeValue(null, "w")?.toLongOrNull() ?: 12_700L
                                strokePt = (wEmu / EMU_PER_POINT).coerceIn(0.5f, 4f)
                                val lnD = parser.depth
                                while (true) {
                                    val le = parser.next()
                                    if (le == XmlPullParser.END_DOCUMENT) break
                                    if (le == XmlPullParser.END_TAG && parser.depth == lnD) break
                                    if (le == XmlPullParser.START_TAG) {
                                        if (parser.name == "noFill") strokeColor = null
                                        else if (parser.name == "solidFill") strokeColor = readSolidFill(parser, theme)
                                    }
                                }
                            }
                        }
                    }
                }
                "style" -> {
                    val stD = parser.depth
                    while (true) {
                        val se = parser.next()
                        if (se == XmlPullParser.END_DOCUMENT) break
                        if (se == XmlPullParser.END_TAG && parser.depth == stD) break
                        if (se == XmlPullParser.START_TAG) {
                            when (parser.name) {
                                "fillRef" -> {
                                    val idx = parser.getAttributeValue(null, "idx")?.toIntOrNull() ?: 0
                                    if (idx > 0 && !explicitNoFill && fill == null) {
                                        readSolidFill(parser, theme)?.let { fill = PptxFill.Solid(it) }
                                    } else {
                                        skipElement(parser)
                                    }
                                }
                                "lnRef" -> {
                                    val idx = parser.getAttributeValue(null, "idx")?.toIntOrNull() ?: 0
                                    if (idx > 0 && strokeColor == null) {
                                        strokeColor = readSolidFill(parser, theme)
                                        if (strokePt == 0f) strokePt = 0.8f
                                    } else {
                                        skipElement(parser)
                                    }
                                }
                            }
                        }
                    }
                }
                "txBody" -> {
                    val txD = parser.depth
                    while (true) {
                        val te = parser.next()
                        if (te == XmlPullParser.END_DOCUMENT) break
                        if (te == XmlPullParser.END_TAG && parser.depth == txD) break
                        if (te != XmlPullParser.START_TAG) continue
                        when (parser.name) {
                            "bodyPr" -> {
                                anchor = when (parser.getAttributeValue(null, "anchor")) {
                                    "ctr" -> Alignment.CenterStart
                                    "b" -> Alignment.BottomStart
                                    else -> Alignment.TopStart
                                }
                                parser.getAttributeValue(null, "lIns")?.toLongOrNull()?.let { padL = (it / EMU_PER_POINT).coerceIn(0f, 32f) }
                                parser.getAttributeValue(null, "tIns")?.toLongOrNull()?.let { padT = (it / EMU_PER_POINT).coerceIn(0f, 32f) }
                                parser.getAttributeValue(null, "rIns")?.toLongOrNull()?.let { padR = (it / EMU_PER_POINT).coerceIn(0f, 32f) }
                                parser.getAttributeValue(null, "bIns")?.toLongOrNull()?.let { padB = (it / EMU_PER_POINT).coerceIn(0f, 32f) }
                            }
                            "lstStyle" -> {
                                val lsD = parser.depth
                                while (true) {
                                    val le = parser.next()
                                    if (le == XmlPullParser.END_DOCUMENT) break
                                    if (le == XmlPullParser.END_TAG && parser.depth == lsD) break
                                    if (le == XmlPullParser.START_TAG && parser.name == "lvl1pPr") {
                                        when (parser.getAttributeValue(null, "algn")) {
                                            "ctr" -> listDefAlign = TextAlign.Center
                                            "r" -> listDefAlign = TextAlign.End
                                            "just" -> listDefAlign = TextAlign.Justify
                                            "l" -> listDefAlign = TextAlign.Start
                                        }
                                        val lpD = parser.depth
                                        while (true) {
                                            val lpe = parser.next()
                                            if (lpe == XmlPullParser.END_DOCUMENT) break
                                            if (lpe == XmlPullParser.END_TAG && parser.depth == lpD) break
                                            if (lpe == XmlPullParser.START_TAG && parser.name == "defRPr") {
                                                parser.getAttributeValue(null, "sz")?.toIntOrNull()?.let { listDefFontPt = it / 100f }
                                                if (parser.getAttributeValue(null, "b") == "1") listDefBold = true
                                                val drD = parser.depth
                                                while (true) {
                                                    val dre = parser.next()
                                                    if (dre == XmlPullParser.END_DOCUMENT) break
                                                    if (dre == XmlPullParser.END_TAG && parser.depth == drD) break
                                                    if (dre == XmlPullParser.START_TAG && parser.name == "solidFill") {
                                                        listDefColor = readSolidFill(parser, theme)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "p" -> {
                                val pD = parser.depth
                                var pAlign: TextAlign? = null
                                var pRtl = false
                                var pBullet: String? = null
                                var pDefSz: Float? = null
                                var pDefColor: Color? = null
                                var pDefBold: Boolean? = null
                                val runs = mutableListOf<RawRun>()
                                while (true) {
                                    val pe = parser.next()
                                    if (pe == XmlPullParser.END_DOCUMENT) break
                                    if (pe == XmlPullParser.END_TAG && parser.depth == pD) break
                                    if (pe != XmlPullParser.START_TAG) continue
                                    when (parser.name) {
                                        "pPr" -> {
                                            pAlign = when (parser.getAttributeValue(null, "algn")) {
                                                "ctr" -> TextAlign.Center
                                                "r" -> TextAlign.End
                                                "just" -> TextAlign.Justify
                                                "l" -> TextAlign.Start
                                                else -> pAlign
                                            }
                                            if (parser.getAttributeValue(null, "rtl") == "1") pRtl = true
                                            val ppD = parser.depth
                                            while (true) {
                                                val ppe = parser.next()
                                                if (ppe == XmlPullParser.END_DOCUMENT) break
                                                if (ppe == XmlPullParser.END_TAG && parser.depth == ppD) break
                                                if (ppe == XmlPullParser.START_TAG) {
                                                    when (parser.name) {
                                                        "buChar" -> pBullet = parser.getAttributeValue(null, "char") ?: "•"
                                                        "buAutoNum" -> pBullet = "•"
                                                        "defRPr" -> {
                                                            parser.getAttributeValue(null, "sz")?.toIntOrNull()?.let { pDefSz = it / 100f }
                                                            parser.getAttributeValue(null, "b")?.let { pDefBold = it == "1" }
                                                            val drD = parser.depth
                                                            while (true) {
                                                                val dre = parser.next()
                                                                if (dre == XmlPullParser.END_DOCUMENT) break
                                                                if (dre == XmlPullParser.END_TAG && parser.depth == drD) break
                                                                if (dre == XmlPullParser.START_TAG && parser.name == "solidFill") {
                                                                    pDefColor = readSolidFill(parser, theme)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        "r", "fld" -> {
                                            val rD = parser.depth
                                            var szPt: Float? = null
                                            var bold: Boolean? = null
                                            var italic = false
                                            var underline = false
                                            var rColor: Color? = null
                                            val textBuf = StringBuilder()
                                            while (true) {
                                                val re = parser.next()
                                                if (re == XmlPullParser.END_DOCUMENT) break
                                                if (re == XmlPullParser.END_TAG && parser.depth == rD) break
                                                if (re == XmlPullParser.START_TAG) {
                                                    when (parser.name) {
                                                        "rPr" -> {
                                                            parser.getAttributeValue(null, "sz")?.toIntOrNull()?.let { szPt = it / 100f }
                                                            parser.getAttributeValue(null, "b")?.let { bold = it == "1" }
                                                            if (parser.getAttributeValue(null, "i") == "1") italic = true
                                                            val u = parser.getAttributeValue(null, "u")
                                                            if (u != null && u != "none") underline = true
                                                            val rpD = parser.depth
                                                            while (true) {
                                                                val rpe = parser.next()
                                                                if (rpe == XmlPullParser.END_DOCUMENT) break
                                                                if (rpe == XmlPullParser.END_TAG && parser.depth == rpD) break
                                                                if (rpe == XmlPullParser.START_TAG && parser.name == "solidFill") {
                                                                    rColor = readSolidFill(parser, theme)
                                                                }
                                                            }
                                                        }
                                                        "t" -> {
                                                            val txt = runCatching { parser.nextText() }.getOrDefault("")
                                                            textBuf.append(txt)
                                                        }
                                                    }
                                                }
                                            }
                                            val s = textBuf.toString()
                                            if (s.isNotEmpty()) {
                                                runs.add(RawRun(s, szPt, bold, italic, underline, rColor))
                                            }
                                        }
                                        "br" -> runs.add(RawRun("\n", null, null, false, false, null))
                                    }
                                }
                                rawParas.add(RawPara(pAlign, pRtl, pBullet, pDefSz, pDefColor, pDefBold, runs))
                            }
                        }
                    }
                }
            }
        }

        val fullKey = placeholderKey(phType, phIdx)
        val typeKey = phType?.let { "t:$it" }
        val inherited = (fullKey?.let { inheritedPlaceholders[it] }) ?: (typeKey?.let { inheritedPlaceholders[it] })

        val box = rawXfrm?.let { toBox(it, tx) } ?: inherited?.box
        val fallbackFontPt = listDefFontPt ?: inherited?.defaultFontPt ?: defaultPlaceholderFontPt(phType)
        val fallbackColor = listDefColor ?: inherited?.defaultColor ?: theme["dk1"] ?: Color(0xFF1A1A1A)
        val fallbackBold = listDefBold || (inherited?.defaultBold ?: (phType == "title" || phType == "ctrTitle"))
        val fallbackAlign = listDefAlign ?: inherited?.defaultAlign ?: if (phType == "ctrTitle") TextAlign.Center else TextAlign.Start
        val resolvedAnchor = if (anchor != Alignment.TopStart) anchor else inherited?.defaultAnchor ?: Alignment.TopStart

        // Record placeholder metadata for layouts/masters
        val spec = PlaceholderSpec(
            key = fullKey ?: typeKey ?: "",
            box = box,
            defaultFontPt = fallbackFontPt,
            defaultColor = fallbackColor,
            defaultBold = fallbackBold,
            defaultAlign = fallbackAlign,
            defaultAnchor = resolvedAnchor
        )
        fullKey?.let { placeholders[it] = spec }
        typeKey?.let { if (it !in placeholders) placeholders[it] = spec }

        val isPlaceholder = phType != null || phIdx != null
        if (!includeNonPlaceholders && !isPlaceholder) return
        if (box == null) return

        val resolvedParas = rawParas.mapNotNull { rp ->
            val runs = mutableListOf<PptxRun>()
            val firstColor = rp.runs.firstOrNull()?.color ?: rp.defColor ?: fallbackColor
            val firstSz = rp.runs.firstOrNull()?.szPt ?: rp.defSzPt ?: fallbackFontPt
            if (!rp.bullet.isNullOrBlank() && rp.runs.isNotEmpty()) {
                runs.add(PptxRun("${rp.bullet} ", firstSz, false, false, false, firstColor))
            }
            for (r in rp.runs) {
                runs.add(
                    PptxRun(
                        text = r.text,
                        fontSizePt = r.szPt ?: rp.defSzPt ?: fallbackFontPt,
                        bold = r.bold ?: rp.defBold ?: fallbackBold,
                        italic = r.italic,
                        underline = r.underline,
                        color = r.color ?: rp.defColor ?: fallbackColor
                    )
                )
            }
            if (runs.isEmpty()) null
            else PptxParagraph(
                align = rp.align ?: fallbackAlign,
                isRtl = rp.isRtl,
                runs = runs
            )
        }

        // Skip empty unstyled master/layout placeholder prompts like "Click to add title"
        if (!includeNonPlaceholders) return
        if (resolvedParas.isEmpty() && fill == null && strokeColor == null) return

        elements.add(
            PptxElement.ShapeText(
                box = box,
                kind = shapeKind,
                fill = fill,
                strokeColor = strokeColor,
                strokePt = strokePt,
                anchor = resolvedAnchor,
                padLeftPt = padL,
                padTopPt = padT,
                padRightPt = padR,
                padBottomPt = padB,
                paragraphs = resolvedParas
            )
        )
    }

    fun parsePicture(parser: XmlPullParser, tx: TransformScope) {
        val d = parser.depth
        var rId: String? = null
        var rawXfrm: RawXfrm? = null
        while (true) {
            val ev = parser.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && parser.depth == d) break
            if (ev == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "blip" -> {
                        for (i in 0 until parser.attributeCount) {
                            if (parser.getAttributeName(i) == "embed") {
                                rId = parser.getAttributeValue(i)
                            }
                        }
                    }
                    "xfrm" -> rawXfrm = parseXfrm(parser)
                }
            }
        }
        if (!includeNonPlaceholders || elements.size >= 200) return
        val box = rawXfrm?.let { toBox(it, tx) } ?: return
        val targetPath = rId?.let { rels[it]?.second } ?: return
        val bmp = decodeImage(entries, targetPath, bitmapCache = bitmapCache) ?: return
        elements.add(PptxElement.Picture(box, bmp))
    }

    fun parseTable(parser: XmlPullParser, box: PptxBox) {
        val d = parser.depth
        val colWidths = mutableListOf<Long>()
        val rows = mutableListOf<List<TableCell>>()
        while (true) {
            val ev = parser.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && parser.depth == d) break
            if (ev != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "gridCol" -> {
                    parser.getAttributeValue(null, "w")?.toLongOrNull()?.let { colWidths.add(it.coerceAtLeast(1L)) }
                }
                "tr" -> {
                    val trD = parser.depth
                    val cells = mutableListOf<TableCell>()
                    while (true) {
                        val te = parser.next()
                        if (te == XmlPullParser.END_DOCUMENT) break
                        if (te == XmlPullParser.END_TAG && parser.depth == trD) break
                        if (te == XmlPullParser.START_TAG && parser.name == "tc") {
                            val tcD = parser.depth
                            var cellFill: Color? = null
                            var cellTextColor = theme["dk1"] ?: Color(0xFF1A1A1A)
                            var cellBold = rows.isEmpty()
                            var cellFontPt = 12f
                            var cellAlign = TextAlign.Start
                            val textSb = StringBuilder()
                            var inT = false
                            while (true) {
                                val ce = parser.next()
                                if (ce == XmlPullParser.END_DOCUMENT) break
                                if (ce == XmlPullParser.END_TAG && parser.depth == tcD) break
                                when (ce) {
                                    XmlPullParser.START_TAG -> when (parser.name) {
                                        "tcPr" -> {
                                            val cpD = parser.depth
                                            while (true) {
                                                val cpe = parser.next()
                                                if (cpe == XmlPullParser.END_DOCUMENT) break
                                                if (cpe == XmlPullParser.END_TAG && parser.depth == cpD) break
                                                if (cpe == XmlPullParser.START_TAG && parser.name == "solidFill") {
                                                    cellFill = readSolidFill(parser, theme)
                                                }
                                            }
                                        }
                                        "pPr" -> {
                                            cellAlign = when (parser.getAttributeValue(null, "algn")) {
                                                "ctr" -> TextAlign.Center
                                                "r" -> TextAlign.End
                                                else -> cellAlign
                                            }
                                        }
                                        "rPr" -> {
                                            parser.getAttributeValue(null, "sz")?.toIntOrNull()?.let { cellFontPt = it / 100f }
                                            parser.getAttributeValue(null, "b")?.let { cellBold = it == "1" }
                                            val rpD = parser.depth
                                            while (true) {
                                                val rpe = parser.next()
                                                if (rpe == XmlPullParser.END_DOCUMENT) break
                                                if (rpe == XmlPullParser.END_TAG && parser.depth == rpD) break
                                                if (rpe == XmlPullParser.START_TAG && parser.name == "solidFill") {
                                                    readSolidFill(parser, theme)?.let { cellTextColor = it }
                                                }
                                            }
                                        }
                                        "t" -> inT = true
                                    }
                                    XmlPullParser.TEXT -> if (inT) textSb.append(parser.text)
                                    XmlPullParser.END_TAG -> {
                                        if (parser.name == "t") inT = false
                                        else if (parser.name == "p" && textSb.isNotEmpty()) textSb.append('\n')
                                    }
                                }
                            }
                            cells.add(
                                TableCell(
                                    text = textSb.toString().trim(),
                                    fill = cellFill,
                                    textColor = cellTextColor,
                                    bold = cellBold,
                                    fontSizePt = cellFontPt,
                                    align = cellAlign
                                )
                            )
                        }
                    }
                    if (cells.isNotEmpty()) rows.add(cells)
                }
            }
        }
        if (rows.isEmpty()) return
        val maxCols = rows.maxOf { it.size }.coerceAtLeast(1)
        val totalW = colWidths.sum().takeIf { it > 0L }?.toFloat() ?: maxCols.toFloat()
        val fracs = if (colWidths.size == maxCols) colWidths.map { it / totalW } else List(maxCols) { 1f / maxCols }
        elements.add(PptxElement.Table(box, fracs, rows))
    }

    fun parseGraphicFrame(parser: XmlPullParser, tx: TransformScope) {
        val d = parser.depth
        var rawXfrm: RawXfrm? = null
        while (true) {
            val ev = parser.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && parser.depth == d) break
            if (ev == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "xfrm" -> rawXfrm = parseXfrm(parser)
                    "tbl" -> {
                        val box = rawXfrm?.let { toBox(it, tx) }
                        if (includeNonPlaceholders && box != null) parseTable(parser, box)
                        else skipElement(parser)
                    }
                }
            }
        }
    }

    fun parseSpTree(parser: XmlPullParser, tx: TransformScope) {
        val d = parser.depth
        while (true) {
            val ev = parser.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && parser.depth == d) break
            if (ev != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "sp" -> parseShape(parser, tx)
                "pic" -> parsePicture(parser, tx)
                "graphicFrame" -> parseGraphicFrame(parser, tx)
                "grpSp" -> {
                    val gD = parser.depth
                    var grpTx = tx
                    while (true) {
                        val ge = parser.next()
                        if (ge == XmlPullParser.END_DOCUMENT) break
                        if (ge == XmlPullParser.END_TAG && parser.depth == gD) break
                        if (ge != XmlPullParser.START_TAG) continue
                        when (parser.name) {
                            "grpSpPr" -> {
                                var offX = 0L; var offY = 0L; var extCx = 1L; var extCy = 1L
                                var chOffX = 0L; var chOffY = 0L; var chExtCx = 1L; var chExtCy = 1L
                                val gpD = parser.depth
                                while (true) {
                                    val gpe = parser.next()
                                    if (gpe == XmlPullParser.END_DOCUMENT) break
                                    if (gpe == XmlPullParser.END_TAG && parser.depth == gpD) break
                                    if (gpe == XmlPullParser.START_TAG) {
                                        when (parser.name) {
                                            "off" -> {
                                                offX = parser.getAttributeValue(null, "x")?.toLongOrNull() ?: 0L
                                                offY = parser.getAttributeValue(null, "y")?.toLongOrNull() ?: 0L
                                            }
                                            "ext" -> {
                                                extCx = parser.getAttributeValue(null, "cx")?.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                                                extCy = parser.getAttributeValue(null, "cy")?.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                                            }
                                            "chOff" -> {
                                                chOffX = parser.getAttributeValue(null, "x")?.toLongOrNull() ?: 0L
                                                chOffY = parser.getAttributeValue(null, "y")?.toLongOrNull() ?: 0L
                                            }
                                            "chExt" -> {
                                                chExtCx = parser.getAttributeValue(null, "cx")?.toLongOrNull()?.coerceAtLeast(1L) ?: extCx
                                                chExtCy = parser.getAttributeValue(null, "cy")?.toLongOrNull()?.coerceAtLeast(1L) ?: extCy
                                            }
                                        }
                                    }
                                }
                                val sx = extCx.toFloat() / chExtCx.toFloat()
                                val sy = extCy.toFloat() / chExtCy.toFloat()
                                grpTx = TransformScope(
                                    offsetX = tx.mapX(offX) - (chOffX * sx * tx.scaleX).toLong(),
                                    offsetY = tx.mapY(offY) - (chOffY * sy * tx.scaleY).toLong(),
                                    scaleX = tx.scaleX * sx,
                                    scaleY = tx.scaleY * sy
                                )
                            }
                            "sp" -> parseShape(parser, grpTx)
                            "pic" -> parsePicture(parser, grpTx)
                            "graphicFrame" -> parseGraphicFrame(parser, grpTx)
                        }
                    }
                }
            }
        }
    }

    runCatching {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "sld", "sldLayout", "sldMaster" -> {
                        if (parser.getAttributeValue(null, "showMasterSp") == "0") showMasterSp = false
                    }
                    "bg" -> {
                        val bgD = parser.depth
                        while (true) {
                            val be = parser.next()
                            if (be == XmlPullParser.END_DOCUMENT) break
                            if (be == XmlPullParser.END_TAG && parser.depth == bgD) break
                            if (be == XmlPullParser.START_TAG) {
                                when (parser.name) {
                                    "solidFill" -> readSolidFill(parser, theme)?.let { bgFill = PptxFill.Solid(it) }
                                    "gradFill" -> readGradFill(parser, theme)?.let { bgFill = it }
                                    "blip" -> {
                                        for (i in 0 until parser.attributeCount) {
                                            if (parser.getAttributeName(i) == "embed") {
                                                bgImagePath = rels[parser.getAttributeValue(i)]?.second
                                            }
                                        }
                                    }
                                    "bgRef" -> {
                                        readSolidFill(parser, theme)?.let { if (bgFill == null) bgFill = PptxFill.Solid(it) }
                                    }
                                }
                            }
                        }
                    }
                    "spTree" -> parseSpTree(parser, identity)
                }
            }
            ev = parser.next()
        }
    }

    return ParsedPart(bgFill, bgImagePath, showMasterSp, placeholders, elements)
}

internal fun extractSafePptxEntries(
    bytes: ByteArray,
    maxEntries: Int = 512,
    maxEntryBytes: Int = 4 * 1024 * 1024,
    maxTotalBytes: Int = 24 * 1024 * 1024,
    maxCompressionRatio: Int = 100
): Map<String, ByteArray>? {
    if (bytes.isEmpty()) return null
    val entries = mutableMapOf<String, ByteArray>()
    val maxRatioBytes = maxOf(maxEntryBytes.toLong(), bytes.size.toLong() * maxCompressionRatio.toLong())
    var entryCount = 0
    var totalDecompressedBytes = 0L
    val buffer = ByteArray(8192)

    return runCatching {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > maxEntries) return@runCatching null
                val name = entry.name.replace('\\', '/')
                val isTraversal = name.startsWith("/") || name.split('/').any { it == ".." }
                if (!entry.isDirectory && !isTraversal &&
                    (name.endsWith(".xml", true) || name.endsWith(".rels", true) ||
                        name.startsWith("ppt/media/", true))
                ) {
                    val out = ByteArrayOutputStream()
                    var entryBytes = 0
                    while (true) {
                        val n = zis.read(buffer)
                        if (n == -1) break
                        entryBytes += n
                        totalDecompressedBytes += n
                        if (entryBytes > maxEntryBytes ||
                            totalDecompressedBytes > maxTotalBytes ||
                            totalDecompressedBytes > maxRatioBytes
                        ) {
                            return@runCatching null
                        }
                        out.write(buffer, 0, n)
                    }
                    entries[name] = out.toByteArray()
                } else if (!entry.isDirectory) {
                    // Drain skipped entries with bounded accounting so closeEntry() cannot be abused as a zip bomb
                    while (true) {
                        val n = zis.read(buffer)
                        if (n == -1) break
                        totalDecompressedBytes += n
                        if (totalDecompressedBytes > maxTotalBytes ||
                            totalDecompressedBytes > maxRatioBytes
                        ) {
                            return@runCatching null
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        entries
    }.getOrNull()
}

private fun parsePptxDeck(bytes: ByteArray): PptxDeck? {
    val entries = extractSafePptxEntries(bytes) ?: return null

    val presBytes = entries["ppt/presentation.xml"] ?: return null
    val presRels = parseRelsMap(entries[relsPathForPart("ppt/presentation.xml")], "ppt/presentation.xml")

    var slideW = 12_192_000L // default 16:9 widescreen
    var slideH = 6_858_000L
    val orderedSlidePaths = mutableListOf<String>()
    runCatching {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(ByteArrayInputStream(presBytes), "UTF-8")
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "sldSz" -> {
                        parser.getAttributeValue(null, "cx")?.toLongOrNull()?.takeIf { it > 0L }?.let { slideW = it }
                        parser.getAttributeValue(null, "cy")?.toLongOrNull()?.takeIf { it > 0L }?.let { slideH = it }
                    }
                    "sldId" -> {
                        var rId: String? = null
                        for (i in 0 until parser.attributeCount) {
                            if (parser.getAttributeName(i) == "id" && parser.getAttributeNamespace(i).contains("relationships")) {
                                rId = parser.getAttributeValue(i)
                            }
                        }
                        rId?.let { presRels[it]?.second }?.let(orderedSlidePaths::add)
                    }
                }
            }
            ev = parser.next()
        }
    }

    if (orderedSlidePaths.isEmpty()) {
        val regex = Regex("^ppt/slides/slide(\\d+)\\.xml$", RegexOption.IGNORE_CASE)
        orderedSlidePaths.addAll(
            entries.keys.mapNotNull { k -> regex.matchEntire(k)?.let { it.groupValues[1].toInt() to k } }
                .sortedBy { it.first }
                .map { it.second }
        )
    }
    if (orderedSlidePaths.isEmpty()) return null
    val cappedSlidePaths = orderedSlidePaths.take(200)
    if (cappedSlidePaths.size < orderedSlidePaths.size) {
        orderedSlidePaths.clear()
        orderedSlidePaths.addAll(cappedSlidePaths)
    }

    val themePath = presRels.values.firstOrNull { it.first.contains("/theme", ignoreCase = true) }?.second
        ?: "ppt/theme/theme1.xml"
    val theme = parseThemeColors(entries[themePath])

    val masterCache = mutableMapOf<String, ParsedPart>()
    val layoutCache = mutableMapOf<String, Pair<ParsedPart, ParsedPart?>>()

    fun loadMaster(path: String): ParsedPart? {
        masterCache[path]?.let { return it }
        val bytesMaster = entries[path] ?: return null
        val rels = parseRelsMap(entries[relsPathForPart(path)], path)
        val parsed = parseSlidePart(
            bytesMaster, rels, entries, theme, slideW, slideH,
            inheritedPlaceholders = emptyMap(), includeNonPlaceholders = false
        )
        masterCache[path] = parsed
        return parsed
    }

    fun loadLayout(path: String): Pair<ParsedPart, ParsedPart?>? {
        layoutCache[path]?.let { return it }
        val bytesLayout = entries[path] ?: return null
        val rels = parseRelsMap(entries[relsPathForPart(path)], path)
        val masterPath = rels.values.firstOrNull { it.first.contains("/slideMaster", ignoreCase = true) }?.second
        val master = masterPath?.let(::loadMaster)
        val parsed = parseSlidePart(
            bytesLayout, rels, entries, theme, slideW, slideH,
            inheritedPlaceholders = master?.placeholders ?: emptyMap(),
            includeNonPlaceholders = false
        )
        val pair = parsed to master
        layoutCache[path] = pair
        return pair
    }

    val bitmapCache = PptxBitmapCache()
    val slidePages = orderedSlidePaths.take(200).mapIndexedNotNull { idx, slidePath ->
        val slideBytes = entries[slidePath] ?: return@mapIndexedNotNull null
        val slideRels = parseRelsMap(entries[relsPathForPart(slidePath)], slidePath)
        val layoutPath = slideRels.values.firstOrNull { it.first.contains("/slideLayout", ignoreCase = true) }?.second
        val layoutPair = layoutPath?.let(::loadLayout)
        val layout = layoutPair?.first
        val master = layoutPair?.second

        val inheritedPh = buildMap<String, PlaceholderSpec> {
            master?.placeholders?.let(::putAll)
            layout?.placeholders?.let(::putAll)
        }
        val parsedSlide = parseSlidePart(
            slideBytes, slideRels, entries, theme, slideW, slideH,
            inheritedPlaceholders = inheritedPh,
            includeNonPlaceholders = true,
            bitmapCache = bitmapCache
        )

        val bgFill = parsedSlide.bgFill ?: layout?.bgFill ?: master?.bgFill
            ?: PptxFill.Solid(theme["bg1"] ?: Color.White)
        val bgBmpPath = parsedSlide.bgImagePath ?: layout?.bgImagePath ?: master?.bgImagePath
        val bgBmp = decodeImage(entries, bgBmpPath, bitmapCache = bitmapCache)

        // Include non-placeholder decorative art/logos from master/layout if enabled
        val bgDecorElements = mutableListOf<PptxElement>()
        if (parsedSlide.showMasterSp && layoutPath != null) {
            if (master != null && (layout?.showMasterSp != false)) {
                val mPath = parseRelsMap(entries[relsPathForPart(layoutPath)], layoutPath)
                    .values.firstOrNull { it.first.contains("/slideMaster", ignoreCase = true) }?.second
                if (mPath != null) {
                    entries[mPath]?.let { mBytes ->
                        bgDecorElements.addAll(
                            parseSlidePart(
                                mBytes,
                                parseRelsMap(entries[relsPathForPart(mPath)], mPath),
                                entries, theme, slideW, slideH, emptyMap(), includeNonPlaceholders = true,
                                bitmapCache = bitmapCache
                            ).elements.filter { el -> el !is PptxElement.ShapeText || el.paragraphs.isEmpty() }
                        )
                    }
                }
            }
            entries[layoutPath]?.let { lBytes ->
                bgDecorElements.addAll(
                    parseSlidePart(
                        lBytes,
                        parseRelsMap(entries[relsPathForPart(layoutPath)], layoutPath),
                        entries, theme, slideW, slideH, master?.placeholders ?: emptyMap(), includeNonPlaceholders = true,
                        bitmapCache = bitmapCache
                    ).elements.filter { el -> el !is PptxElement.ShapeText || el.paragraphs.isEmpty() }
                )
            }
        }

        PptxSlidePage(
            number = idx + 1,
            backgroundFill = bgFill,
            backgroundBitmap = bgBmp,
            elements = bgDecorElements + parsedSlide.elements
        )
    }

    return PptxDeck(
        slideWidthPt = slideW / EMU_PER_POINT,
        slideHeightPt = slideH / EMU_PER_POINT,
        slides = slidePages
    )
}

@Composable
internal fun ZeroLeakPptxBody(
    bytes: ByteArray,
    isRtl: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    var loading by remember(bytes) { mutableStateOf(true) }
    var deck by remember(bytes) { mutableStateOf<PptxDeck?>(null) }

    LaunchedEffect(bytes) {
        loading = true
        deck = withContext(Dispatchers.IO) {
            runCatching { parsePptxDeck(bytes) }.getOrNull()
        }
        loading = false
    }

    if (loading) {
        Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = palette.accent)
        }
        return
    }

    val activeDeck = deck
    if (activeDeck == null || activeDeck.slides.isEmpty()) {
        val isLegacyPpt = bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = when {
                    isLegacyPpt && isRtl -> "ملف PowerPoint بصيغة .ppt القديمة (ثنائي مغلق). أعد حفظه بصيغة .pptx أو PDF للعرض الداخلي بدون تسريب."
                    isLegacyPpt -> "Legacy binary .ppt format cannot be rendered securely in-app. Convert to .pptx or PDF for Zero-Leak viewing."
                    isRtl -> "تعذّرت قراءة هذا الملف داخلياً (يظل الملف معزولاً بالكامل داخل GhostKey)."
                    else -> "Could not render this PowerPoint inside the sandbox."
                },
                color = palette.textSecondary,
                fontSize = 13.5.sp
            )
        }
        return
    }

    var zoomScale by remember(bytes) { mutableFloatStateOf(1f) }
    var panOffset by remember(bytes) { mutableStateOf(Offset.Zero) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val currentSlide by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, activeDeck.slides.size) }
    }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (palette.isDark) Color(0xFF060A12) else Color(0xFFE3EAF2))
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
                                    val nextScale = (zoomScale * zoom).coerceIn(1f, 3.8f)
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
                items(count = activeDeck.slides.size, key = { activeDeck.slides[it].number }) { idx ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = if (isRtl) "\u0634\u0631\u064A\u062D\u0629 ${idx + 1}" else "Slide ${idx + 1}",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        PptxSlideCanvasCard(
                            slide = activeDeck.slides[idx],
                            slideWidthPt = activeDeck.slideWidthPt,
                            aspectRatio = activeDeck.aspectRatio
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(palette.divider)
        )
        val allSlidesVisible by remember(activeDeck.slides.size) {
            derivedStateOf {
                val info = listState.layoutInfo
                info.visibleItemsInfo.size >= activeDeck.slides.size && activeDeck.slides.isNotEmpty()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.frostedBar)
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            if (allSlidesVisible) {
                val total = activeDeck.slides.size
                val summary = if (isRtl) {
                    when {
                        total == 1 -> "شريحة واحدة"
                        total == 2 -> "شريحتان"
                        total in 3..10 -> "$total شرائح"
                        else -> "$total شريحة"
                    }
                } else {
                    if (total == 1) "1 slide" else "$total slides"
                }
                val canZoomOut = zoomScale > 1.05f
                val canZoomIn = zoomScale < 3.75f
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = {
                            val next = (zoomScale - 0.4f).coerceAtLeast(1f)
                            zoomScale = next
                            if (next <= 1.02f) panOffset = Offset.Zero
                        },
                        enabled = canZoomOut,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Text(
                            text = "−",
                            color = if (canZoomOut) palette.textPrimary else palette.textSecondary.copy(alpha = 0.55f),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        onClick = {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, palette.divider)
                    ) {
                        Text(
                            text = "\u2066$summary · ${(zoomScale * 100).roundToInt()}%\u2069",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            zoomScale = (zoomScale + 0.4f).coerceAtMost(3.8f)
                        },
                        enabled = canZoomIn,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Text(
                            text = "+",
                            color = if (canZoomIn) palette.textPrimary else palette.textTertiary.copy(alpha = 0.45f),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
            val canPrev = currentSlide > 1
            val canNext = currentSlide < activeDeck.slides.size
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = {
                        scope.launch {
                            listState.animateScrollToItem((currentSlide - 2).coerceAtLeast(0))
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
                            "\u2066$currentSlide / ${activeDeck.slides.size} · ${(zoomScale * 100).roundToInt()}%\u2069"
                        } else {
                            "\u2066$currentSlide / ${activeDeck.slides.size}\u2069"
                        },
                        color = palette.textPrimary,
                        style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            listState.animateScrollToItem(currentSlide.coerceAtMost(activeDeck.slides.lastIndex))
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

private fun PptxFill.toBrush(): Brush = when (this) {
    is PptxFill.Solid -> Brush.linearGradient(listOf(color, color))
    is PptxFill.LinearGradient -> Brush.linearGradient(colors)
}

private fun PptxFill.isDarkFill(): Boolean = when (this) {
    is PptxFill.Solid -> color.luminance() < 0.22f
    is PptxFill.LinearGradient -> colors.firstOrNull()?.luminance()?.let { it < 0.22f } ?: false
}

@Composable
private fun PptxSlideCanvasCard(
    slide: PptxSlidePage,
    slideWidthPt: Float,
    aspectRatio: Float
) {
    val palette = GhostTheme.colors
    val isDarkSlide = remember(slide.backgroundFill) { slide.backgroundFill.isDarkFill() }
    val slideOutline = if (palette.isDark) Color.White.copy(alpha = 0.28f) else palette.divider
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (palette.isDark && isDarkSlide) Color(0xFF162033) else Color.White,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, slideOutline, RoundedCornerShape(12.dp))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .background(slide.backgroundFill.toBrush())
                .then(
                    if (palette.isDark && isDarkSlide) {
                        Modifier.background(
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.02f))
                            )
                        )
                    } else Modifier
                )
                .clipToBounds()
        ) {
            val canvasW = maxWidth
            val canvasH = maxHeight
            val scale = (canvasW.value / slideWidthPt.coerceAtLeast(1f))
            val textBoost = if (canvasW.value < 520f) 1.48f else 1f
            val minReadableSp = if (canvasW.value < 520f) 13.5f else 8f

            slide.backgroundBitmap?.let { bmp ->
                val img = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            slide.elements.forEach { el ->
                val leftDp = canvasW * el.box.xFrac
                val topDp = canvasH * el.box.yFrac
                val widthDp = canvasW * el.box.wFrac
                val heightDp = canvasH * el.box.hFrac

                when (el) {
                    is PptxElement.Picture -> {
                        val img = remember(el.bitmap) { el.bitmap.asImageBitmap() }
                        Image(
                            bitmap = img,
                            contentDescription = "Slide image",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .offset(x = leftDp, y = topDp)
                                .size(width = widthDp, height = heightDp)
                        )
                    }
                    is PptxElement.ShapeText -> {
                        val shape = when (el.kind) {
                            PptxShapeKind.RECT -> RectangleShape
                            PptxShapeKind.ROUND_RECT -> RoundedCornerShape((8f * scale).coerceAtLeast(3f).dp)
                            PptxShapeKind.ELLIPSE -> CircleShape
                        }
                        val mod = Modifier
                            .offset(x = leftDp, y = topDp)
                            .size(width = widthDp, height = heightDp)
                            .clip(shape)
                            .let { m -> if (el.fill != null) m.background(el.fill.toBrush()) else m }
                            .let { m ->
                                if (el.strokeColor != null && el.strokePt > 0f) {
                                    m.border((el.strokePt * scale).coerceAtLeast(0.5f).dp, el.strokeColor, shape)
                                } else m
                            }
                            .padding(
                                start = (el.padLeftPt * scale).coerceAtLeast(1f).dp,
                                top = (el.padTopPt * scale).coerceAtLeast(1f).dp,
                                end = (el.padRightPt * scale).coerceAtLeast(1f).dp,
                                bottom = (el.padBottomPt * scale).coerceAtLeast(1f).dp
                            )

                        Box(modifier = mod, contentAlignment = el.anchor) {
                            if (el.paragraphs.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy((5.5f * scale * textBoost).coerceAtLeast(6f).dp)
                                ) {
                                    el.paragraphs.forEach { para ->
                                        val annotated: AnnotatedString = remember(para, scale, textBoost, minReadableSp, isDarkSlide) {
                                            buildAnnotatedString {
                                                para.runs.forEach { run ->
                                                    val displayColor = if (isDarkSlide && run.color.luminance() in 0.25f..0.85f) {
                                                        Color(
                                                            red = (run.color.red + (1f - run.color.red) * 0.38f).coerceIn(0f, 1f),
                                                            green = (run.color.green + (1f - run.color.green) * 0.38f).coerceIn(0f, 1f),
                                                            blue = (run.color.blue + (1f - run.color.blue) * 0.38f).coerceIn(0f, 1f),
                                                            alpha = run.color.alpha
                                                        )
                                                    } else run.color
                                                    withStyle(
                                                        SpanStyle(
                                                            color = displayColor,
                                                            fontSize = (run.fontSizePt * scale * textBoost).coerceIn(minReadableSp, 36f).sp,
                                                            fontWeight = if (run.bold) FontWeight.Bold else FontWeight.Normal,
                                                            fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal,
                                                            textDecoration = if (run.underline) TextDecoration.Underline else TextDecoration.None
                                                        )
                                                    ) {
                                                        append(run.text)
                                                    }
                                                }
                                            }
                                        }
                                        val avgFontPt = para.runs.firstOrNull()?.fontSizePt ?: 14f
                                        val effectiveAvgSp = (avgFontPt * scale * textBoost).coerceIn(minReadableSp, 36f)
                                        val lineH = (effectiveAvgSp * 1.32f).coerceIn(16f, 44f).sp
                                        Text(
                                            text = annotated,
                                            textAlign = para.align,
                                            lineHeight = lineH,
                                            overflow = TextOverflow.Clip,
                                            style = TextStyle(
                                                textDirection = if (para.isRtl) TextDirection.Rtl else TextDirection.Content
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is PptxElement.Table -> {
                        Column(
                            modifier = Modifier
                                .offset(x = leftDp, y = topDp)
                                .size(width = widthDp, height = heightDp)
                                .border(0.6.dp, Color(0xFFB0BEC5))
                        ) {
                            val rowWeight = 1f / el.rows.size.coerceAtLeast(1)
                            el.rows.forEach { rowCells ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(rowWeight)
                                ) {
                                    rowCells.forEachIndexed { colIdx, cell ->
                                        val w = el.colFractions.getOrElse(colIdx) { 1f / rowCells.size.coerceAtLeast(1) }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .weight(w.coerceAtLeast(0.05f))
                                                .background(cell.fill ?: Color.Transparent)
                                                .border(0.4.dp, Color(0xFFCFD8DC))
                                                .padding((2f * scale).coerceAtLeast(1.5f).dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = cell.text,
                                                color = cell.textColor,
                                                fontSize = (cell.fontSizePt * scale).coerceIn(5.5f, 16f).sp,
                                                fontWeight = if (cell.bold) FontWeight.Bold else FontWeight.Normal,
                                                textAlign = cell.align,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(textDirection = TextDirection.Content),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "${slide.number}",
                color = (if (isDarkSlide) Color.White else Color.Black).copy(alpha = 0.62f),
                style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}
