package com.usic.player.audio

/**
 * Rolling-window budget for automatic stream refreshes. Bounds retry storms caused by
 * repeatedly failing signed URLs while still allowing several recoveries per session.
 */
class PlaybackRecoveryBudget(
    private val maxAttempts: Int = 5,
    private val windowMs: Long = 10 * 60_000L,
) {
    private val attempts = ArrayDeque<Long>()

    @Synchronized
    fun acquire(nowMs: Long = System.currentTimeMillis()): Boolean {
        while (attempts.isNotEmpty() && nowMs - attempts.first() > windowMs) {
            attempts.removeFirst()
        }
        if (attempts.size >= maxAttempts) return false
        attempts.addLast(nowMs)
        return true
    }

    @Synchronized
    fun remaining(nowMs: Long = System.currentTimeMillis()): Int {
        while (attempts.isNotEmpty() && nowMs - attempts.first() > windowMs) {
            attempts.removeFirst()
        }
        return (maxAttempts - attempts.size).coerceAtLeast(0)
    }

    @Synchronized
    fun reset() {
        attempts.clear()
    }
}
