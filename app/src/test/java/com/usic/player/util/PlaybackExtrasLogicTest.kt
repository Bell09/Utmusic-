package com.usic.player.util

import com.usic.player.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaybackExtrasLogicTest {

    private fun track(id: String, artist: String, album: String = "Album $id") =
        Track(id = id, title = "Song $id", artist = artist, album = album)

    @Test
    fun spreadShuffleKeepsAnchorFirstAndPreservesAllTracks() {
        val tracks = listOf(
            track("a1", "Alpha"),
            track("a2", "Alpha"),
            track("a3", "Alpha"),
            track("b1", "Beta"),
            track("b2", "Beta"),
            track("b3", "Beta"),
        )
        val out = SpreadShuffle.spread(tracks, anchorId = "a2", random = Random(42))
        assertEquals(tracks.size, out.size)
        assertEquals("a2", out.first().id)
        assertEquals(tracks.map { it.id }.toSet(), out.map { it.id }.toSet())
    }

    @Test
    fun spreadShuffleWithoutAnchorIsPermutation() {
        val tracks = listOf(track("1", "A"), track("2", "B"), track("3", "A"))
        val out = SpreadShuffle.spread(tracks, random = Random(7))
        assertEquals(tracks.map { it.id }.toSet(), out.map { it.id }.toSet())
        assertEquals(3, out.size)
    }

    @Test
    fun pauseOnMutePausesOnceAndResumesAfterUnmute() {
        val controller = PauseOnMuteController()
        controller.reset(muted = false)
        var pauses = 0
        var resumes = 0
        val pause: () -> Unit = { pauses++ }
        val resume: () -> Unit = { resumes++ }

        controller.onVolumeChanged(muted = false, enabled = true, playing = true, pause = pause, resume = resume)
        assertEquals(0, pauses)
        assertFalse(controller.isPausedByMute)

        controller.onVolumeChanged(muted = true, enabled = true, playing = true, pause = pause, resume = resume)
        assertEquals(1, pauses)
        assertTrue(controller.isPausedByMute)

        // Still muted while playback is already paused by mute: no duplicate pause.
        controller.onVolumeChanged(muted = true, enabled = true, playing = false, pause = pause, resume = resume)
        assertEquals(1, pauses)

        controller.onVolumeChanged(muted = false, enabled = true, playing = false, pause = pause, resume = resume)
        assertEquals(1, resumes)
        assertFalse(controller.isPausedByMute)

        // Disabled toggle: muting does not pause and unmuting does not resume.
        controller.onVolumeChanged(muted = true, enabled = false, playing = true, pause = pause, resume = resume)
        controller.onVolumeChanged(muted = false, enabled = true, playing = false, pause = pause, resume = resume)
        assertEquals(1, pauses)
        assertEquals(1, resumes)
    }

    @Test
    fun pauseOnMuteDisabledDoesNotPause() {
        val controller = PauseOnMuteController()
        controller.reset(muted = false)
        var pauses = 0
        controller.onVolumeChanged(muted = true, enabled = false, playing = true, pause = { pauses++ }, resume = {})
        assertEquals(0, pauses)
        assertFalse(controller.isPausedByMute)
    }
}
