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

    private val _recordingState = MutableStateFlow(AudioRecordingState())
    val recordingState: StateFlow<AudioRecordingState> = _recordingState.asStateFlow()
    val playbackState: StateFlow<PlaybackState> = player.playbackState

    fun startRecording(): Boolean {
        if (_recordingState.value.isRecording) return true
        if (!recorder.startRecording()) return false
        _recordingState.value = AudioRecordingState(isRecording = true, elapsedMs = 0L)
        timerJob?.cancel()
        val startElapsed = SystemClock.elapsedRealtime()
        timerJob = scope.launch {
            while (_recordingState.value.isRecording) {
                delay(100)
                _recordingState.value = AudioRecordingState(
                    isRecording = true,
                    elapsedMs = SystemClock.elapsedRealtime() - startElapsed
                )
            }
        }
        return true
    }

    fun stopRecording(onResult: (AudioRecordResult) -> Unit) {
        resetRecordingState()
        val pending = recorder.stopAndDetachFile() ?: return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val file = pending.file
                    if (!file.exists() || file.length() == 0L || pending.durationMs < 500L) {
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
            if (result != null) onResult(result)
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
}
