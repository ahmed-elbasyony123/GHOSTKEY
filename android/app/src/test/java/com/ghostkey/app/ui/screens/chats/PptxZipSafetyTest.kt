package com.ghostkey.app.ui.screens.chats

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PptxZipSafetyTest {

    private fun buildZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun extractSafePptxEntries_acceptsNormalEntriesAndSkipsPathTraversal() {
        val zip = buildZip(
            listOf(
                "ppt/presentation.xml" to "<p:presentation/>".toByteArray(),
                "../evil.xml" to "<evil/>".toByteArray(),
                "/abs/evil.xml" to "<evil/>".toByteArray(),
                "ppt/media/img.png" to byteArrayOf(1, 2, 3, 4)
            )
        )
        val extracted = extractSafePptxEntries(zip)
        assertNotNull(extracted)
        assertTrue(extracted!!.containsKey("ppt/presentation.xml"))
        assertTrue(extracted.containsKey("ppt/media/img.png"))
        assertFalse(extracted.containsKey("../evil.xml"))
        assertFalse(extracted.containsKey("/abs/evil.xml"))
    }

    @Test
    fun extractSafePptxEntries_abortsOnZipBombRatioAndPerEntryAndTotalAndCountLimits() {
        // Highly compressible 200 KB zero payload compresses down to a few hundred bytes
        val bomb = buildZip(listOf("ppt/slides/slide1.xml" to ByteArray(200 * 1024)))
        assertNull(
            "Compression ratio bomb must abort early",
            extractSafePptxEntries(bomb, maxEntryBytes = 4096, maxTotalBytes = 10 * 1024 * 1024, maxCompressionRatio = 5)
        )

        // Single entry cap
        val singleBig = buildZip(listOf("ppt/slides/slide1.xml" to ByteArray(2048)))
        assertNull(
            extractSafePptxEntries(singleBig, maxEntryBytes = 1024, maxTotalBytes = 1024 * 1024)
        )

        // Total decompressed cap across multiple small entries
        val multi = buildZip(
            (1..5).map { i -> "ppt/slides/slide$i.xml" to ByteArray(400) { i.toByte() } }
        )
        assertNull(
            extractSafePptxEntries(multi, maxEntryBytes = 1024, maxTotalBytes = 1000)
        )

        // Entry count cap
        val manyEntries = buildZip((1..10).map { i -> "ppt/slides/slide$i.xml" to "x".toByteArray() })
        assertNull(extractSafePptxEntries(manyEntries, maxEntries = 5))
    }
}
