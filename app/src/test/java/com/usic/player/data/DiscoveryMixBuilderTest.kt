package com.usic.player.data

import com.usic.player.model.MoodId
import com.usic.player.model.PlayHistoryEntry
import com.usic.player.model.StoredState
import com.usic.player.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryMixBuilderTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        videoId: String? = "vid_$id",
        moods: List<MoodId> = listOf(MoodId.AUTOPLAY),
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        moods = moods,
        youtubeVideoId = videoId,
    )

    @Test
    fun buildTimeOfDayMixSelectsExpectedSlotAndRanksMatchingTracksFirst() {
        val morningTrack = track("1", "Morning Sunshine", "Artist A", moods = listOf(MoodId.ENERGIZE))
        val nightTrack = track("2", "Midnight Dream", "Artist B", moods = listOf(MoodId.RELAX))
        val afternoonTrack = track("3", "Midday Groove", "Artist C", moods = listOf(MoodId.FEEL_GOOD))

        val store = StoredState(
            likedTrackIds = listOf("1"),
            likedTracks = listOf(morningTrack),
            playCounts = mapOf("1" to 4),
        )
        val pool = listOf(nightTrack, afternoonTrack, morningTrack)

        val morningMix = DiscoveryMixBuilder.buildTimeOfDayMix(hourOfDay = 8, store = store, candidatePool = pool)
        assertEquals("morning", morningMix.slotKey)
        assertEquals("Morning Boost", morningMix.title)
        assertEquals("1", morningMix.tracks.first().id)

        val afternoonMix = DiscoveryMixBuilder.buildTimeOfDayMix(hourOfDay = 14, store = store, candidatePool = pool)
        assertEquals("afternoon", afternoonMix.slotKey)
        assertEquals("Afternoon Flow", afternoonMix.title)

        val eveningMix = DiscoveryMixBuilder.buildTimeOfDayMix(hourOfDay = 19, store = store, candidatePool = pool)
        assertEquals("evening", eveningMix.slotKey)
        assertEquals("Evening Unwind", eveningMix.title)

        val lateNightMix = DiscoveryMixBuilder.buildTimeOfDayMix(hourOfDay = 23, store = store, candidatePool = pool)
        assertEquals("late_night", lateNightMix.slotKey)
        assertEquals("Late Night Drive", lateNightMix.title)
        assertEquals("2", lateNightMix.tracks.first().id)

        val earlyMorningMix = DiscoveryMixBuilder.buildTimeOfDayMix(hourOfDay = 2, store = store, candidatePool = pool)
        assertEquals("late_night", earlyMorningMix.slotKey)
    }

    @Test
    fun buildSimilarToSeedsPrioritizesDistinctArtistsAndFiltersMissingVideoIds() {
        val current = track("c", "Starboy", "The Weeknd", videoId = "yt_starboy")
        val sameArtist = track("s1", "Blinding Lights", "The Weeknd", videoId = "yt_blinding")
        val localNoVideo = track("loc", "Local Demo", "Local Artist", videoId = null)
        val artistTwo = track("a2", "Midnight City", "M83", videoId = "yt_m83")
        val unknownArtist = track("u1", "Mystery Groove", "YouTube Music", videoId = "yt_mystery")

        val store = StoredState(
            playHistory = listOf(
                PlayHistoryEntry(track = sameArtist, playedAtMs = 1000L),
                PlayHistoryEntry(track = localNoVideo, playedAtMs = 900L),
            ),
            likedTracks = listOf(artistTwo, unknownArtist),
        )

        val seeds = DiscoveryMixBuilder.buildSimilarToSeeds(
            currentTrack = current,
            store = store,
            fallbackTracks = emptyList(),
            maxSeeds = 6,
        )

        assertTrue(seeds.none { it.videoId.isBlank() })
        // Unique artists come first in Pass 1: The Weeknd (current), M83, and YouTube Music fallback before duplicate Weeknd
        assertEquals("yt_starboy", seeds[0].videoId)
        assertEquals("Similar to The Weeknd", seeds[0].label)
        assertEquals("yt_m83", seeds[1].videoId)
        assertEquals("Similar to M83", seeds[1].label)
        val mysterySeed = seeds.first { it.videoId == "yt_mystery" }
        assertEquals("More like Mystery Groove", mysterySeed.label)
        // Duplicate artist appears only in pass 2
        assertEquals("yt_blinding", seeds.last().videoId)
    }
}
