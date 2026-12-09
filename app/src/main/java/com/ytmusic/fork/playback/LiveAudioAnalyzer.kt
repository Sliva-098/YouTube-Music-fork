package com.ytmusic.fork.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Snapshot of live real-time audio energy and frequency bands extracted directly
 * from ExoPlayer's PCM audio pipeline (zero microphone permissions needed).
 */
data class LiveAudioMetrics(
    val energy: Float = 0f,
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val beatPulse: Float = 0f,
    val bands: FloatArray = FloatArray(8)
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

/**
 * Zero-permission, lock-free real-time PCM audio analyzer attached to ExoPlayer via
 * [TeeAudioProcessor.AudioBufferSink].
 *
 * Performs a lightweight 128-point Radix-2 FFT on decoded 16-bit PCM frames with:
 * - Automatic Gain Control (AGC) so quiet acoustic tracks and loud phonk tracks both animate richly.
 * - Real-time bass / mid / treble separation + 8 log-spaced frequency bands.
 * - Instantaneous beat-onset detection (energy flux over rolling average) for crisp ferrofluid spikes.
 */
@OptIn(UnstableApi::class)
class LiveAudioAnalyzer : TeeAudioProcessor.AudioBufferSink {

    private var sampleRateHz = 44100
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT

    // Pre-allocated buffers (zero GC on ExoPlayer audio thread)
    private val pcmWindow = FloatArray(FFT_SIZE)
    private var pcmFill = 0
    private val real = FloatArray(FFT_SIZE)
    private val imag = FloatArray(FFT_SIZE)
    private val hann = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val rawBands = FloatArray(BAND_COUNT)
    private val smoothBands = FloatArray(BAND_COUNT)

    private var rollingBassAvg = 0.08f
    private var rollingAgcPeak = 0.25f
    private var smoothEnergy = 0f
    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothTreble = 0f
    private var smoothBeat = 0f

    @Volatile
    private var lastAudioTimestampMs = 0L

    @Volatile
    var latest: LiveAudioMetrics = LiveAudioMetrics()
        private set

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceAtLeast(1)
        this.encoding = encoding
        pcmFill = 0
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) return
        val dup = buffer.duplicate()
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameStep = bytesPerSample * channelCount
        if (frameStep <= 0) return

        // Downsample by 4x (~11 kHz effective Nyquist ~5.5 kHz) so 128-pt FFT gives crisp bass resolution (~86 Hz/bin)
        val strideBytes = frameStep * DOWNSAMPLE_FACTOR
        var pos = dup.position()
        val limit = dup.limit()

        while (pos + bytesPerSample <= limit) {
            val sample = if (encoding == C.ENCODING_PCM_FLOAT) {
                dup.getFloat(pos).coerceIn(-1f, 1f)
            } else {
                dup.getShort(pos).toFloat() / 32768f
            }
            pcmWindow[pcmFill++] = sample
            if (pcmFill >= FFT_SIZE) {
                analyzeWindow()
                pcmFill = 0
            }
            pos += strideBytes
        }
    }

    /**
     * Called by the 60fps UI animation loop to read smoothly decaying metrics even if
     * playback is paused or between audio buffers.
     */
    fun sampleForFrame(isPlaying: Boolean): LiveAudioMetrics {
        val now = System.currentTimeMillis()
        val stale = !isPlaying || (now - lastAudioTimestampMs) > 250L
        if (stale) {
            smoothEnergy *= 0.88f
            smoothBass *= 0.86f
            smoothMid *= 0.88f
            smoothTreble *= 0.86f
            smoothBeat *= 0.82f
            for (i in 0 until BAND_COUNT) {
                smoothBands[i] *= 0.86f
            }
            if (smoothEnergy < 0.004f) {
                return LiveAudioMetrics()
            }
            return LiveAudioMetrics(
                energy = smoothEnergy,
                bass = smoothBass,
                mid = smoothMid,
                treble = smoothTreble,
                beatPulse = smoothBeat,
                bands = smoothBands.copyOf()
            )
        }
        return latest
    }

    private fun analyzeWindow() {
        var sumSq = 0f
        for (i in 0 until FFT_SIZE) {
            val s = pcmWindow[i]
            sumSq += s * s
            real[i] = s * hann[i]
            imag[i] = 0f
        }
        val rms = sqrt(sumSq / FFT_SIZE)

        fftInPlace(real, imag)

        // Bin ranges for 128-pt FFT at ~11025 Hz (~86 Hz per bin):
        // Bin 1: ~86Hz (sub/kick), Bin 2: ~172Hz (punch bass), Bin 3-4: ~258-344Hz (low mid),
        // Bin 5-7: ~430-600Hz, Bin 8-12: ~690-1030Hz (vocals/snare), Bin 13-20: ~1.1-1.7kHz,
        // Bin 21-35: ~1.8-3kHz, Bin 36-62: ~3.1-5.3kHz (hi-hat/presence)
        rawBands[0] = avgMag(1, 1) * 1.15f
        rawBands[1] = avgMag(2, 2) * 1.10f
        rawBands[2] = avgMag(3, 4) * 1.05f
        rawBands[3] = avgMag(5, 7)
        rawBands[4] = avgMag(8, 12) * 1.10f
        rawBands[5] = avgMag(13, 21) * 1.25f
        rawBands[6] = avgMag(22, 36) * 1.45f
        rawBands[7] = avgMag(37, 62) * 1.70f

        // Automatic Gain Control (AGC) so both calm acoustic songs and loud phonk animate cleanly
        var windowMax = rms * 2.2f
        for (i in 0 until BAND_COUNT) {
            if (rawBands[i] > windowMax) windowMax = rawBands[i]
        }
        rollingAgcPeak = if (windowMax > rollingAgcPeak) {
            rollingAgcPeak * 0.85f + windowMax * 0.15f
        } else {
            (rollingAgcPeak * 0.994f).coerceAtLeast(0.12f)
        }
        val invGain = 1f / rollingAgcPeak.coerceAtLeast(0.12f)

        for (i in 0 until BAND_COUNT) {
            val normalized = (ln(1f + rawBands[i] * invGain * 3.8f) / ln(4.8f)).coerceIn(0f, 1f)
            // Fast attack, silky decay
            smoothBands[i] = if (normalized > smoothBands[i]) {
                smoothBands[i] * 0.35f + normalized * 0.65f
            } else {
                smoothBands[i] * 0.78f + normalized * 0.22f
            }
        }

        val bassNow = (smoothBands[0] * 0.6f + smoothBands[1] * 0.4f).coerceIn(0f, 1f)
        val midNow = ((smoothBands[2] + smoothBands[3] + smoothBands[4] + smoothBands[5]) * 0.25f).coerceIn(0f, 1f)
        val trebleNow = ((smoothBands[6] + smoothBands[7]) * 0.5f).coerceIn(0f, 1f)
        val energyNow = (rms * invGain * 1.65f).coerceIn(0f, 1f)

        // Beat onset detector: sharp rise when bass+lowMid punches above rolling average
        val punch = bassNow * 0.72f + smoothBands[2] * 0.28f
        val flux = (punch - rollingBassAvg * 1.12f).coerceAtLeast(0f)
        rollingBassAvg = rollingBassAvg * 0.93f + punch * 0.07f
        val beatTrigger = (flux * 3.8f).coerceIn(0f, 1f)

        smoothBass = smoothBass * 0.4f + bassNow * 0.6f
        smoothMid = smoothMid * 0.5f + midNow * 0.5f
        smoothTreble = smoothTreble * 0.45f + trebleNow * 0.55f
        smoothEnergy = smoothEnergy * 0.55f + energyNow * 0.45f
        smoothBeat = if (beatTrigger > smoothBeat) {
            beatTrigger
        } else {
            smoothBeat * 0.84f
        }

        lastAudioTimestampMs = System.currentTimeMillis()
        latest = LiveAudioMetrics(
            energy = smoothEnergy,
            bass = smoothBass,
            mid = smoothMid,
            treble = smoothTreble,
            beatPulse = smoothBeat,
            bands = smoothBands.copyOf()
        )
    }

    private fun avgMag(startBin: Int, endBin: Int): Float {
        var sum = 0f
        var count = 0
        val maxBin = (FFT_SIZE / 2) - 1
        for (b in startBin.coerceAtLeast(1)..endBin.coerceAtMost(maxBin)) {
            val r = real[b]
            val im = imag[b]
            sum += sqrt(r * r + im * im) / (FFT_SIZE * 0.5f)
            count++
        }
        return if (count > 0) sum / count else 0f
    }

    private fun fftInPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = (-2.0 * PI / len).toFloat()
            val wLenRe = cos(ang.toDouble()).toFloat()
            val wLenIm = sin(ang.toDouble()).toFloat()
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                val half = len shr 1
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + half] * wRe - im[i + k + half] * wIm
                    val vIm = re[i + k + half] * wIm + im[i + k + half] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + half] = uRe - vRe
                    im[i + k + half] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    companion object {
        private const val FFT_SIZE = 128
        private const val DOWNSAMPLE_FACTOR = 4
        const val BAND_COUNT = 8
    }
}
