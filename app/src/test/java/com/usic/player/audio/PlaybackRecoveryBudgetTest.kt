package com.usic.player.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackRecoveryBudgetTest {

    @Test
    fun acquire_underLimit_returnsTrue() {
        val budget = PlaybackRecoveryBudget(maxAttempts = 3, windowMs = 10_000L)
        assertEquals(true, budget.acquire())
        assertEquals(true, budget.acquire())
        assertEquals(true, budget.acquire())
        assertEquals(false, budget.acquire()) // 4th should fail
    }

    @Test
    fun acquire_exceedsLimit_returnsFalse() {
        val budget = PlaybackRecoveryBudget(maxAttempts = 2, windowMs = 10_000L)
        budget.acquire()
        budget.acquire()
        assertEquals(false, budget.acquire()) // 3rd immediately fails
    }

    @Test
    fun remaining_underLimit_returnsAvailable() {
        val budget = PlaybackRecoveryBudget(maxAttempts = 3, windowMs = 10_000L)
        assertEquals(3, budget.remaining())
        budget.acquire()
        budget.acquire()
        assertEquals(1, budget.remaining())
    }

    @Test
    fun window_reset_when_old_attempts_expire() {
        val budget = PlaybackRecoveryBudget(maxAttempts = 2, windowMs = 5_000L)
        budget.acquire(System.currentTimeMillis()) // t=0
        assertEquals(1, budget.remaining(System.currentTimeMillis())) // window not open yet
        // Move to t=6000ms: window should have passed the first attempt at t=0? Actually 6000 > 5000 so yes
        assertEquals(2, budget.remaining(System.currentTimeMillis() + 6000L)) // expired, should reset
    }

    @Test
    fun reset_clearsBudget() {
        val budget = PlaybackRecoveryBudget(maxAttempts = 3)
        budget.acquire()
        budget.acquire()
        budget.reset()
        assertEquals(3, budget.remaining())
    }
}
