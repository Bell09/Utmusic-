package com.usic.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.usic.player.nativebridge.DspParamsNative
import com.usic.player.nativebridge.RustCoreBridge
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Lightweight zero-permission Media3 AudioProcessor that:
 * 1) Delegates PCM DSP (7-band EQ, reverb, muffle, 8D spatial panning, stereo balance) and
 *    512-pt FFT spectrum analysis to `rust_core` when available via [RustCoreBridge].
 * 2) Falls back seamlessly to a real-time 21-band Goertzel analyzer + stereo L/R balance
 *    attenuation in pure Kotlin when running without native Rust bindings.
 */
@OptIn(UnstableApi::class)
class SpectrumAudioProcessor : BaseAudioProcessor() {

    companion object {
        const val BAR_COUNT = 21
        private const val WINDOW_SIZE = 512
        private val FREQ_CENTERS = floatArrayOf(
            50f, 65f, 90f, 125f, 170f, 230f, 310f,
            400f, 540f, 730f, 1000f, 1380f, 1850f, 2400f,
            3200f, 4300f, 6000f, 7800f, 9800f, 12000f, 14500f,
        )
    }

    @Volatile
    private var balance: Float = 0f

    @Volatile
    private var dspParams: DspParamsNative = DspParamsNative()

    @Volatile
    private var dspSession: RustCoreBridge.DspSession? = null

    @Volatile
    private var latestSpectrum: FloatArray = FloatArray(BAR_COUNT)

    private var coeffs = FloatArray(BAR_COUNT)
    private val sampleWindow = FloatArray(WINDOW_SIZE)
    private val hannWindow = FloatArray(WINDOW_SIZE) { i ->
        (0.54 - 0.46 * cos(2.0 * PI * i / (WINDOW_SIZE - 1))).toFloat()
    }
    private var windowPos = 0
    private var sampleRateHz = 44100f
    private var channelCount = 2
    private var pcmScratch = ByteArray(0)

    fun setBalance(value: Float) {
        val clamped = value.coerceIn(-1f, 1f)
        balance = clamped
        val updated = dspParams.copy(balance = clamped)
        dspParams = updated
        dspSession?.updateParams(updated)
    }

    fun updateDspParams(params: DspParamsNative) {
        val clamped = params.copy(
            reverbMix = params.reverbMix.coerceIn(0f, 1f),
            muffleAmount = params.muffleAmount.coerceIn(0f, 1f),
            spatialPanDepth = params.spatialPanDepth.coerceIn(0f, 1f),
            balance = params.balance.coerceIn(-1f, 1f),
        )
        balance = clamped.balance
        dspParams = clamped
        dspSession?.updateParams(clamped)
    }

    fun getSpectrumSnapshot(): FloatArray =
        dspSession?.spectrumSnapshot() ?: latestSpectrum.copyOf()

    fun clearSpectrum() {
        latestSpectrum = FloatArray(BAR_COUNT)
        windowPos = 0
        dspSession?.reset()
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRateHz = inputAudioFormat.sampleRate.toFloat().coerceAtLeast(8000f)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        val existing = dspSession
        if (existing != null) {
            existing.reconfigure(sampleRateHz.toInt(), channelCount)
            existing.updateParams(dspParams)
        } else {
            val created = RustCoreBridge.createDspSession(sampleRateHz.toInt(), channelCount)
            if (created != null) {
                created.updateParams(dspParams)
                dspSession = created
            }
        }
        coeffs = FloatArray(BAR_COUNT) { idx ->
            val omega = (2.0 * PI * FREQ_CENTERS[idx] / sampleRateHz).toFloat()
            (2.0 * cos(omega.toDouble())).toFloat()
        }
        windowPos = 0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.LITTLE_ENDIAN)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val session = dspSession
        if (session != null) {
            val bytes = if (pcmScratch.size == remaining) pcmScratch else ByteArray(remaining).also { pcmScratch = it }
            inputBuffer.get(bytes)
            val processed = session.processPcm16Le(bytes)
            out.put(processed)
            out.flip()
            return
        }

        val bal = balance
        val applyBal = channelCount == 2 && abs(bal) >= 0.01f
        val leftGain = if (bal > 0f) (1f - bal).coerceIn(0f, 1f) else 1f
        val rightGain = if (bal < 0f) (1f + bal).coerceIn(0f, 1f) else 1f

        val frameBytes = channelCount * 2
        val frames = remaining / frameBytes
        var pos = inputBuffer.position()

        for (f in 0 until frames) {
            var monoSum = 0f
            for (ch in 0 until channelCount) {
                val rawSample = inputBuffer.getShort(pos).toInt()
                val outSample = if (applyBal) {
                    val gain = if (ch == 0) leftGain else rightGain
                    (rawSample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                } else {
                    rawSample.toShort()
                }
                out.putShort(outSample)
                monoSum += outSample / 32768f
                pos += 2
            }
            sampleWindow[windowPos++] = monoSum / channelCount
            if (windowPos >= WINDOW_SIZE) {
                computeSpectrumWindow()
                windowPos = 0
            }
        }

        // Copy any trailing partial bytes untouched
        while (pos < inputBuffer.limit()) {
            out.put(inputBuffer.get(pos))
            pos++
        }

        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    private fun computeSpectrumWindow() {
        val next = FloatArray(BAR_COUNT)
        val n = WINDOW_SIZE
        val invN = 1f / n
        for (k in 0 until BAR_COUNT) {
            val coeff = coeffs[k]
            var s0 = 0f
            var s1 = 0f
            var s2 = 0f
            for (i in 0 until n) {
                s0 = sampleWindow[i] * hannWindow[i] + coeff * s1 - s2
                s2 = s1
                s1 = s0
            }
            val power = s1 * s1 + s2 * s2 - coeff * s1 * s2
            val mag = sqrt(power.coerceAtLeast(0f)) * invN
            // Slight perceptual high-frequency tilt compensation so treble bars remain lively
            val tilt = 1f + (k / BAR_COUNT.toFloat()) * 2.8f
            val scaled = (ln(1f + mag * 38f * tilt) / ln(10f)).coerceIn(0f, 1f)
            next[k] = scaled
        }
        latestSpectrum = next
    }

    override fun onFlush() {
        clearSpectrum()
    }

    override fun onReset() {
        clearSpectrum()
    }
}
