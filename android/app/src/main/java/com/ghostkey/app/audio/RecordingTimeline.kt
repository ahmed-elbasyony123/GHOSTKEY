package com.ghostkey.app.audio

/**
 * Elapsed-time accounting for a voice note that can be paused and resumed.
 *
 * Paused spans are excluded, so the counter shows how much audio was actually captured and a
 * pause does not inflate the duration that gets sent.
 */
internal class RecordingTimeline(private val nowMs: () -> Long) {

    private var startedAtMs = 0L
    private var pausedAtMs = 0L
    private var pausedTotalMs = 0L
    private var active = false
    private var paused = false

    val isRunning: Boolean get() = active
    val isPaused: Boolean get() = paused

    fun start() {
        startedAtMs = nowMs()
        pausedAtMs = 0L
        pausedTotalMs = 0L
        active = true
        paused = false
    }

    fun pause() {
        if (!active || paused) return
        pausedAtMs = nowMs()
        paused = true
    }

    fun resume() {
        if (!active || !paused) return
        pausedTotalMs += (nowMs() - pausedAtMs).coerceAtLeast(0L)
        pausedAtMs = 0L
        paused = false
    }

    fun elapsedMs(): Long {
        if (!active) return 0L
        val end = if (paused) pausedAtMs else nowMs()
        return (end - startedAtMs - pausedTotalMs).coerceAtLeast(0L)
    }

    fun reset() {
        startedAtMs = 0L
        pausedAtMs = 0L
        pausedTotalMs = 0L
        active = false
        paused = false
    }
}
