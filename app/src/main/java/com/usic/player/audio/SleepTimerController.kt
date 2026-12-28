package com.usic.player.audio

/**
 * Pure timing helpers for the sleep timer. Kept free of Android types for unit tests.
 */
data class SleepTimerState(
    val endsAtMs: Long? = null,
    val atTrackEnd: Boolean = false,
) {
    val isActive: Boolean get() = atTrackEnd || endsAtMs != null

    fun remainingMs(nowMs: Long): Long =
        endsAtMs?.let { (it - nowMs).coerceAtLeast(0L) } ?: 0L

    fun isExpired(nowMs: Long): Boolean = !atTrackEnd && endsAtMs != null && nowMs >= endsAtMs
}

object SleepTimerController {
    fun forMinutes(minutes: Int, nowMs: Long = System.currentTimeMillis()): SleepTimerState {
        if (minutes <= 0) return SleepTimerState()
        return SleepTimerState(endsAtMs = nowMs + minutes * 60_000L)
    }

    fun atEndOfTrack(): SleepTimerState = SleepTimerState(atTrackEnd = true)

    fun formatRemaining(remainingMs: Long): String {
        val totalSec = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return if (min > 0L) "${min}m ${sec.toString().padStart(2, '0')}s" else "${sec}s"
    }
}
