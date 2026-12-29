package com.usic.player.audio

import com.usic.player.model.CrossfadeCurve
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure gain-curve calculations for overlapping dual-deck audio crossfades.
 */
object CrossfadeMath {
    /**
     * Computes `(outgoingGain, incomingGain)` in `0f..1f` for normalized [progress] in `0f..1f`.
     */
    fun computeGains(progress: Float, curve: CrossfadeCurve): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f)
        return when (curve) {
            CrossfadeCurve.EQUAL_POWER -> {
                val angle = p * (PI / 2.0)
                val outGain = cos(angle).toFloat().coerceIn(0f, 1f)
                val inGain = sin(angle).toFloat().coerceIn(0f, 1f)
                outGain to inGain
            }
            CrossfadeCurve.SMOOTH -> {
                val s = p * p * (3f - 2f * p)
                (1f - s).coerceIn(0f, 1f) to s.coerceIn(0f, 1f)
            }
            CrossfadeCurve.LINEAR -> {
                (1f - p).coerceIn(0f, 1f) to p.coerceIn(0f, 1f)
            }
        }
    }

    /** Formats a millisecond crossfade duration for compact UI labels (e.g. "Off", "4s", "5.5s"). */
    fun formatDuration(ms: Int): String {
        if (ms <= 0) return "Off"
        val sec = ms / 1000f
        return if (ms % 1000 == 0) "${ms / 1000}s" else String.format("%.1fs", sec)
    }
}
