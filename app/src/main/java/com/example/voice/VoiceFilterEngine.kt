package com.example.voice

import com.example.data.MiraVoiceFilter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Lightweight, zero-dependency real-time DSP voice beautifier for 24 kHz 16-bit mono PCM.
 * Shapes vocal warmth, removes telephone/VOIP boxiness, adds airy high-frequency sparkle,
 * and applies an optional intimate micro-room reflection without blocking audio playback.
 */
class VoiceFilterProcessor(
    private val sampleRate: Int = 24000,
    initialFilter: MiraVoiceFilter = MiraVoiceFilter.CUTE_BUBBLY
) {

    @Volatile
    private var activeFilter: MiraVoiceFilter = initialFilter

    private val warmthShelf = Biquad()
    private val mudCutPeak = Biquad()
    private val presencePeak = Biquad()
    private val airShelf = Biquad()

    // Intimate micro-reverb delay buffer (~42 ms max @ 24kHz -> 1024 samples)
    private val delayBufSize = 2048
    private val delayBuf = FloatArray(delayBufSize)
    private var delayWriteIdx = 0
    private val tap1Samples = (0.019f * sampleRate).toInt().coerceIn(64, delayBufSize - 1)
    private val tap2Samples = (0.031f * sampleRate).toInt().coerceIn(96, delayBufSize - 1)
    private var reverbDampState = 0f

    init {
        configureCoefficients(initialFilter)
    }

    @Synchronized
    fun setFilter(filter: MiraVoiceFilter) {
        if (activeFilter == filter) return
        activeFilter = filter
        configureCoefficients(filter)
    }

    @Synchronized
    fun resetState() {
        warmthShelf.reset()
        mudCutPeak.reset()
        presencePeak.reset()
        airShelf.reset()
        delayBuf.fill(0f)
        delayWriteIdx = 0
        reverbDampState = 0f
    }

    private fun configureCoefficients(filter: MiraVoiceFilter) {
        warmthShelf.setLowShelf(sampleRate.toFloat(), 235f, 0.707f, filter.warmthGainDb)
        mudCutPeak.setPeakingEq(sampleRate.toFloat(), 440f, 1.15f, filter.mudCutDb)
        presencePeak.setPeakingEq(sampleRate.toFloat(), 2650f, 0.95f, filter.presenceGainDb)
        airShelf.setHighShelf(sampleRate.toFloat(), 5100f, 0.707f, filter.airGainDb)
    }

    @Synchronized
    fun processPcm16InPlace(pcmBytes: ByteArray, length: Int = pcmBytes.size) {
        val reverbMix = activeFilter.reverbMix
        val dryMix = 1f - (reverbMix * 0.25f)
        var i = 0
        while (i + 1 < length) {
            val lo = pcmBytes[i].toInt() and 0xFF
            val hi = pcmBytes[i + 1].toInt()
            val sampleInt = (hi shl 8) or lo
            var x = sampleInt / 32768f

            // Multi-band EQ sculpting for sweeter, brighter, less boxy vocal tone
            x = warmthShelf.process(x)
            x = mudCutPeak.process(x)
            x = presencePeak.process(x)
            x = airShelf.process(x)

            // Optional soft intimate micro-reverb
            if (reverbMix > 0.005f) {
                val idx1 = (delayWriteIdx - tap1Samples + delayBufSize) % delayBufSize
                val idx2 = (delayWriteIdx - tap2Samples + delayBufSize) % delayBufSize
                val wetRaw = 0.62f * delayBuf[idx1] + 0.38f * delayBuf[idx2]
                // Gentle one-pole low-pass damping on early reflections for silkiness
                reverbDampState = reverbDampState * 0.45f + wetRaw * 0.55f
                delayBuf[delayWriteIdx] = x + reverbDampState * 0.14f
                delayWriteIdx = (delayWriteIdx + 1) % delayBufSize
                x = x * dryMix + reverbDampState * reverbMix
            }

            // Smooth soft limiter prevents harsh clipping while preserving loudness
            val limited = if (x > 0.85f || x < -0.85f) {
                tanh(x.toDouble()).toFloat()
            } else {
                x
            }

            val outInt = (limited * 32767f).toInt().coerceIn(-32768, 32767)
            pcmBytes[i] = (outInt and 0xFF).toByte()
            pcmBytes[i + 1] = ((outInt shr 8) and 0xFF).toByte()
            i += 2
        }
    }

    fun processPcm16Copy(pcmBytes: ByteArray): ByteArray {
        if (pcmBytes.isEmpty()) return pcmBytes
        val copy = pcmBytes.copyOf()
        processPcm16InPlace(copy, copy.size)
        return copy
    }

    private class Biquad {
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f

        private var z1 = 0f
        private var z2 = 0f

        fun reset() {
            z1 = 0f
            z2 = 0f
        }

        fun process(input: Float): Float {
            val out = b0 * input + z1
            z1 = b1 * input - a1 * out + z2
            z2 = b2 * input - a2 * out
            return out
        }

        fun setPeakingEq(fs: Float, freq: Float, q: Float, gainDb: Float) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / fs
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val nb0 = 1.0 + alpha * a
            val nb1 = -2.0 * cosW0
            val nb2 = 1.0 - alpha * a
            val na0 = 1.0 + alpha / a
            val na1 = -2.0 * cosW0
            val na2 = 1.0 - alpha / a
            normalize(nb0, nb1, nb2, na0, na1, na2)
        }

        fun setLowShelf(fs: Float, freq: Float, slope: Float, gainDb: Float) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / fs
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val nb0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val nb1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            val nb2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val na0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            val na1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            val na2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
            normalize(nb0, nb1, nb2, na0, na1, na2)
        }

        fun setHighShelf(fs: Float, freq: Float, slope: Float, gainDb: Float) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / fs
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val nb0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val nb1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            val nb2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val na0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            val na1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            val na2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
            normalize(nb0, nb1, nb2, na0, na1, na2)
        }

        private fun normalize(nb0: Double, nb1: Double, nb2: Double, na0: Double, na1: Double, na2: Double) {
            b0 = (nb0 / na0).toFloat()
            b1 = (nb1 / na0).toFloat()
            b2 = (nb2 / na0).toFloat()
            a1 = (na1 / na0).toFloat()
            a2 = (na2 / na0).toFloat()
        }
    }
}
