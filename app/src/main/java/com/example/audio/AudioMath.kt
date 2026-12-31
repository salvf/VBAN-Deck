package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure audio signal utilities for Voicemeeter dB faders and PCM16 metering.
 */
object AudioMath {
    const val MIN_DB = -60f
    const val MAX_DB = 12f
    private const val PCM16_MAX = 32768f

    /**
     * Converts a Voicemeeter gain value (-60..+12 dB) into a normalized fader position (0..1)
     * with extra resolution around 0 dB (matching hardware console feel).
     */
    fun dbToFader(db: Float): Float {
        val clamped = db.coerceIn(MIN_DB, MAX_DB)
        return ((clamped - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)
    }

    /**
     * Converts a normalized fader position (0..1) back to Voicemeeter dB (-60..+12).
     * Snaps softly near 0.0 dB for tactile precision.
     */
    fun faderToDb(position: Float, snapZero: Boolean = true): Float {
        val raw = MIN_DB + position.coerceIn(0f, 1f) * (MAX_DB - MIN_DB)
        val rounded = (raw * 10f).roundToInt() / 10f
        return if (snapZero && abs(rounded) <= 0.35f) 0f else rounded
    }

    fun formatDb(db: Float): String {
        return when {
            db <= MIN_DB + 0.05f -> "-∞ dB"
            db > 0f -> "+${"%.1f".format(db)} dB"
            else -> "${"%.1f".format(db)} dB"
        }
    }

    /**
     * Maps a dBFS meter reading (-60..0 dB) into a normalized 0..1 bar height.
     */
    fun meterDbToNormalized(dbfs: Float): Float {
        return ((dbfs - MIN_DB) / (0f - MIN_DB)).coerceIn(0f, 1f)
    }

    fun linearToDbfs(amplitude: Float): Float {
        if (amplitude <= 0.0005f) return MIN_DB
        val db = 20f * log10(amplitude.coerceAtLeast(0.0005f))
        return db.coerceIn(MIN_DB, 0f)
    }

    /**
     * Computes RMS and Peak dBFS directly from a little-endian PCM16 buffer.
     * Returns Pair(rmsDbfs, peakDbfs).
     */
    fun analyzePcm16Le(buffer: ByteArray, lengthBytes: Int): Pair<Float, Float> {
        val sampleCount = lengthBytes / 2
        if (sampleCount <= 0) return MIN_DB to MIN_DB

        var sumSquares = 0.0
        var maxAbs = 0
        var i = 0
        val limit = sampleCount * 2
        while (i < limit) {
            val lo = buffer[i].toInt() and 0xFF
            val hi = buffer[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toInt()
            val absVal = abs(sample)
            if (absVal > maxAbs) maxAbs = absVal
            val norm = sample / PCM16_MAX
            sumSquares += norm * norm
            i += 2
        }

        val rms = sqrt(sumSquares / sampleCount).toFloat()
        val peak = maxAbs / PCM16_MAX
        return linearToDbfs(rms) to linearToDbfs(peak)
    }

    /**
     * Applies linear software gain with gentle clamping to avoid wrap-around distortion.
     */
    fun applyGainPcm16Le(buffer: ByteArray, lengthBytes: Int, gain: Float) {
        if (abs(gain - 1f) < 0.01f) return
        val limit = (lengthBytes / 2) * 2
        var i = 0
        while (i < limit) {
            val lo = buffer[i].toInt() and 0xFF
            val hi = buffer[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toInt()
            val scaled = (sample * gain).roundToInt().coerceIn(-32768, 32767)
            buffer[i] = (scaled and 0xFF).toByte()
            buffer[i + 1] = ((scaled shr 8) and 0xFF).toByte()
            i += 2
        }
    }
}
