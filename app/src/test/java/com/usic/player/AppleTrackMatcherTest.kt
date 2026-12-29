package com.usic.player

import com.usic.player.data.AppleTrackMatcher
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleTrackMatcherTest {

    private fun preview(
        title: String,
        artist: String,
        durationMs: Long = 30_000L,
    ): Track = Track(
        id = "itn-1",
        title = title,
        artist = artist,
        durationMs = durationMs,
        source = TrackSource.YOUTUBE,
    )

    private fun youtube(
        id: String,
        title: String,
        artist: String,
        durationMs: Long = 210_000L,
    ): Track = Track(
        id = "yt-$id",
        title = title,
        artist = artist,
        durationMs = durationMs,
        youtubeVideoId = id,
        source = TrackSource.YOUTUBE,
    )

    @Test
    fun selectsMatchingTitleArtistAndDurationOverFirstResult() {
        val target = preview("Blinding Lights", "The Weeknd", durationMs = 200_040L)
        val wrong = youtube("wrong", "Blinding Lights (Live)", "The Weeknd", durationMs = 397_000L)
        val cover = youtube("cover", "Blinding Lights", "Some Cover Band", durationMs = 200_000L)
        val right = youtube("right", "Blinding Lights", "The Weeknd", durationMs = 201_000L)

        val match = AppleTrackMatcher.selectBest(target, listOf(wrong, cover, right))

        assertNotNull(match)
        assertEquals("right", match!!.track.youtubeVideoId)
        assertTrue(match.score >= AppleTrackMatcher.DEFAULT_ACCEPT_THRESHOLD)
    }

    @Test
    fun penalizesLiveRemixAndCoverVariants() {
        val target = preview("Shape of You", "Ed Sheeran", durationMs = 233_712L)
        val original = youtube("orig", "Shape of You", "Ed Sheeran", durationMs = 233_712L)
        val remix = youtube("remix", "Shape of You (Remix)", "Ed Sheeran", durationMs = 233_712L)
        val live = youtube("live", "Shape of You - Live", "Ed Sheeran", durationMs = 233_712L)

        val originalScore = AppleTrackMatcher.scoreCandidate(target, original)
        val remixScore = AppleTrackMatcher.scoreCandidate(target, remix)
        val liveScore = AppleTrackMatcher.scoreCandidate(target, live)

        assertTrue(originalScore > remixScore)
        assertTrue(originalScore > liveScore)
        assertNull(
            AppleTrackMatcher.selectBest(
                target,
                listOf(remix, live),
                threshold = 0.95,
            ),
        )
    }

    @Test
    fun acceptsRequestedLiveVersionOverStudioVersion() {
        val target = preview("Yellow (Live)", "Coldplay", durationMs = 30_000L)
        val studio = youtube("studio", "Yellow", "Coldplay", durationMs = 266_000L)
        val live = youtube("live", "Yellow (Live)", "Coldplay", durationMs = 275_000L)

        val match = AppleTrackMatcher.selectBest(target, listOf(studio, live))

        assertNotNull(match)
        assertEquals("live", match!!.track.youtubeVideoId)
    }

    @Test
    fun rejectsUnrelatedCandidates() {
        val target = preview("Yesterday", "The Beatles", durationMs = 125_000L)
        val unrelated = youtube("other", "Bohemian Rhapsody", "Queen", durationMs = 355_000L)
        val noVideoId = youtube("x", "Yesterday", "The Beatles", durationMs = 125_000L)
            .copy(youtubeVideoId = null)

        assertNull(AppleTrackMatcher.selectBest(target, listOf(unrelated, noVideoId)))
        assertEquals(0.0, AppleTrackMatcher.scoreCandidate(target, unrelated), 0.0001)
    }

    @Test
    fun scoresDurationProximity() {
        assertEquals(1.0, AppleTrackMatcher.durationSimilarity(200_000L, 201_500L), 0.0001)
        assertEquals(0.85, AppleTrackMatcher.durationSimilarity(200_000L, 204_000L), 0.0001)
        assertEquals(0.55, AppleTrackMatcher.durationSimilarity(200_000L, 210_000L), 0.0001)
        assertEquals(0.25, AppleTrackMatcher.durationSimilarity(200_000L, 220_000L), 0.0001)
        assertEquals(0.0, AppleTrackMatcher.durationSimilarity(200_000L, 300_000L), 0.0001)
    }

    @Test
    fun stripsDecorationsAndNormalizesUnicode() {
        assertEquals(
            "cafe",
            AppleTrackMatcher.normalize("Café!"),
        )
        assertEquals(
            "Song Title",
            AppleTrackMatcher.stripTitleDecorations("Song Title (feat. Someone) [Remastered]"),
        )
        assertTrue("live" in AppleTrackMatcher.variantMarkers("Track - Live"))
        assertTrue("sped up" in AppleTrackMatcher.variantMarkers("Track (Sped Up)"))
    }

    @Test
    fun buildsOrderedDeduplicatedQueryVariants() {
        val variants = AppleTrackMatcher.queryVariants(
            "Song (Remastered)",
            "Artist feat. Guest",
        )

        assertEquals("Song (Remastered) Artist feat. Guest", variants.first())
        assertTrue("Song Artist feat. Guest" in variants)
        assertTrue("Song Artist" in variants)
        assertEquals("Song", variants.last())
        assertEquals(variants.distinctBy { it.lowercase() }, variants)
        assertFalse(variants.any { it.isBlank() })
    }
}
