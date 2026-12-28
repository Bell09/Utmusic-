package com.usic.player.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerControllerTest {

    @Test
    fun forMinutes_returnsValidState() {
        val now = System.currentTimeMillis()
        val state = SleepTimerController.forMinutes(5, now)
        assertEquals(now + 5 * 60_000L, state.endsAtMs)
        assertEquals(false, state.atTrackEnd)
    }

    @Test
    fun forMinutes_zeroOrNegative_returnsInactiveState() {
        val state = SleepTimerController.forMinutes(0, System.currentTimeMillis())
        assertEquals(null, state.endsAtMs)
        assertEquals(false, state.atTrackEnd)
    }

    @Test
    fun atEndOfTrack_returnsValidState() {
        val state = SleepTimerController.atEndOfTrack()
        assertEquals(true, state.atTrackEnd)
        assertEquals(null, state.endsAtMs)
        assertEquals(true, state.isActive)
    }

    @Test
    fun remainingMs_correct() {
        val now = System.currentTimeMillis()
        val state = SleepTimerController.forMinutes(2, now)
        assertEquals(now + (2 * 60_000L) - now, state.remainingMs(now))
        assertEquals(0L, state.remainingMs(now + 5 * 60_000L))
    }

    @Test
    fun formatRemaining_milliseconds() {
        // 123 seconds -> 2m 03s
        assertEquals("2m 03s", SleepTimerController.forMinutes(2, System.currentTimeMillis()).formatRemaining(123_000L))
        // 5 seconds -> 5s
        assertEquals("5s", SleepTimerController.forMinutes(1, System.currentTimeMillis()).formatRemaining(5_000L))
        // 61 seconds -> 1m 01s
        assertEquals("1m 01s", SleepTimerController.forMinutes(1, System.currentTimeMillis()).formatRemaining(61_000L))
    }

    @Test
    fun isExpired_trueWhenExpired() {
        val now = System.currentTimeMillis()
        val state = SleepTimerController.forMinutes(1, now + 70_000L)
        assertEquals(true, state.isExpired(now))
    }

    @Test
    fun isExpired_falseWhenNotExpired() {
        val now = System.currentTimeMillis()
        val state = SleepTimerController.forMinutes(1, now + 30_000L)
        assertEquals(false, state.isExpired(now))
    }

    @Test
    fun isExpired_falseWhenTrackEnd() {
        val state = SleepTimerController.atEndOfTrack()
        assertEquals(false, state.isExpired(System.currentTimeMillis()))
    }

    @Test
    fun isExpired_falseWhenNoDeadline() {
        assertEquals(false, SleepTimerState().isExpired(System.currentTimeMillis()))
    }
}
