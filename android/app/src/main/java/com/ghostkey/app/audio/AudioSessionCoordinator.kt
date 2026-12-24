package com.ghostkey.app.audio

import android.content.Context
import android.os.SystemClock
import com.ghostkey.app.util.shredAndDeleteFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AudioRecordingState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L
)

/**
 * Coordinates in-RAM voice-note recording, elapsed timer updates, and zero-disk audio playback.
 */
internal class AudioSessionCoordinator(
    appContext: Context,
    private val scope: CoroutineScope
) {
    private val recorder = AudioRecorderManager(appContext)
    private val player = AudioPlayerManager()
    private var timerJob: Job? = null
    private val timeline = RecordingTimeline { SystemClock.elapsedRealtime() }

    private val _recordingState = MutableStateFlow(AudioRecordingState())
    val recordingState: StateFlow<AudioRecordingState> = _recordingState.asStateFlow()
    val playbackState: StateFlow<PlaybackState> = player.playbackState

    fun startRecording(): Boolean {
        if (_recordingState.value.isRecording) return true
        if (!recorder.startRecording()) return false
        timeline.start()
        _recordingState.value = AudioRecordingState(isRecording = true, elapsedMs = 0L)
        timerJob?.cancel()
        timerJob = scope.launch {
            while (_recordingState.value.isRecording) {
                delay(100)
                _recordingState.value = AudioRecordingState(
                    isRecording = true,
                    isPaused = timeline.isPaused,
                    elapsedMs = timeline.elapsedMs()
                )
            }
        }
        return true
    }

    /** Pauses capture. Used when an interruption takes the app out of the foreground. */
    fun pauseRecording(): Boolean {
        if (!_recordingState.value.isRecording) return false
        if (!recorder.pauseRecording()) return false
        timeline.pause()
        _recordingState.value = AudioRecordingState(
            isRecording = true,
            isPaused = true,
            elapsedMs = timeline.elapsedMs()
        )
        return true
    }

    fun resumeRecording(): Boolean {
        if (!_recordingState.value.isRecording) return false
        if (!recorder.resumeRecording()) return false
        timeline.resume()
        _recordingState.value = AudioRecordingState(
            isRecording = true,
            isPaused = false,
            elapsedMs = timeline.elapsedMs()
        )
        return true
    }

    fun stopRecording(onResult: (AudioRecordResult) -> Unit) {
        stopRecordingReporting { result -> if (result != null) onResult(result) }
    }

    /**
     * Stops the recorder and reports the capture, including the case where nothing usable was
     * captured (`null`). Interruption handling needs that distinction so a lost recording can be
     * reported instead of vanishing.
     */
    fun stopRecordingReporting(onResult: (AudioRecordResult?) -> Unit) {
        resetRecordingState()
        val pending = recorder.stopAndDetachFile()
        if (pending == null) {
            onResult(null)
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val file = pending.file
                    if (!file.exists() || file.length() == 0L || pending.durationMs < MIN_KEEP_DURATION_MS) {
                        null
                    } else {
                        AudioRecordResult(
                            bytes = file.readBytes(),
                            mimeType = pending.mimeType,
                            filename = pending.filename,
                            durationMs = pending.durationMs
                        )
                    }
                } catch (_: Exception) {
                    null
                } finally {
                    shredAndDeleteFile(pending.file)
                }
            }
            onResult(result)
        }
    }

    fun cancelRecording() {
        resetRecordingState()
        val pendingFile = recorder.cancelRecording(shredSync = false)
        if (pendingFile != null) {
            scope.launch(Dispatchers.IO) { shredAndDeleteFile(pendingFile) }
        }
    }

    private fun resetRecordingState() {
        timerJob?.cancel()
        timerJob = null
        timeline.reset()
        _recordingState.value = AudioRecordingState()
    }

    fun togglePlayback(messageId: String, audioBytes: ByteArray) {
        player.play(messageId, audioBytes)
    }

    fun seekTo(messageId: String, fraction: Float) {
        player.seekTo(messageId, fraction)
    }

    fun close() {
        resetRecordingState()
        recorder.cancelRecording()
        player.stop()
    }

    fun wipe() {
        resetRecordingState()
        player.wipe()
        recorder.wipe()
    }

    private companion object {
        /** Captures shorter than this are treated as empty, matching the push-to-talk path. */
        const val MIN_KEEP_DURATION_MS = 500L
    }
}
