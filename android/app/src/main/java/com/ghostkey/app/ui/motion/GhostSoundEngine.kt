package com.ghostkey.app.ui.motion

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Zero-dependency in-memory PCM micro-sound synthesizer for GhostKey UI cues.
 *
 * Uses ultra-short, warm, low-mid frequency percussive/organic envelopes (muted wood,
 * soft water-drop taps, and muffled thuds) with zero harsh high-pitched beeps.
 * Synthesized once in RAM (44.1 kHz, 16-bit mono) and played asynchronously only when
 * the device ringer mode is NORMAL.
 */
object GhostSoundEngine {

    enum class Cue {
        RECORD_START,
        RECORD_SEND,
        RECORD_CANCEL,
        UNLOCK_SUCCESS,
        MESSAGE_SENT,
        CAMERA_SHUTTER,
        ERROR_REJECT,
        ACHIEVEMENT_UNLOCK
    }

    private const val SAMPLE_RATE = 44_100
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "GhostSoundEngine").apply { isDaemon = true }
    }

    private val cache: Map<Cue, ShortArray> by lazy {
        mapOf(
            Cue.RECORD_START to synthRecordStart(),
            Cue.RECORD_SEND to synthRecordSend(),
            Cue.RECORD_CANCEL to synthRecordCancel(),
            Cue.UNLOCK_SUCCESS to synthUnlockTap(),
            Cue.MESSAGE_SENT to synthMessagePop(),
            Cue.CAMERA_SHUTTER to synthShutterClick(),
            Cue.ERROR_REJECT to synthSoftReject(),
            Cue.ACHIEVEMENT_UNLOCK to synthAchievementChime()
        )
    }

    fun play(context: Context, cue: Cue) {
        val allowed = runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.ringerMode == AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)
        if (!allowed) return

        executor.execute {
            runCatching {
                val pcm = cache[cue] ?: return@execute
                val bufferBytes = pcm.size * 2
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()

                val durationMs = (pcm.size * 1000L / SAMPLE_RATE) + 30L
                Thread.sleep(durationMs)
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    /** Smooth raised-cosine attack to eliminate speaker click transients. */
    private fun attackEnv(t: Double, attackSec: Double): Double {
        if (t <= 0.0) return 0.0
        if (t >= attackSec) return 1.0
        return 0.5 * (1.0 - cos(PI * t / attackSec))
    }

    /** Smooth fade-out tail on the final few milliseconds. */
    private fun tailFade(t: Double, totalSec: Double, fadeSec: Double = 0.006): Double {
        val rem = totalSec - t
        if (rem >= fadeSec) return 1.0
        if (rem <= 0.0) return 0.0
        return 0.5 * (1.0 - cos(PI * rem / fadeSec))
    }

    private fun render(durationSec: Double, masterGain: Double, sampleAt: (Double) -> Double): ShortArray {
        val n = (durationSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val v = (sampleAt(t) * masterGain * tailFade(t, durationSec)).coerceIn(-0.98, 0.98)
            out[i] = (v * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /**
     * Ultra-short (38ms), warm muted water-drop tap on mic press.
     * Finishes completely well before the mic opens (110ms delay) so it never bleeds into recordings.
     */
    private fun synthRecordStart(): ShortArray {
        val dur = 0.038
        var phase = 0.0
        return render(dur, 0.28) { t ->
            val freq = 270.0 + 165.0 * (1.0 - exp(-t * 90.0))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = attackEnv(t, 0.003) * exp(-t * 95.0)
            sin(phase) * env
        }
    }

    /**
     * Soft airy upward bubble pop (55ms) when sending a voice note.
     */
    private fun synthRecordSend(): ShortArray {
        val dur = 0.055
        var phase = 0.0
        return render(dur, 0.26) { t ->
            val freq = 300.0 + 195.0 * (1.0 - exp(-t * 72.0))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = attackEnv(t, 0.003) * exp(-t * 68.0)
            sin(phase) * env
        }
    }

    /**
     * Soft muted downward tap (48ms) when discarding a voice note.
     */
    private fun synthRecordCancel(): ShortArray {
        val dur = 0.048
        var phase = 0.0
        return render(dur, 0.24) { t ->
            val freq = 310.0 * exp(-t * 14.0) + 155.0
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = attackEnv(t, 0.004) * exp(-t * 72.0)
            sin(phase) * env
        }
    }

    /**
     * Warm, subtle muted marimba/wood double-tap (115ms) for vault unlock —
     * clean, soft, low-mid frequency, zero high-pitched ringing beep.
     */
    private fun synthUnlockTap(): ShortArray {
        val dur = 0.115
        return render(dur, 0.27) { t ->
            fun woodTap(start: Double, freq: Double, amp: Double): Double {
                val dt = t - start
                if (dt <= 0.0) return 0.0
                val env = attackEnv(dt, 0.003) * exp(-dt * 46.0)
                val body = sin(2.0 * PI * freq * dt)
                val warmth = 0.14 * sin(2.0 * PI * freq * 2.0 * dt) * exp(-dt * 110.0)
                return (body + warmth) * env * amp
            }
            woodTap(0.000, 330.0, 0.80) + woodTap(0.042, 440.0, 0.92)
        }
    }

    /**
     * Whisper-soft low bubble tap (32ms) for sending a text/media message.
     */
    private fun synthMessagePop(): ShortArray {
        val dur = 0.032
        var phase = 0.0
        return render(dur, 0.22) { t ->
            val freq = 250.0 + 160.0 * (1.0 - exp(-t * 95.0))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = attackEnv(t, 0.0025) * exp(-t * 105.0)
            sin(phase) * env
        }
    }

    /**
     * Crisp, soft-mechanical camera shutter click (36ms).
     */
    private fun synthShutterClick(): ShortArray {
        val dur = 0.036
        var seed = 0x5EED1234L
        fun nextNoise(): Double {
            seed = (seed * 1664525L + 1013904223L) and 0xFFFFFFFFL
            return ((seed.toDouble() / 0xFFFFFFFFL) * 2.0) - 1.0
        }
        return render(dur, 0.34) { t ->
            val noise = nextNoise()
            val c1 = (noise * 0.55 + sin(2.0 * PI * 1400.0 * t) * 0.45) *
                attackEnv(t, 0.001) * exp(-t * 250.0)
            val dt2 = t - 0.015
            val c2 = if (dt2 > 0.0) {
                (noise * 0.4 + sin(2.0 * PI * 1100.0 * dt2) * 0.6) *
                    attackEnv(dt2, 0.001) * exp(-dt2 * 220.0) * 0.65
            } else 0.0
            c1 + c2
        }
    }

    /**
     * Soft muffled low double-thud (95ms) for wrong PIN / error.
     */
    private fun synthSoftReject(): ShortArray {
        val dur = 0.095
        return render(dur, 0.28) { t ->
            fun thud(start: Double, freq: Double): Double {
                val dt = t - start
                if (dt <= 0.0) return 0.0
                val env = attackEnv(dt, 0.003) * exp(-dt * 58.0)
                return sin(2.0 * PI * freq * dt) * env
            }
            thud(0.0, 155.0) * 0.82 + thud(0.044, 122.0) * 0.90
        }
    }

    /**
     * Warm two-step rising achievement chime (280ms) for Easter Egg unlocks.
     */
    private fun synthAchievementChime(): ShortArray {
        val dur = 0.28
        return render(dur, 0.32) { t ->
            fun note(start: Double, freq: Double, decay: Double): Double {
                val dt = t - start
                if (dt <= 0.0) return 0.0
                val env = attackEnv(dt, 0.005) * exp(-dt * decay)
                return (sin(2.0 * PI * freq * dt) * 0.78 + sin(2.0 * PI * freq * 2.0 * dt) * 0.22) * env
            }
            note(0.0, 523.25, 16.0) * 0.72 +
                note(0.068, 659.25, 14.0) * 0.82 +
                note(0.135, 783.99, 10.5) * 0.95
        }
    }
}
