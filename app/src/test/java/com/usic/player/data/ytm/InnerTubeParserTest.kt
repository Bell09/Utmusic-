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
    fun parseRadioTracks_joinsMultiRunTitleAndArtistAndParsesExplicitBadge() {
        val json = """{
            "playlistPanelRenderer": {
                "contents": [{
                    "playlistPanelVideoRenderer": {
                        "videoId": "vidMulti",
                        "title": {"runs": [{"text": "Get "}, {"text": "Lucky"}]},
                        "longBylineText": {
                            "runs": [
                                {"text": "Daft Punk"},
                                {"text": " & "},
                                {"text": "Pharrell Williams"},
                                {"text": " • "},
                                {"text": "Random Access Memories"},
                                {"text": " • "},
                                {"text": "2013"}
                            ]
                        },
                        "badges": [{
                            "musicInlineBadgeRenderer": {
                                "icon": {"iconType": "MUSIC_EXPLICIT_BADGE"}
                            }
                        }],
                        "lengthText": {"simpleText": "4:08"}
                    }
                }]
            }
        }"""
        val result = InnerTubeParser.parseRadioTracks(json)
        assertEquals(1, result.size)
        assertEquals("Get Lucky", result[0].title)
        assertEquals("Daft Punk & Pharrell Williams", result[0].artist)
        assertEquals(2013, result[0].year)
        assertEquals(true, result[0].isExplicit)
    }

    @Test
    fun extractLyricsBrowseId_findsMplytPastEarlierBrowseEndpoints() {
        val json = """{
            "contents": {
                "other": {
                    "browseEndpoint": {"browseId": "UCnotLyrics"}
                },
                "lyricsRef": {
                    "browseEndpoint": {"browseId": "MPLYtRealLyrics123"}
                }
            }
        }"""
        assertEquals("MPLYtRealLyrics123", InnerTubeParser.extractLyricsBrowseId(json))
    }

    @Test
    fun extractContinuationToken_supportsContinuationItemRenderer() {
        val json = """{
            "contents": [
                {
                    "continuationItemRenderer": {
                        "continuationEndpoint": {
                            "continuationCommand": {
                                "token": "TOKEN_NEW_STYLE_123"
                            }
                        }
                    }
                }
            ]
        }"""
        assertEquals("TOKEN_NEW_STYLE_123", InnerTubeParser.extractContinuationToken(json))
    }

    @Test
    fun parseSearchSuggestions_includesHistoryAndInlineTrackRows() {
        val json = """{
            "contents": [{
                "searchSuggestionsSectionRenderer": {
                    "contents": [
                        {"historySuggestionRenderer": {"suggestion": {"runs": [{"text": "weeknd"}]}}},
                        {"searchSuggestionRenderer": {"suggestion": {"runs": [{"text": "blinding lights"}]}}},
                        {
                            "musicResponsiveListItemRenderer": {
                                "flexColumns": [
                                    {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Starboy"}]}}}
                                ]
                            }
                        }
                    ]
                }
            }]
        }"""
        val result = InnerTubeParser.parseSearchSuggestions(json)
        assertEquals(listOf("weeknd", "blinding lights", "Starboy"), result)
    }

    @Test
    fun parseSearchResults_extractsExplicitYearAndPreservesWideVideoThumb() {
        val json = """{
            "contents": {
                "items": [{
                    "musicResponsiveListItemRenderer": {
                        "navigationEndpoint": {"watchEndpoint": {"videoId": "vidNavOnly"}},
                        "thumbnail": {
                            "thumbnails": [
                                {"url": "https://lh3.googleusercontent.com/abc=w160-h90", "width": 160, "height": 90},
                                {"url": "https://lh3.googleusercontent.com/abc=w320-h180", "width": 320, "height": 180}
                            ]
                        },
                        "badges": [{
                            "musicInlineBadgeRenderer": {
                                "icon": {"iconType": "MUSIC_EXPLICIT_BADGE"}
                            }
                        }],
                        "flexColumns": [
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Sign in to Love"}]}}},
                            {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Video • Artist X • 2024 • 3:21"}]}}}
                        ]
                    }
                }]
            }
        }"""
        val parsed = InnerTubeParser.parseSearchResults(json)
        assertEquals(0, parsed.songs.size)
        assertEquals(1, parsed.videos.size)
        assertEquals(2024, parsed.videos[0].year)
        assertEquals(true, parsed.videos[0].isExplicit)
        assertEquals("https://lh3.googleusercontent.com/abc=w720-h405", parsed.videos[0].artworkUrl)
        // Song title containing "Sign in" must NOT falsely flag global logout
        assertEquals(false, InnerTubeParser.isYouTubeLoggedOut(json))
    }

    @Test
    fun isYouTubeLoggedOut_strictlyChecksMainAppLoggedOutAndGfeedbackOnly() {
        assertEquals(
            true,
            InnerTubeParser.isYouTubeLoggedOut(
                """{"responseContext":{"mainAppWebResponseContext":{"loggedOut":true}}}""",
            ),
        )
        assertEquals(
            true,
            InnerTubeParser.isYouTubeLoggedOut(
                """
                {
                  "responseContext": {
                    "mainAppWebResponseContext": {"loggedOut": false},
                    "serviceTrackingParams": [
                      {"service": "GFEEDBACK", "params": [{"key": "logged_in", "value": "0"}]}
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        // Non-GFEEDBACK serviceTrackingParams logged_in=0, playabilityStatus=LOGIN_REQUIRED,
        // signInEndpoint, and musicSignInPromoRenderer must NOT count as global logout.
        val nonLogoutSignals = """
            {
              "playabilityStatus": {"status": "LOGIN_REQUIRED", "reason": "Sign in to confirm"},
              "responseContext": {
                "mainAppWebResponseContext": {"loggedOut": false},
                "serviceTrackingParams": [
                  {"service": "CSI", "params": [{"key": "logged_in", "value": "0"}]},
                  {"service": "GFEEDBACK", "params": [{"key": "logged_in", "value": "1"}]}
                ]
              },
              "contents": {
                "musicSignInPromoRenderer": {},
                "signInEndpoint": {}
              }
            }
        """.trimIndent()
        assertEquals(false, InnerTubeParser.isYouTubeLoggedOut(nonLogoutSignals))
        assertEquals(false, InnerTubeParser.isYouTubeLoggedOut("{}"))
        assertEquals(false, InnerTubeParser.isYouTubeLoggedOut("<!DOCTYPE html><html>403</html>"))
    }

    @Test
    fun isHtmlErrorResponse_detectsHtmlBlockPagesAndIgnoresJson() {
        assertEquals(true, InnerTubeParser.isHtmlErrorResponse("text/html; charset=utf-8", "Error 403"))
        assertEquals(true, InnerTubeParser.isHtmlErrorResponse(null, "<!DOCTYPE html><html><body>Forbidden</body></html>"))
        assertEquals(false, InnerTubeParser.isHtmlErrorResponse("application/json", """{"error":{"code":403}}"""))
    }
}
