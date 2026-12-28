package com.usic.player.data.ytm

import com.usic.player.model.LyricLine
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Test

class InnerTubeParserTest {

    @Test
    fun parseDurationMs_twoParts() {
        assertEquals(120_000L, InnerTubeParser.parseDurationMs("2:00"))
        assertEquals(300_000L, InnerTubeParser.parseDurationMs("5:00"))
    }

    @Test
    fun parseDurationMs_threeParts() {
        assertEquals(3661000L, InnerTubeParser.parseDurationMs("1:01:01"))
    }

    @Test
    fun parseDurationMs_empty_returnsZero() {
        assertEquals(0L, InnerTubeParser.parseDurationMs(""))
        assertEquals(0L, InnerTubeParser.parseDurationMs("abc"))
    }

    @Test
    fun parseYtmTimedLyrics_emptyJson_returnsNull() {
        val result = InnerTubeParser.parseYtmTimedLyrics("{}", 180_000L)
        assertEquals(null, result)
    }

    @Test
    fun parseSearchSuggestions_minimal() {
        val json = """{
            "contents": [{
                "searchSuggestionsSectionRenderer": {
                    "contents": [{
                        "searchSuggestionRenderer": {
                            "suggestion": {
                                "runs": [{"text": "query1"}]
                            }
                        }
                    }]
                }
            }]
        }"""
        val result = InnerTubeParser.parseSearchSuggestions(json)
        assertEquals(1, result.size)
        assertEquals("query1", result[0])
    }

    @Test
    fun parseSearchSuggestions_empty_returnsEmptyList() {
        val result = InnerTubeParser.parseSearchSuggestions("")
        assertEquals(0, result.size)
    }

    @Test
    fun parseRadioTracks_noRenderer_returnsEmpty() {
        val result = InnerTubeParser.parseRadioTracks("{}")
        assertEquals(0, result.size)
    }

    @Test
    fun parseRadioTracks_hasTracks_returnsTracks() {
        val json = """{
            "playlistPanelRenderer": {
                "contents": [{
                    "playlistPanelVideoRenderer": {
                        "videoId": "abc123",
                        "title": {"runs": [{"text": "Test Song"}]},
                        "longBylineText": {"runs": [{"text": "Test Artist"}]},
                        "lengthText": {"simpleText": "3:00"},
                        "thumbnail": {"thumbnails": [{"url": "https://i.ytimg.com/vi/abc123/mqdefault.jpg"}]}
                    }
                }]
            }
        }"""
        val result = InnerTubeParser.parseRadioTracks(json)
        assertEquals(1, result.size)
        assertEquals("Test Song", result[0].title)
        assertEquals("Test Artist", result[0].artist)
        assertEquals(180_000L, result[0].durationMs)
    }

    @Test
    fun extractLyricsBrowseId_noLyrics_returnsNull() {
        val result = InnerTubeParser.extractLyricsBrowseId("{\"contents\":{\"singleColumnMusicWatchNextResultsRenderer\":{\"tabbedRenderer\":{\"watchNextTabbedResultsRenderer\":{\"tabs\":[]}}}}}")
        assertEquals(null, result)
    }
}
