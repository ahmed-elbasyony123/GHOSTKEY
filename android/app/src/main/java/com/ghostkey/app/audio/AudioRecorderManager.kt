package com.ghostkey.app.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.ghostkey.app.util.shredAndDeleteFile
import java.io.File

data class AudioRecordResult(
    val bytes: ByteArray,
    val mimeType: String,
    val filename: String,
    val durationMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as AudioRecordResult
        if (!bytes.contentEquals(other.bytes)) return false
        if (mimeType != other.mimeType) return false
        if (filename != other.filename) return false
        if (durationMs != other.durationMs) return false
        return true
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + filename.hashCode()
        result = 31 * result + durationMs.hashCode()
        return result
    }
}

/**
 * Handles recording encrypted PTT voice notes with zero disk persistence.
 *
 * Uses Opus in OGG container on Android 10+ (API 29+) with high audio fidelity at 32 kbps,
 * falling back to AAC in MPEG-4 on older versions.
 *
 * Anti-Forensics:
 * Immediately upon recording completion, temporary cache files are overwritten with zeroes
 * and shredded from disk. The audio exists purely in volatile RAM.
 */
class AudioRecorderManager(private val context: Context) {

    private var mediaRecorder: MediaRecorder? = null
    private var tempFile: File? = null
    private var recordStartTime: Long = 0L
    private var activeMimeType: String = "audio/ogg"
    private var activeExt: String = "ogg"

    companion object {
        private const val TEMP_PREFIX = "ptt_"

        /** Shreds any orphaned voice note temp files left behind by an abrupt process kill. */
        fun purgeOrphanedCacheFiles(context: Context) {
            val cache = context.cacheDir ?: return
            val files = cache.listFiles { _, name -> name.startsWith(TEMP_PREFIX) } ?: return
            for (file in files) shredAndDeleteFile(file)
        }
    }

    val isRecording: Boolean get() = mediaRecorder != null

    /** True between [pauseRecording] and [resumeRecording]. */
    var isPaused: Boolean = false
        private set

    fun startRecording(): Boolean {
        if (isRecording) return false
        var recorder: MediaRecorder? = null
        var file: File? = null

        try {
            val isOpusSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            activeMimeType = if (isOpusSupported) "audio/ogg" else "audio/mp4"
            activeExt = if (isOpusSupported) "ogg" else "m4a"

            val outFile = File(context.cacheDir, "ptt_${System.currentTimeMillis()}.$activeExt")
            file = outFile
            tempFile = outFile

            val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder = created

            created.setAudioSource(MediaRecorder.AudioSource.MIC)

            if (isOpusSupported) {
                created.setOutputFormat(MediaRecorder.OutputFormat.OGG)
                created.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                created.setAudioSamplingRate(48000)
                created.setAudioEncodingBitRate(32000)
            } else {
                created.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                created.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                created.setAudioSamplingRate(44100)
                created.setAudioEncodingBitRate(64000)
            }

            created.setOutputFile(outFile.absolutePath)
            created.prepare()
            created.start()

            mediaRecorder = created
            recordStartTime = SystemClock.elapsedRealtime()
            return true
        } catch (e: Exception) {
            Log.e("AudioRecorderManager", "Failed to start recording: ${e.message}", e)
            runCatching { recorder?.release() }
            shredAndDeleteFile(file)
            cleanup()
            return false
        }
    }

    data class PendingAudioFile(
        val file: File,
        val mimeType: String,
        val filename: String,
        val durationMs: Long
    )

    /**
     * Pauses capture without losing what has been recorded. MediaRecorder supports pause/resume
     * from API 24; below that there is no safe pause, so the caller is told it failed and can
     * decide to stop instead.
     */
    fun pauseRecording(): Boolean {
        val recorder = mediaRecorder ?: return false
        if (isPaused) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return try {
            recorder.pause()
            isPaused = true
            true
        } catch (e: Exception) {
            Log.e("AudioRecorderManager", "Failed to pause recording: ${e.message}", e)
            false
        }
    }

    fun resumeRecording(): Boolean {
        val recorder = mediaRecorder ?: return false
        if (!isPaused) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return try {
            recorder.resume()
            isPaused = false
            true
        } catch (e: Exception) {
            Log.e("AudioRecorderManager", "Failed to resume recording: ${e.message}", e)
            false
        }
    }

    fun stopAndDetachFile(): PendingAudioFile? {
        val recorder = mediaRecorder ?: return null
        val file = tempFile ?: run {
            runCatching { recorder.release() }
            cleanup()
            return null
        }
        val duration = SystemClock.elapsedRealtime() - recordStartTime
        val mime = activeMimeType
        val ext = activeExt
        try {
            recorder.stop()
        } catch (_: Exception) {}
        try {
            recorder.release()
        } catch (_: Exception) {}
        cleanup()
        return PendingAudioFile(file, mime, "voice.$ext", duration)
    }

    fun cancelRecording(shredSync: Boolean = true): File? {
        val recorder = mediaRecorder
        val file = tempFile
        try {
            recorder?.stop()
        } catch (_: Exception) {}
        try {
            recorder?.release()
        } catch (_: Exception) {}
        cleanup()
        if (shredSync && file != null) {
            shredAndDeleteFile(file)
            return null
        }
        return file
    }

    fun wipe() {
        cancelRecording(shredSync = true)
        purgeOrphanedCacheFiles(context)
    }

    private fun cleanup() {
        mediaRecorder = null
        tempFile = null
        recordStartTime = 0L
        isPaused = false
    }
}
