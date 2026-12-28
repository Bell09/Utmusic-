package com.usic.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Lightweight PCM-16 volume normalizer and soft limiter. It tracks a slow RMS estimate and
 * applies a smoothed gain toward a target level, then soft-limits peaks above ~-1 dBFS so
 * quieter masters are raised without clipping loud ones. Can be toggled at runtime.
 */
@OptIn(UnstableApi::class)
class NormalizationAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var enabled: Boolean = false
    private var channels = 2
    private var rmsSq = 0.02f
    private var currentGain = 1f

    fun setEnabled(value: Boolean) {
        enabled = value
    }

    fun isEnabled(): Boolean = enabled

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        rmsSq = 0.02f
        currentGain = 1f
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.LITTLE_ENDIAN)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        if (!enabled) {
            val copy = ByteArray(remaining)
            inputBuffer.get(copy)
            out.put(copy)
            inputBuffer.position(inputBuffer.limit())
            out.flip()
            return
        }

        val frameBytes = channels * 2
        val frames = remaining / frameBytes
        var pos = inputBuffer.position()
        val targetSq = TARGET_RMS * TARGET_RMS

        for (f in 0 until frames) {
            for (ch in 0 until channels) {
                val raw = inputBuffer.getShort(pos).toFloat() / 32768f
                pos += 2
                rmsSq = rmsSq * 0.9996f + raw * raw * 0.0004f
                val desired = sqrt(targetSq / rmsSq.coerceAtLeast(0.00001f)).coerceIn(0.45f, 2.4f)
                currentGain += (desired - currentGain) * 0.0015f
                var sample = raw * currentGain
                val mag = abs(sample)
                if (mag > 0.9f) {
                    val limited = 0.9f + 0.1f * tanh((mag - 0.9f) / 0.1f)
                    sample = if (sample < 0f) -limited else limited
                }
                val pcm = (sample * 32768f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                out.putShort(pcm)
            }
        }
        while (pos < inputBuffer.limit()) {
            out.put(inputBuffer.get(pos))
            pos++
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    override fun onFlush() {
        rmsSq = 0.02f
        currentGain = 1f
    }

    override fun onReset() {
        rmsSq = 0.02f
        currentGain = 1f
    }

    private companion object {
        const val TARGET_RMS = 0.16f
    }
}
