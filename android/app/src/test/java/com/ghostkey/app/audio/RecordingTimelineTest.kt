package com.ghostkey.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression cover for the reported loss: a voice note disappeared when the screen turned off and
 * the app locked. Recording now pauses on an interruption instead of stopping, and this is the
 * clock that keeps the timer honest across a pause.
 */
class RecordingTimelineTest {

    private var now = 1_000L
    private fun timeline() = RecordingTimeline { now }

    @Test
    fun elapsedTracksTimeWhileRecording() {
        val timeline = timeline()
        timeline.start()
        now += 2_500L

        assertEquals(2_500L, timeline.elapsedMs())
        assertTrue(timeline.isRunning)
        assertFalse(timeline.isPaused)
    }

    @Test
    fun pausedSpansDoNotCountTowardsTheDuration() {
        val timeline = timeline()
        timeline.start()
        now += 3_000L

        timeline.pause()
        now += 60_000L

        assertEquals("A pause must freeze the counter", 3_000L, timeline.elapsedMs())
        assertTrue(timeline.isPaused)

        timeline.resume()
        now += 2_000L

        assertEquals("Only recorded time counts", 5_000L, timeline.elapsedMs())
        assertFalse(timeline.isPaused)
    }

    @Test
    fun repeatedPausesAccumulate() {
        val timeline = timeline()
        timeline.start()
        now += 1_000L
        timeline.pause()
        now += 10_000L
        timeline.resume()
        now += 1_000L
        timeline.pause()
        now += 5_000L
        timeline.resume()
        now += 1_000L

        assertEquals(3_000L, timeline.elapsedMs())
    }

    @Test
    fun pausingTwiceDoesNotDoubleCount() {
        val timeline = timeline()
        timeline.start()
        now += 1_000L
        timeline.pause()
        now += 5_000L
        timeline.pause()
        now += 5_000L

        assertEquals(1_000L, timeline.elapsedMs())
    }

    @Test
    fun resumingWithoutPauseIsIgnored() {
        val timeline = timeline()
        timeline.start()
        now += 2_000L
        timeline.resume()
        now += 1_000L

        assertEquals(3_000L, timeline.elapsedMs())
    }

    @Test
    fun resetClearsEverything() {
        val timeline = timeline()
        timeline.start()
        now += 4_000L
        timeline.pause()
        timeline.reset()

        assertFalse(timeline.isRunning)
        assertFalse(timeline.isPaused)
        assertEquals(0L, timeline.elapsedMs())
    }

    @Test
    fun anInterruptionPausesRatherThanEndingTheRecording() {
        val timeline = timeline()
        timeline.start()
        now += 800L

        timeline.pause()

        assertTrue("The recording must still be running after an interruption", timeline.isRunning)
        assertTrue(timeline.isPaused)
        assertEquals(800L, timeline.elapsedMs())
    }
}
