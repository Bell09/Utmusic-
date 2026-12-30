package com.usic.player.data.lyrics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.roundToLong

class LrcLibLyricsProviderTest {
    @Test
    fun selectsMatchingRecordingInsteadOfFirstResult() =
        runBlocking {
            val body =
                """
                [
                  {"id":1,"name":"Another track","artistName":"Artist","duration":180,"instrumental":false,"plainLyrics":"Wrong"},
                  {"id":2,"name":"Track","artistName":"Artist","albumName":"Live","duration":260,"instrumental":false,"plainLyrics":"Wrong version"},
                  {"id":3,"name":"Track","artistName":"Artist","albumName":"Album","duration":180,"instrumental":false,"plainLyrics":"Correct"}
                ]
                """.trimIndent()
            val server =
                FakeHttpServer { request, _ ->
                    if (request.url.queryParameter("track_name") == "Missing") {
                        FakeHttpResponse(code = 200, body = "[]")
                    } else {
                        assertEquals("Track", request.url.queryParameter("track_name"))
                        assertEquals("Artist", request.url.queryParameter("artist_name"))
                        assertEquals("Album", request.url.queryParameter("album_name"))
                        assertEquals("180", request.url.queryParameter("duration"))
                        FakeHttpResponse(code = 200, body = body)
                    }
                }
            val provider = LrcLibLyricsProvider(server.client())
            val lyrics = assertNonNull(provider.getLyrics("Track", "Artist", 180_000, "Album"))
            val document = MlxParser.parse(lyrics)
            assertEquals("Correct", document.lines.single().text)
            assertEquals("3", document.meta.sourceId)
            assertNull(provider.getLyrics("Missing", "Artist", 180_000))
        }

    @Test
    fun convertsWordSyncedLyricsfile() =
        runBlocking {
            // Reduced from LRCLIB record 8277104; words carry no end_ms, so ends come from the next word or line.
            val lyricsfile =
                """
                version: '1.0'
                metadata:
                  title: Blinding Lights
                  artist: The Weeknd
                  duration_ms: 200000
                  instrumental: false
                lines:
                - text: I've been tryna call
                  start_ms: 27100
                  end_ms: 28198
                  words:
                  - text: 'I''ve '
                    start_ms: 27139
                  - text: 'been '
                    start_ms: 27528
                  - text: 'tryna '
                    start_ms: 27819
                  - text: call
                    start_ms: 28130
                - text: Line only
                  start_ms: 29000
                  end_ms: 30000
                - text: Hello world
                  start_ms: 31000
                  words:
                  - text: Hello
                    start_ms: 31000
                  - text: ' '
                    start_ms: 31400
                  - text: world
                    start_ms: 31500
                    end_ms: 32000
                """.trimIndent()
            val body =
                """
                [
                  {
                    "id": 8277104,
                    "name": "Blinding Lights",
                    "artistName": "The Weeknd",
                    "duration": 200,
                    "instrumental": false,
                    "hasWordSync": true,
                    "syncedLyrics": "[00:27.14]Legacy line",
                    "lyricsfile": ${kotlinx.serialization.json.JsonPrimitive(lyricsfile)}
                  }
                ]
                """.trimIndent()
            val server = FakeHttpServer { _, _ -> FakeHttpResponse(code = 200, body = body) }
            val lyrics = assertNonNull(LrcLibLyricsProvider(server.client()).getLyrics("Blinding Lights", "The Weeknd", 200_000))
            val document = MlxParser.parse(lyrics)
            assertEquals("8277104", document.meta.sourceId)
            val (wordLine, plainLine, segmentLine) = document.lines
            assertEquals(27_100L, wordLine.time)
            assertEquals(28_198L, wordLine.endTime)
            assertEquals(
                listOf(
                    "I've" to (27_139L to 27_528L),
                    "been" to (27_528L to 27_819L),
                    "tryna" to (27_819L to 28_130L),
                    "call" to (28_130L to 28_198L),
                ),
                wordLine.words.orEmpty().map {
                    it.text to ((it.startTime * 1000).roundToLong() to (it.endTime * 1000).roundToLong())
                },
            )
            assertEquals(listOf(true, true, true, false), wordLine.words.orEmpty().map { it.hasTrailingSpace })
            assertEquals("Line only", plainLine.text)
            assertEquals(29_000L, plainLine.time)
            assertEquals("Hello world", segmentLine.text)
            assertEquals(32_000L, segmentLine.endTime)
            assertEquals(listOf(true, false), segmentLine.words.orEmpty().map { it.hasTrailingSpace })
        }

    @Test
    fun fallsBackWhenWordSyncedLyricsfileIsUnsupported() =
        runBlocking {
            val unsupportedLyricsfile =
                """
                version: '2.0'
                lines:
                - text: Unsupported
                  start_ms: 1000
                """.trimIndent()
            val body =
                """
                [
                  {
                    "id": 43,
                    "name": "Track",
                    "artistName": "Artist",
                    "duration": 180,
                    "instrumental": false,
                    "hasWordSync": true,
                    "lyricsfile": ${kotlinx.serialization.json.JsonPrimitive(unsupportedLyricsfile)}
                  },
                  {
                    "id": 44,
                    "name": "Track",
                    "artistName": "Artist",
                    "duration": 180,
                    "instrumental": false,
                    "plainLyrics": "Fallback plain line"
                  }
                ]
                """.trimIndent()
            val server = FakeHttpServer { _, _ -> FakeHttpResponse(code = 200, body = body) }
            val lyrics = assertNonNull(LrcLibLyricsProvider(server.client()).getLyrics("Track", "Artist", 180_000))
            val document = MlxParser.parse(lyrics)
            assertEquals("44", document.meta.sourceId)
            assertEquals("Fallback plain line", document.lines.single().text)
        }
}
