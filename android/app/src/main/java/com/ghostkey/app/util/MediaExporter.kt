package com.ghostkey.app.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.ghostkey.app.MainActivity
import com.ghostkey.app.crypto.WireFormat
import java.io.File
import java.io.FileOutputStream

/**
 * Controlled external export utility for media explicitly marked `allowSave = true`
 * by the sender (or outgoing media authored by the local user).
 */
internal object MediaExporter {

    private const val SHARED_EXPORT_DIR = "shared_export"

    fun saveToDevice(
        context: Context,
        bytes: ByteArray,
        filename: String,
        mimeType: String
    ): Result<String> = runCatching {
        require(bytes.isNotEmpty()) { "Media buffer is empty" }
        val safeName = WireFormat.sanitizeFilename(filename).ifBlank { "ghostkey_media" }
        val effectiveMime = mimeType.ifBlank { "application/octet-stream" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val (collection, relativeDir) = when {
                effectiveMime.startsWith("image/", ignoreCase = true) ->
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_PICTURES + "/GhostKey"
                effectiveMime.startsWith("video/", ignoreCase = true) ->
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_MOVIES + "/GhostKey"
                else ->
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_DOWNLOADS + "/GhostKey"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, effectiveMime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Could not allocate MediaStore entry")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("Could not open MediaStore stream")
                val done = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            safeName
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val targetDir = if (downloadsDir != null && (downloadsDir.exists() || downloadsDir.mkdirs()) && downloadsDir.canWrite()) {
                File(downloadsDir, "GhostKey").apply { mkdirs() }
            } else {
                File(fallbackDir, "GhostKey").apply { mkdirs() }
            }
            val outFile = uniqueFile(targetDir, safeName)
            FileOutputStream(outFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            outFile.name
        }
    }

    fun shareExternally(
        context: Context,
        bytes: ByteArray,
        filename: String,
        mimeType: String
    ): Result<Unit> = runCatching {
        require(bytes.isNotEmpty()) { "Media buffer is empty" }
        val safeName = WireFormat.sanitizeFilename(filename).ifBlank { "ghostkey_media" }
        val effectiveMime = mimeType.ifBlank { "*/*" }

        val exportDir = File(context.cacheDir, SHARED_EXPORT_DIR)
        if (exportDir.exists()) {
            exportDir.listFiles()?.forEach { file ->
                if (file.isFile) runCatching { shredAndDeleteFile(file) }
                else runCatching { file.deleteRecursively() }
            }
        } else {
            exportDir.mkdirs()
        }
        val exportFile = File(exportDir, safeName)
        FileOutputStream(exportFile).use { out ->
            out.write(bytes)
            out.flush()
        }

        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, exportFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = effectiveMime
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, safeName).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        MainActivity.isExternalPickerActive = true
        context.startActivity(chooser)
    }

    fun purgeSharedExports(context: Context) {
        runCatching {
            val exportDir = File(context.cacheDir, SHARED_EXPORT_DIR)
            if (exportDir.exists()) {
                exportDir.listFiles()?.forEach { file ->
                    if (file.isFile) shredAndDeleteFile(file)
                    else file.deleteRecursively()
                }
                exportDir.delete()
            }
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var counter = 1
        while (candidate.exists() && counter < 10_000) {
            candidate = File(dir, "${stem}_$counter$ext")
            counter++
        }
        return candidate
    }
}
