package com.ghostkey.app.util

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.RandomAccessFile

/**
 * Overwrites a temporary camera file with zeros before unlinking it so captured
 * photos/videos do not linger in flash storage.
 */
fun shredAndDeleteFile(file: File?) {
    if (file == null || !file.exists()) return
    if (file.isFile) {
        runCatching {
            val len = file.length()
            if (len > 0L) {
                RandomAccessFile(file, "rw").use { raf ->
                    val zeros = ByteArray(8192)
                    var remaining = len
                    raf.seek(0L)
                    while (remaining > 0L) {
                        val chunk = minOf(remaining, zeros.size.toLong()).toInt()
                        raf.write(zeros, 0, chunk)
                        remaining -= chunk
                    }
                    raf.fd.sync()
                }
            }
        }
    }
    file.delete()
}

fun deleteTemporaryCameraMedia(uri: Uri) {
    if (uri.scheme == "file") {
        shredAndDeleteFile(uri.path?.let(::File))
    }
}

fun shredCameraCacheDirectory(context: Context) {
    val dir = File(context.cacheDir, "camera")
    if (!dir.exists()) return
    dir.listFiles()?.forEach(::shredAndDeleteFile)
    dir.delete()
}
