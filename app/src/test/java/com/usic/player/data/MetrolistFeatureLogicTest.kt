package com.usic.player.data

import com.usic.player.model.AppSettingsState
import com.usic.player.model.PlayHistoryEntry
import com.usic.player.model.StoredState
import com.usic.player.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetrolistFeatureLogicTest {

    private fun track(
        id: String,
        title: String = "Song $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        durationMs: Long = 180_000L,
        explicit: Boolean = false,
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        isExplicit = explicit,
        youtubeVideoId = if (id.startsWith("yt")) id.drop(2).padEnd(11, 'x').take(11) else null,
    )

    @Test
    fun contentFilterBlocksIdsArtistsExplicitAndShortTracks() {
        val tracks = listOf(
            track("a", "Clean", "Alpha"),
            track("b", "Blocked", "Beta"),
            track("c", "Censored", "Blocked Artist"),
            track("d", "Song (Explicit Version)", "Delta"),
            track("e", "Short Interlude", "Epsilon", durationMs = 20_000L),
            track("f", "Normal", "Zeta", durationMs = 90_000L),
        )
        val store = StoredState(
            settings = AppSettingsState(
                contentFilterExplicit = true,
                contentFilterShort = true,
                contentFilterMinDurationSec = 45,
            ),
            blockedTrackIds = listOf("b"),
            blockedArtists = listOf("blocked artist"),
        )
        val filtered = ContentFilter.apply(tracks, store).map { it.id }
        assertEquals(listOf("a", "f"), filtered)
        assertTrue(ContentFilter.isExplicit(track("z", "Track [Explicit]", "Z")))
        assertFalse(ContentFilter.isExplicit(track("z", "Explicitly clean", "Z")))
    }

    @Test
    fun smartPlaylistsDeriveFromLikesHistoryPlaysAndLocal() {
        val tracks = listOf(track("a"), track("b"), track("c"))
        val store = StoredState(
            likedTrackIds = listOf("b", "a"),
            playCounts = mapOf("c" to 5, "a" to 2),
            playHistory = listOf(PlayHistoryEntry(track("c")), PlayHistoryEntry(track("a"))),
            localTracks = listOf(track("b")),
        )
        val smart = SmartPlaylists.build(tracks, store)
        val byId = smart.associateBy { it.id }
        assertEquals(listOf("b", "a"), byId.getValue("smart-liked").tracks.map { it.id })
        assertEquals(listOf("c", "a"), byId.getValue("smart-most-played").tracks.map { it.id })
        assertEquals(listOf("c", "a"), byId.getValue("smart-recent").tracks.map { it.id })
        assertEquals(listOf("b"), byId.getValue("smart-local").tracks.map { it.id })
        assertTrue(smart.all { it.source == "smart" })
    }

    @Test
    fun listeningStatsAggregatesTotalsTopListsAndRecent() {
        val a = track("a", "Alpha", "Artist One", album = "First", durationMs = 60_000L)
        val b = track("b", "Beta", "Artist Two", album = "Second", durationMs = 120_000L)
        val c = track("c", "Gamma", "Artist One", album = "First", durationMs = 30_000L)
        val store = StoredState(
            likedTrackIds = listOf("a"),
            playlists = emptyList(),
            localTracks = listOf(c),
            playCounts = mapOf("a" to 3, "b" to 1),
            playHistory = listOf(PlayHistoryEntry(b), PlayHistoryEntry(a)),
        )
        val stats = ListeningStatsCalculator.compute(listOf(a, b, c), store)
        assertEquals(3, stats.totalTracks)
        assertEquals(2, stats.totalArtists)
        assertEquals(2, stats.totalAlbums)
        assertEquals(1, stats.likedCount)
        assertEquals(1, stats.localCount)
        assertEquals(4L, stats.totalPlays)
        assertEquals(3 * 60_000L + 120_000L, stats.totalListeningMs)
        assertEquals("a", stats.topTracks.first().track.id)
        assertEquals(3, stats.topTracks.first().plays)
        assertEquals("Artist One", stats.topArtists.first().artist)
        assertEquals(3, stats.topArtists.first().plays)
        assertEquals(listOf("b", "a"), stats.recentTracks.map { it.id })
    }

    @Test
    fun updateCheckerComparesVersionNumbers() {
        assertTrue(UpdateChecker.compareVersions("1.2.0", "1.1.9") > 0)
        assertTrue(UpdateChecker.compareVersions("v2.0", "1.9.9") > 0)
        assertTrue(UpdateChecker.compareVersions("1.0.0", "1.0") == 0)
        assertTrue(UpdateChecker.compareVersions("1.0.1", "1.0.2") < 0)
        assertTrue(UpdateChecker.compareVersions("2.0.0-beta", "2.0.0") == 0)
    }

    @Test
    fun sponsorBlockParsesFiltersMergesAndFindsSkipTarget() {
        val body = """
            [
              {"category":"sponsor","actionType":"skip","segment":[10.0,20.0]},
              {"category":"sponsor","actionType":"skip","segment":[19.0,25.5]},
              {"category":"music_offtopic","actionType":"skip","segment":[30.0,40.0]},
              {"category":"selfpromo","actionType":"mute","segment":[50.0,60.0]}
            ]
        """.trimIndent()
        val segments = SponsorBlock.parseSegments(body, listOf("sponsor", "selfpromo", "interaction"))
        assertEquals(1, segments.size)
        assertEquals("sponsor", segments[0].category)
        assertEquals(10_000L, segments[0].startMs)
        assertEquals(25_500L, segments[0].endMs)
        assertNotNull(SponsorBlock.skipTarget(segments, 12_000L, 180_000L))
        assertNull(SponsorBlock.skipTarget(segments, 26_000L, 180_000L))
        // Segment end beyond the track duration is ignored.
        assertNull(SponsorBlock.skipTarget(segments, 12_000L, 12_000L))
    }

    @Test
    fun playlistImporterParsesM3uAndPlainText() {
        val m3u = """
            #EXTM3U
            #PLAYLIST:Road Trip
            #EXTINF:210,Artist One - Song One
            https://www.youtube.com/watch?v=dQw4w9WgXcQ
            #EXTINF:180,Unsplit Song
            Song Two
        """.trimIndent()
        val parsed = PlaylistImporter.parse(m3u)
        assertEquals("Road Trip", parsed.name)
        assertEquals(2, parsed.entries.size)
        assertEquals("Artist One", parsed.entries[0].artist)
        assertEquals("Song One", parsed.entries[0].title)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", parsed.entries[0].url)
        assertEquals(210_000L, parsed.entries[0].durationMs)
        assertEquals("Unsplit Song", parsed.entries[1].title)

        val plain = "Artist A - Track A\nArtist B - Track B\n"
        val plainParsed = PlaylistImporter.parse(plain)
        assertEquals(2, plainParsed.entries.size)
        assertEquals("Artist B", plainParsed.entries[1].artist)
        assertEquals("Track B", plainParsed.entries[1].title)
    }

    @Test
    fun linkResolverExtractsYouTubeAndSearchQueries() {
        assertEquals(
            "dQw4w9WgXcQ",
            MusicLinkResolver.youtubeVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RDAMVM"),
        )
        assertEquals(
            "dQw4w9WgXcQ",
            MusicLinkResolver.youtubeVideoId("check this https://youtu.be/dQw4w9WgXcQ?si=abc"),
        )
        assertEquals(
            "PL1234567890abc",
            MusicLinkResolver.youtubePlaylistId("https://www.youtube.com/playlist?list=PL1234567890abc"),
        )
        assertNull(MusicLinkResolver.youtubePlaylistId("https://www.youtube.com/playlist?list=WL"))
        assertEquals("coldplay", MusicLinkResolver.searchQueryFrom("https://music.youtube.com/search?q=coldplay"))
        assertEquals("song name", MusicLinkResolver.searchQueryFrom("https://music.apple.com/us/album/song-name"))
        assertTrue(MusicLinkResolver.isSupportedLink("https://open.spotify.com/track/abc"))
        assertFalse(MusicLinkResolver.isSupportedLink("https://example.com/track/abc"))
    }

    @Test
    fun lyricsTranslationLanguageCycle() {
        assertEquals("Off", LyricsTranslation.languageLabel(""))
        assertEquals("English", LyricsTranslation.languageLabel("en"))
        assertEquals("en", LyricsTranslation.nextLanguage(""))
        assertEquals("es", LyricsTranslation.nextLanguage("en"))
        assertEquals("", LyricsTranslation.nextLanguage(LyricsTranslation.LANGUAGES.last().code))
    }
}
