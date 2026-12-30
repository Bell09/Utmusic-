package com.usic.player.data.lyrics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcredLyricsProviderTest {
    @Test
    fun rejectsSingletonWrongArtistButKeepsCollaborationsAndIsrcMatches() {
        val candidate =
            LrcredResult(
                id = "candidate",
                trackName = "Song",
                artistName = "Unrelated Artist",
                albumName = "Album",
                duration = 180.0,
                timingType = "word",
                isrc = "recording",
            )

        fun match(
            item: LrcredResult,
            isrc: String? = null,
        ) = LrcredLyricsProvider.findBestMatch(listOf(item), "Song", "Main Artist", 180, "Album", isrc)

        assertNull(match(candidate))
        assertEquals(candidate, match(candidate, "recording"))
        for (artist in listOf("Guest & Main Artist", "Main Artist feat. Guest", "Guest, Main Artist")) {
            val collaboration = candidate.copy(artistName = artist)
            assertEquals(collaboration, match(collaboration))
        }
    }

    @Test
    fun findBestMatchMatchesExactIsrc() {
        val results =
            listOf(
                LrcredResult(id = "1", isrc = "USUG11901472", trackName = "Cruel Summer (Remix)", duration = 180.0),
                LrcredResult(id = "2", isrc = "USUG12345678", trackName = "Cruel Summer", duration = 178.0),
            )

        val match =
            LrcredLyricsProvider.findBestMatch(
                results = results,
                title = "Cruel Summer",
                artist = "Taylor Swift",
                durationSec = 178,
                album = "Lover",
                isrc = "USUG11901472",
            )

        assertNotNull(match)
        assertEquals("1", match!!.id)
    }

    @Test
    fun findBestMatchScoresByTitleArtistAlbumAndQuality() {
        val results =
            listOf(
                LrcredResult(
                    id = "wrong_artist",
                    trackName = "Cruel Summer",
                    artistName = "Other Artist",
                    albumName = "Cover Album",
                    duration = 178.0,
                    timingType = "word",
                ),
                LrcredResult(
                    id = "line_synced",
                    trackName = "Cruel Summer",
                    artistName = "Taylor Swift",
                    albumName = "Lover",
                    duration = 178.0,
                    timingType = "line",
                ),
                LrcredResult(
                    id = "word_synced",
                    trackName = "Cruel Summer",
                    artistName = "Taylor Swift",
                    albumName = "Lover",
                    duration = 178.0,
                    timingType = "word",
                ),
            )

        val match =
            LrcredLyricsProvider.findBestMatch(
                results = results,
                title = "Cruel Summer",
                artist = "Taylor Swift",
                durationSec = 178,
                album = "Lover",
                isrc = null,
            )

        assertNotNull(match)
        assertEquals("word_synced", match!!.id)
    }

    @Test
    fun findBestMatchPenalizesMismatchedModifiers() {
        val results =
            listOf(
                LrcredResult(
                    id = "remix",
                    trackName = "Cruel Summer (Remix)",
                    artistName = "Taylor Swift",
                    albumName = "Lover",
                    duration = 178.0,
                    timingType = "word",
                ),
                LrcredResult(
                    id = "original",
                    trackName = "Cruel Summer",
                    artistName = "Taylor Swift",
                    albumName = "Lover",
                    duration = 178.0,
                    timingType = "line",
                ),
            )

        val match =
            LrcredLyricsProvider.findBestMatch(
                results = results,
                title = "Cruel Summer",
                artist = "Taylor Swift",
                durationSec = 178,
                album = "Lover",
                isrc = null,
            )

        assertNotNull(match)
        assertEquals("original", match!!.id)
    }

    @Test
    fun cleanBaseTitleStripsFeatAndVideoTags() {
        assertEquals("blinding lights", LrcredLyricsProvider.cleanBaseTitle("Blinding Lights (Official Video)"))
        assertEquals("blinding lights", LrcredLyricsProvider.cleanBaseTitle("Blinding Lights [feat. Rosalía]"))
        assertEquals("stay", LrcredLyricsProvider.cleanBaseTitle("Stay with Justin Bieber"))
        assertEquals("stay", LrcredLyricsProvider.cleanBaseTitle("Stay feat. Justin Bieber"))
    }

    @Test
    fun extractArtistsSplitsMultipleArtists() {
        val artists = LrcredLyricsProvider.extractArtists("Taylor Swift, Bon Iver & Aaron Dessner")
        assertEquals(listOf("taylor swift", "bon iver", "aaron dessner"), artists)
    }

    private val ttml =
        """
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" lrc:timing="Word">
          <head>
            <metadata>
              <sourceMetadata xmlns="http://lrc.red/lyric-ttml-internal">
                <songwriters>
                  <songwriter>Taylor Swift</songwriter>
                  <songwriter>Jack Antonoff</songwriter>
                </songwriters>
              </sourceMetadata>
            </metadata>
          </head>
          <body>
            <div begin="00:01.000" end="00:05.000" lrc:songPart="Chorus">
              <p begin="00:01.000" end="00:04.000">
                <span begin="00:01.000" end="00:02.000">Cruel</span> <span begin="00:02.000" end="00:04.000">summer</span>
              </p>
            </div>
          </body>
        </tt>
        """.trimIndent()

    @Test
    fun successfulFetchConvertsTtmlAndPreservesSourceMetadata() =
        runBlocking {
            val searchJson =
                """
                {
                  "results": [
                    {
                      "id": "1",
                      "track_name": "Cruel Summer",
                      "artist_name": "Taylor Swift",
                      "album_name": "Lover",
                      "duration": 178,
                      "timing_type": "word",
                      "isrc": "USUG11901472",
                      "lyricsUrl": "https://lrc.red/s/1.ttml"
                    }
                  ]
                }
                """.trimIndent()
            val server =
                FakeHttpServer { request, _ ->
                    when (request.url.encodedPath) {
                        "/api/v1" -> FakeHttpResponse(code = 200, body = searchJson)
                        "/s/1.ttml" -> FakeHttpResponse(code = 200, body = ttml)
                        else -> FakeHttpResponse(code = 404)
                    }
                }
            val document =
                LrcredLyricsProvider(server.client()).getLyricsDocument(
                    title = "Cruel Summer",
                    artist = "Taylor Swift",
                    duration = 178_000,
                    album = "Lover",
                )
            assertNotNull(document)
            assertEquals("lrc.red", document!!.provider)
            assertEquals("USUG11901472", document.sourceId)
            assertEquals("Cruel Summer", document.title)
            assertEquals("Taylor Swift", document.artist)
            assertEquals(listOf("Taylor Swift", "Jack Antonoff"), document.songwriters)
            assertEquals(1, document.lines.size)
            assertEquals("Cruel summer", document.lines[0].text)
            assertTrue(document.lines[0].words.isNotEmpty())
            assertEquals(2, server.requests.size)
        }

    @Test
    fun singleAttemptSkipsCleanedTitleFallback() =
        runBlocking {
            val server =
                FakeHttpServer { request, _ ->
                    when (request.url.encodedPath) {
                        "/api/v1" -> {
                            val query = request.url.queryParameter("q").orEmpty()
                            if (query.contains("(Official Video)")) {
                                FakeHttpResponse(code = 200, body = """{"results":[]}""")
                            } else {
                                FakeHttpResponse(
                                    code = 200,
                                    body =
                                        """
                                        {"results":[{
                                          "track_name":"Cruel Summer","artist_name":"Taylor Swift","duration":178,
                                          "timing_type":"line","lyricsUrl":"https://lrc.red/s/2.ttml"
                                        }]}
                                        """.trimIndent(),
                                )
                            }
                        }
                        "/s/2.ttml" -> {
                            FakeHttpResponse(
                                code = 200,
                                body = """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="0.500" end="3.000">Cruel summer</p></div></body></tt>""",
                            )
                        }
                        else -> FakeHttpResponse(code = 404)
                    }
                }
            val provider = LrcredLyricsProvider(server.client())
            assertNull(
                provider.getLyricsDocument(
                    title = "Cruel Summer (Official Video)",
                    artist = "Taylor Swift",
                    duration = 195_000,
                    singleAttempt = true,
                ),
            )
            assertEquals(1, server.requests.size)

            val fallback =
                provider.getLyricsDocument(
                    title = "Cruel Summer (Official Video)",
                    artist = "Taylor Swift",
                    duration = 195_000,
                )
            assertNotNull(fallback)
            assertEquals("Cruel summer", fallback!!.lines.single().text)
            assertEquals(4, server.requests.size)
        }
}
