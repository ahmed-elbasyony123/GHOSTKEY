package com.ghostkey.app.util

import android.media.MediaDataSource

/**
 * Volatile RAM-backed [MediaDataSource] so decrypted videos and thumbnails play/decode
 * without writing any plaintext bytes to disk.
 */
class MemoryMediaDataSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0 || position >= bytes.size.toLong()) return -1
        val count = minOf(size, bytes.size - position.toInt())
        System.arraycopy(bytes, position.toInt(), buffer, offset, count)
        return count
    }

    override fun getSize(): Long = bytes.size.toLong()

    override fun close() = Unit
}
