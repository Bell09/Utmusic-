package com.usic.player

import com.usic.player.data.ytm.InnerTubeParser
import com.usic.player.data.ytm.ResolvedStream
import com.usic.player.data.ytm.StreamResolutionResult
import com.usic.player.data.ytm.StreamUrlCache
import com.usic.player.data.ytm.YouTubeCookieUtils
import com.usic.player.data.ytm.YtmSessionCredentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeMusicCoreTest {

    @Test
    fun parseCookieHeaderAndValidateRequiredCookies() {
        val raw = "SID=abc123; SAPISID=xyz789; PREF=hl=en; __Secure-3PSID=sec123"
        val map = YouTubeCookieUtils.parseCookieHeader(raw)
        assertEquals("abc123", map["SID"])
        assertEquals("xyz789", map["SAPISID"])
        assertTrue(YouTubeCookieUtils.hasRequiredSessionCookies(map))

        val missingSapisid = YouTubeCookieUtils.parseCookieHeader("SID=abc123; PREF=hl=en")
        assertFalse(YouTubeCookieUtils.hasRequiredSessionCookies(missingSapisid))

        val sapisidOnly = YouTubeCookieUtils.parseCookieHeader("SAPISID=xyz789; PREF=hl=en")
        assertTrue(YouTubeCookieUtils.hasRequiredSessionCookies(sapisidOnly))
    }

    @Test
    fun credentialsToStringIsRedacted() {
        val creds = YtmSessionCredentials(
            cookieHeader = "SID=super_secret_sid_value; SAPISID=super_secret_sapisid_value",
            visitorData = "secret_visitor_data",
        )
        val logged = creds.toString()
        assertFalse(logged.contains("super_secret_sid_value"))
        assertFalse(logged.contains("super_secret_sapisid_value"))
        assertFalse(logged.contains("secret_visitor_data"))
    }

    @Test
    fun buildSapisidHashProducesDeterministicSha1Format() {
        val header = YouTubeCookieUtils.buildSapisidHash(
            sapisid = "test_sapisid",
            origin = "https://music.youtube.com",
            timestampSec = 1700000000L,
        )
        assertTrue(header.startsWith("SAPISIDHASH 1700000000_"))
        val digest = header.substringAfter('_')
        assertEquals(40, digest.length)
        assertEquals(header, YouTubeCookieUtils.buildSapisidHash("test_sapisid", "https://music.youtube.com", 1700000000L))
    }

    @Test
    fun sanitizeCookiesBlocksCrlfInjection() {
        val sanitized = YouTubeCookieUtils.sanitizeCookiesForRequest(
            mapOf("SID" to "good", "EVIL" to "bad\r\nX-Injected: yes"),
        )
        assertEquals("SID=good", sanitized)
    }

    @Test
    fun allowlistChecksBlockUntrustedSignInAndStreamUrls() {
        assertTrue(YouTubeCookieUtils.isAllowedSignInUrl("https://accounts.google.com/ServiceLogin?service=youtube"))
        assertTrue(YouTubeCookieUtils.isAllowedSignInUrl("https://music.youtube.com/"))
        assertFalse(YouTubeCookieUtils.isAllowedSignInUrl("http://music.youtube.com/"))
        assertFalse(YouTubeCookieUtils.isAllowedSignInUrl("javascript:alert(1)"))
        assertFalse(YouTubeCookieUtils.isAllowedSignInUrl("intent://music.youtube.com/#Intent;end"))
        assertFalse(YouTubeCookieUtils.isAllowedSignInUrl("https://google.com.evil.example/login"))
        assertFalse(YouTubeCookieUtils.isAllowedSignInUrl("file:///etc/passwd"))

        assertTrue(YouTubeCookieUtils.isValidStreamUrl("https://rr1---sn-abcd.googlevideo.com/videoplayback?expire=1900000000"))
        assertFalse(YouTubeCookieUtils.isValidStreamUrl("http://rr1---sn-abcd.googlevideo.com/videoplayback"))
        assertFalse(YouTubeCookieUtils.isValidStreamUrl("https://evil.example/audio.mp4"))
    }

    @Test
    fun streamCacheRespectsExpiryInvalidationAndLruEviction() {
        val cache = StreamUrlCache(maxEntries = 2, safetyMarginMs = 60_000L)
        val now = 1_700_000_000_000L

        val s1 = ResolvedStream("v1", "https://rr1.googlevideo.com/1", "audio/mp4", 128000, 180000, now + 600_000L, "IOS", "AAC")
        val s2 = ResolvedStream("v2", "https://rr1.googlevideo.com/2", "audio/mp4", 128000, 180000, now + 600_000L, "IOS", "AAC")
        val s3 = ResolvedStream("v3", "https://rr1.googlevideo.com/3", "audio/mp4", 128000, 180000, now + 30_000L, "IOS", "AAC")

        cache.put(s1)
        cache.put(s2)
        assertNotNull(cache.get("v1", now)) // v1 accessed most recently

        cache.put(s3) // should evict v2
        assertNull(cache.get("v2", now))
        assertNull(cache.get("v3", now)) // within 60s expiry safety margin

        cache.invalidate("v1")
        assertNull(cache.get("v1", now))
    }

    @Test
    fun parsePlayerStreamSelectsBestDirectAudioAndRejectsCipherOnly() {
        val okJson = """
            {
              "playabilityStatus": {"status": "OK"},
              "streamingData": {
                "adaptiveFormats": [
                  {"mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 120000, "url": "https://rr1.googlevideo.com/videoplayback?expire=1900000000&id=1"},
                  {"mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 160000, "approxDurationMs": "215000", "url": "https://rr2.googlevideo.com/videoplayback?expire=1900000000&id=2"},
                  {"mimeType": "video/mp4", "bitrate": 2000000, "url": "https://rr3.googlevideo.com/videoplayback?expire=1900000000&id=3"}
                ]
              }
            }
        """.trimIndent()
        val okRes = InnerTubeParser.parsePlayerStream("abc", okJson, "IOS")
        assertTrue(okRes is StreamResolutionResult.Success)
        val stream = (okRes as StreamResolutionResult.Success).stream
        assertEquals("audio/mp4", stream.mimeType)
        assertEquals(215000L, stream.durationMs)
        assertEquals(1900000000000L, stream.expiresAtMs)

        val cipherOnlyJson = """
            {
              "playabilityStatus": {"status": "OK"},
              "streamingData": {
                "adaptiveFormats": [
                  {"mimeType": "audio/mp4", "signatureCipher": "s=abc&url=https://rr1.googlevideo.com/x"}
                ]
              }
            }
        """.trimIndent()
        val cipherRes = InnerTubeParser.parsePlayerStream("def", cipherOnlyJson, "WEB_REMIX")
        assertTrue(cipherRes is StreamResolutionResult.Error)
        assertEquals("CIPHERED_STREAM_ONLY", (cipherRes as StreamResolutionResult.Error).reason)

        val loginJson = """
            {
              "playabilityStatus": {"status": "LOGIN_REQUIRED", "reason": "Sign in to confirm you're not a bot"}
            }
        """.trimIndent()
        val anonLoginRes = InnerTubeParser.parsePlayerStream("ghi", loginJson, "IOS", authenticatedRequest = false)
        assertTrue(anonLoginRes is StreamResolutionResult.Error)
        assertFalse((anonLoginRes as StreamResolutionResult.Error).requiresAuth)

        val authLoginRes = InnerTubeParser.parsePlayerStream("ghi", loginJson, "ANDROID_MUSIC", authenticatedRequest = true)
        assertTrue(authLoginRes is StreamResolutionResult.Error)
        assertTrue((authLoginRes as StreamResolutionResult.Error).requiresAuth)
    }

    @Test
    fun parsePlayerStreamFallsBackToValidatedHlsManifest() {
        val hlsJson = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {"lengthSeconds": "195"},
              "streamingData": {
                "adaptiveFormats": [
                  {"mimeType": "audio/mp4", "signatureCipher": "s=abc&url=https://rr1.googlevideo.com/x"}
                ],
                "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/expire/1900000000/playlist/index.m3u8"
              }
            }
        """.trimIndent()
        val res = InnerTubeParser.parsePlayerStream("vid1", hlsJson, "IOS")
        assertTrue(res is StreamResolutionResult.Success)
        val stream = (res as StreamResolutionResult.Success).stream
        assertEquals(com.usic.player.data.ytm.StreamTransport.HLS, stream.transport)
        assertEquals("application/x-mpegURL", stream.mimeType)
        assertEquals(195_000L, stream.durationMs)
    }

    @Test
    fun parsePlayerStreamPrefersHlsWhenRequested() {
        val mixedJson = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {"lengthSeconds": "204"},
              "streamingData": {
                "adaptiveFormats": [
                  {"mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 160000, "approxDurationMs": "204000", "url": "https://rr2.googlevideo.com/videoplayback?expire=1900000000&id=2"}
                ],
                "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/expire/1900000000/playlist/index.m3u8"
              }
            }
        """.trimIndent()

        val defaultRes = InnerTubeParser.parsePlayerStream("vid2", mixedJson, "IOS", preferHls = false)
        assertTrue(defaultRes is StreamResolutionResult.Success)
        assertEquals(
            com.usic.player.data.ytm.StreamTransport.PROGRESSIVE,
            (defaultRes as StreamResolutionResult.Success).stream.transport,
        )

        val hlsRes = InnerTubeParser.parsePlayerStream("vid2", mixedJson, "IOS", preferHls = true)
        assertTrue(hlsRes is StreamResolutionResult.Success)
        assertEquals(
            com.usic.player.data.ytm.StreamTransport.HLS,
            (hlsRes as StreamResolutionResult.Success).stream.transport,
        )
    }

    @Test
    fun parseAccountMenuExtractsProfile() {
        val raw = """
            {
              "actions": [{
                "openPopupAction": {
                  "popup": {
                    "multiPageMenuRenderer": {
                      "header": {
                        "activeAccountHeaderRenderer": {
                          "accountName": {"runs": [{"text": "Alex Listener"}]},
                          "channelHandle": {"runs": [{"text": "@alexmusic"}]},
                          "email": {"runs": [{"text": "alex@example.com"}]},
                          "accountPhoto": {"thumbnails": [{"url": "//yt3.ggpht.com/photo=w88-h88"}]}
                        }
                      }
                    }
                  }
                }
              }]
            }
        """.trimIndent()
        val profile = InnerTubeParser.parseAccountMenu(raw)
        assertNotNull(profile)
        assertEquals("Alex Listener", profile?.displayName)
        assertEquals("@alexmusic", profile?.handle)
        assertEquals("alex@example.com", profile?.email)
        assertEquals("https://yt3.ggpht.com/photo=w544-h544", profile?.avatarUrl)
    }

    @Test
    fun parseSearchResultsParsesSongAndArtist() {
        val raw = """
            {
              "contents": {
                "items": [
                  {
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": {"videoId": "vid123"},
                      "flexColumns": [
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Midnight City"}]}}},
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Song • M83 • Hurry Up • 4:03"}]}}}
                      ]
                    }
                  },
                  {
                    "musicResponsiveListItemRenderer": {
                      "navigationEndpoint": {
                        "browseEndpoint": {
                          "browseId": "UCartist123",
                          "browseEndpointContextSupportedConfigs": {
                            "browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_ARTIST"}
                          }
                        }
                      },
                      "flexColumns": [
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "M83"}]}}},
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Artist • 1M subscribers"}]}}}
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val parsed = InnerTubeParser.parseSearchResults(raw)
        assertEquals(1, parsed.songs.size)
        assertEquals("vid123", parsed.songs[0].youtubeVideoId)
        assertEquals("Midnight City", parsed.songs[0].title)
        assertEquals("M83", parsed.songs[0].artist)
        assertEquals(1, parsed.artists.size)
        assertEquals("UCartist123", parsed.artists[0].browseId)
    }

    @Test
    fun parseHomeFeedParsesTitledShelvesAndCollections() {
        val raw = """
            {
              "contents": {
                "sections": [
                  {
                    "musicCarouselShelfRenderer": {
                      "header": {
                        "musicCarouselShelfBasicHeaderRenderer": {
                          "strapline": {"runs": [{"text": "START RADIO FROM A SONG"}]},
                          "title": {"runs": [{"text": "Quick picks"}]}
                        }
                      },
                      "contents": [
                        {
                          "musicResponsiveListItemRenderer": {
                            "playlistItemData": {"videoId": "qp1"},
                            "flexColumns": [
                              {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Starboy"}]}}},
                              {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "The Weeknd • Starboy • 3:50"}]}}}
                            ]
                          }
                        }
                      ]
                    }
                  },
                  {
                    "musicCarouselShelfRenderer": {
                      "header": {
                        "musicCarouselShelfBasicHeaderRenderer": {
                          "title": {"runs": [{"text": "Recommended albums"}]}
                        }
                      },
                      "contents": [
                        {
                          "musicTwoRowItemRenderer": {
                            "title": {"runs": [{"text": "After Hours"}]},
                            "subtitle": {"runs": [{"text": "Album • The Weeknd • 2020"}]},
                            "navigationEndpoint": {
                              "browseEndpoint": {
                                "browseId": "MPREb_12345",
                                "browseEndpointContextSupportedConfigs": {
                                  "browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_ALBUM"}
                                }
                              }
                            }
                          }
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val home = InnerTubeParser.parseHomeFeed(raw)
        assertEquals(2, home.shelves.size)
        assertEquals("Quick picks", home.shelves[0].title)
        assertEquals("START RADIO FROM A SONG", home.shelves[0].subtitle)
        assertEquals(1, home.shelves[0].tracks.size)
        assertEquals("qp1", home.shelves[0].tracks[0].youtubeVideoId)
        assertEquals("Recommended albums", home.shelves[1].title)
        assertEquals(1, home.shelves[1].albums.size)
        assertEquals("MPREb_12345", home.shelves[1].albums[0].browseId)
        assertEquals(1, home.quickPicks.size)
    }

    @Test
    fun parseExploreFeedParsesMoodsAndShelves() {
        val raw = """
            {
              "contents": {
                "sections": [
                  {
                    "musicNavigationButtonRenderer": {
                      "buttonText": {"runs": [{"text": "Chill"}]},
                      "solid": {"leftStripeColor": 4281572596},
                      "clickCommand": {
                        "browseEndpoint": {
                          "browseId": "FEmusic_moods_and_genres_category",
                          "params": "ggMPOg1uX1JOQWZFeDByc2Jm"
                        }
                      }
                    }
                  },
                  {
                    "musicCarouselShelfRenderer": {
                      "header": {
                        "musicCarouselShelfBasicHeaderRenderer": {
                          "title": {"runs": [{"text": "Trending"}]}
                        }
                      },
                      "contents": [
                        {
                          "musicTwoRowItemRenderer": {
                            "title": {"runs": [{"text": "Today's Top Hits"}]},
                            "subtitle": {"runs": [{"text": "Playlist • YouTube Music"}]},
                            "navigationEndpoint": {
                              "browseEndpoint": {
                                "browseId": "VLPL123456",
                                "browseEndpointContextSupportedConfigs": {
                                  "browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_PLAYLIST"}
                                }
                              }
                            }
                          }
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val explore = InnerTubeParser.parseExploreFeed(raw)
        assertEquals(1, explore.moodCategories.size)
        assertEquals("Chill", explore.moodCategories[0].label)
        assertEquals("ggMPOg1uX1JOQWZFeDByc2Jm", explore.moodCategories[0].params)
        assertEquals("#339CF4", explore.moodCategories[0].colorHex)
        assertEquals(1, explore.shelves.size)
        assertEquals("Trending", explore.shelves[0].title)
        assertEquals(1, explore.shelves[0].playlists.size)
    }

    @Test
    fun normalizeCountryGlMapsGlobalAndCountryCodes() {
        assertEquals("US", InnerTubeParser.normalizeCountryGl("ZZ"))
        assertEquals("US", InnerTubeParser.normalizeCountryGl(""))
        assertEquals("PH", InnerTubeParser.normalizeCountryGl("ph"))
        assertEquals("JP", InnerTubeParser.normalizeCountryGl("JP"))
        assertEquals("US", InnerTubeParser.normalizeCountryGl("123"))
    }

    @Test
    fun extractRelatedBrowseIdFindsMptrtTabAndHandlesMissing() {
        val watchNextJson = """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "tabbedRenderer": {
                    "watchNextTabbedResultsRenderer": {
                      "tabs": [
                        {"tabRenderer": {"title": "Up next"}},
                        {
                          "tabRenderer": {
                            "title": "Related",
                            "endpoint": {
                              "browseEndpoint": {
                                "browseId": "MPTRt_related_abc123"
                              }
                            }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()
        assertEquals("MPTRt_related_abc123", InnerTubeParser.extractRelatedBrowseId(watchNextJson))
        assertNull(InnerTubeParser.extractRelatedBrowseId("""{"contents":{}}"""))
    }

    @Test
    fun parseChartsShelvesExtractsSongsAndRdclakChartPlaylists() {
        val chartsJson = """
            {
              "contents": {
                "sections": [
                  {
                    "musicCarouselShelfRenderer": {
                      "header": {
                        "musicCarouselShelfBasicHeaderRenderer": {
                          "title": {"runs": [{"text": "Top songs"}]}
                        }
                      },
                      "contents": [
                        {
                          "musicResponsiveListItemRenderer": {
                            "playlistItemData": {"videoId": "chart_song_1"},
                            "flexColumns": [
                              {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "APT."}]}}},
                              {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "ROSÉ & Bruno Mars • 2:50"}]}}}
                            ]
                          }
                        }
                      ]
                    }
                  },
                  {
                    "musicCarouselShelfRenderer": {
                      "header": {
                        "musicCarouselShelfBasicHeaderRenderer": {
                          "title": {"runs": [{"text": "Top charts"}]}
                        }
                      },
                      "contents": [
                        {
                          "musicResponsiveListItemRenderer": {
                            "navigationEndpoint": {
                              "browseEndpoint": {
                                "browseId": "RDCLAK5uy_topSongsGlobal",
                                "browseEndpointContextSupportedConfigs": {
                                  "browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_PLAYLIST"}
                                }
                              }
                            },
                            "flexColumns": [
                              {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Top 100 Songs Global"}]}}},
                              {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Chart • YouTube Music"}]}}}
                            ]
                          }
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val shelves = InnerTubeParser.parseChartsShelves(chartsJson)
        assertEquals(2, shelves.size)
        assertEquals("Top songs", shelves[0].title)
        assertEquals(1, shelves[0].tracks.size)
        assertEquals("chart_song_1", shelves[0].tracks[0].youtubeVideoId)
        assertEquals("Top charts", shelves[1].title)
        assertEquals(1, shelves[1].playlists.size)
        assertEquals("Top 100 Songs Global", shelves[1].playlists[0].name)
        assertTrue(shelves[1].playlists[0].source.contains("RDCLAK5uy_topSongsGlobal"))
    }
}
