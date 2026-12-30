package com.usic.player.data.ytm

import com.usic.player.data.lyrics.LyricsTimingKind
import com.usic.player.data.lyrics.timingKind
import com.usic.player.model.LyricLine
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun parseYtmLyricsDocument_timedLyrics_returnsLineSyncedLines() {
        val json = """
            {"contents":{"x":[
              {"lyricLine":"First line","cueRange":{"startTimeMilliseconds":"1000","endTimeMilliseconds":"3000"}},
              {"lyricLine":"Second line","cueRange":{"startTimeMilliseconds":"4000","endTimeMilliseconds":"6000"}}
            ]}}
        """.trimIndent()
        val document = InnerTubeParser.parseYtmLyricsDocument(json, 10_000L)
        assertNotNull(document)
        assertEquals("YouTube Music", document!!.provider)
        assertEquals(LyricsTimingKind.LINE_SYNCED, document.timingKind())
        assertEquals(listOf("First line", "Second line"), document.lines.map { it.text })
        assertEquals(listOf(1_000L, 4_000L), document.lines.map { it.startMs })
        assertEquals(listOf(3_000L, 6_000L), document.lines.map { it.endMs })
    }

    @Test
    fun parseYtmLyricsDocument_descriptionOnly_returnsUnsyncedLines() {
        val json = """
            {"contents":{"musicDescriptionShelfRenderer":{"description":{"runs":[{"text":"Line one\nLine two"}]}}}}
        """.trimIndent()
        val document = InnerTubeParser.parseYtmLyricsDocument(json, 180_000L)
        assertNotNull(document)
        assertEquals(LyricsTimingKind.UNSYNCED, document!!.timingKind())
        assertEquals(listOf("Line one", "Line two"), document.lines.map { it.text })
    }

    @Test
    fun parseYtmLyricsDocument_zeroTimingsWithoutDescription_returnsNull() {
        val json = """
            {"contents":{"x":[
              {"lyricLine":"Untimed line","cueRange":{"startTimeMilliseconds":"0","endTimeMilliseconds":"0"}}
            ]}}
        """.trimIndent()
        assertNull(InnerTubeParser.parseYtmLyricsDocument(json, 180_000L))
        assertNull(InnerTubeParser.parseYtmLyricsDocument("{}", 180_000L))
    }

    @Test
    fun parseHomeFeed_extractsMetrolistStyleChipCloud() {
        val json = """
            {
              "contents": {
                "sectionListRenderer": {
                  "header": {
                    "chipCloudRenderer": {
                      "chips": [
                        {
                          "chipCloudChipRenderer": {
                            "text": {"runs": [{"text": "Relax"}]},
                            "navigationEndpoint": {
                              "browseEndpoint": {
                                "browseId": "FEmusic_home",
                                "params": "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"
                              }
                            }
                          }
                        },
                        {
                          "chipCloudChipRenderer": {
                            "text": {"simpleText": "Energize"},
                            "navigationEndpoint": {
                              "browseEndpoint": {"params": "CHIP_PARAMS"}
                            }
                          }
                        }
                      ]
                    }
                  },
                  "contents": []
                }
              }
            }
        """.trimIndent()

        val home = InnerTubeParser.parseHomeFeed(json)

        assertEquals(listOf("Relax", "Energize"), home.chips.map { it.title })
        assertEquals("FEmusic_home", home.chips[0].browseId)
        assertEquals("EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D", home.chips[0].params)
        assertEquals("CHIP_PARAMS", home.chips[1].params)
        assertNull(home.chips[1].browseId)
    }
}
