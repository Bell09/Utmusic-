package com.usic.player.data.lyrics

import com.metrolist.innertubex.models.YouTubeClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class YouTubeSubtitleLyricsProviderTest {
    private class FakeApi(
        private val playerJson: String = "{}",
        private val captionText: String = "{}",
        private val cues: List<YouTubeTranscriptCue> = emptyList(),
    ) : YouTubeLyricsApi {
        val requestedTextUrls = mutableListOf<String>()

        override suspend fun watchNext(videoId: String): JsonObject = Json.parseToJsonElement("{}").jsonObject

        override suspend fun browse(browseId: String): JsonObject = Json.parseToJsonElement("{}").jsonObject

        override suspend fun browse(client: YouTubeClient, browseId: String): JsonObject = browse(browseId)

        override suspend fun player(videoId: String): JsonObject = Json.parseToJsonElement(playerJson).jsonObject

        override suspend fun transcript(videoId: String): List<YouTubeTranscriptCue> = cues

        override suspend fun getText(url: String): String {
            requestedTextUrls.add(url)
            return captionText
        }
    }

    private fun playerJson(vararg tracks: Triple<String, String, String>): String {
        val tracksJson =
            tracks.joinToString(",") { (language, kind, baseUrl) ->
                val kindField = if (kind.isBlank()) "" else ""","kind":"$kind""""
                """{"languageCode":"$language"$kindField,"baseUrl":"$baseUrl"}"""
            }
        return """{"captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[$tracksJson]}}}"""
    }

    private val wordTimedCaption =
        """
        {
          "events": [
            {
              "tStartMs": 100,
              "dDurationMs": 2000,
              "segs": [
                {"utf8": "Hello ", "tOffsetMs": 0},
                {"utf8": "world", "tOffsetMs": 500}
              ]
            },
            {
              "tStartMs": 2500,
              "dDurationMs": 1000,
              "segs": [{"utf8": "♪"}]
            },
            {
              "tStartMs": 3000,
              "dDurationMs": 1500,
              "segs": [{"utf8": "Next line"}]
            }
          ]
        }
        """.trimIndent()

    @Test
    fun captionTrackProducesWordSyncedDocumentAndNormalizesFmtParam() =
        runBlocking {
            val api =
                FakeApi(
                    playerJson = playerJson(Triple("en", "", "https://caption.test/track?lang=en&fmt=vtt")),
                    captionText = wordTimedCaption,
                )
            val provider = YouTubeSubtitleLyricsProvider(api, preferredLanguage = { "en-US" })
            val document = provider.getLyricsDocument("dQw4w9WgXcQ")
            assertNotNull(document)
            assertEquals("YouTube Subtitle", document!!.provider)
            assertEquals(LyricsTimingKind.WORD_SYNCED, document.timingKind())
            assertEquals(listOf("Hello world", "Next line"), document.lines.map { it.text })

            val first = document.lines[0]
            assertEquals(100L, first.startMs)
            assertEquals(2100L, first.endMs)
            val leadWords = first.words.filterNot { it.isBackground }
            assertEquals(listOf("Hello", "world"), leadWords.map { it.text })
            assertEquals(listOf(true, false), leadWords.map { it.hasTrailingSpace })
            assertEquals(100L to 600L, leadWords[0].startMs to leadWords[0].endMs)
            assertEquals(600L to 2100L, leadWords[1].startMs to leadWords[1].endMs)

            val second = document.lines[1]
            assertEquals(3000L, second.startMs)
            assertEquals(4500L, second.endMs)
            assertTrue(second.words.filterNot { it.isBackground }.all { it.isLineTimed || it.endMs == it.startMs })

            assertEquals(1, api.requestedTextUrls.size)
            assertEquals("https://caption.test/track?lang=en&fmt=json3", api.requestedTextUrls.single())
        }

    @Test
    fun prefersNonAsrCaptionTrackOverMatchingAsrLocale() =
        runBlocking {
            val api =
                FakeApi(
                    playerJson =
                        playerJson(
                            Triple("en", "asr", "https://caption.test/en-asr"),
                            Triple("ja", "", "https://caption.test/ja"),
                        ),
                    captionText = """{"events":[{"tStartMs":1000,"dDurationMs":2000,"segs":[{"utf8":"こんにちは"}]}]}""",
                )
            val provider = YouTubeSubtitleLyricsProvider(api, preferredLanguage = { "en-US" })
            val document = provider.getLyricsDocument("dQw4w9WgXcQ")
            assertNotNull(document)
            assertEquals("こんにちは", document!!.lines.single().text)
            assertTrue(api.requestedTextUrls.single().startsWith("https://caption.test/ja"))
        }

    @Test
    fun fallsBackToTranscriptCuesWhenCaptionsAreUnavailable() =
        runBlocking {
            val api =
                FakeApi(
                    playerJson = "{}",
                    cues =
                        listOf(
                            YouTubeTranscriptCue(text = "First transcript line", startMs = 1_000L, durationMs = 2_000L),
                            YouTubeTranscriptCue(text = "Second transcript line", startMs = 4_000L, durationMs = 1_000L),
                        ),
                )
            val document = YouTubeSubtitleLyricsProvider(api).getLyricsDocument("dQw4w9WgXcQ")
            assertNotNull(document)
            assertEquals("YouTube Subtitle", document!!.provider)
            assertEquals(LyricsTimingKind.LINE_SYNCED, document.timingKind())
            assertEquals(listOf("First transcript line", "Second transcript line"), document.lines.map { it.text })
            assertEquals(listOf(1_000L, 4_000L), document.lines.map { it.startMs })
        }

    @Test
    fun captionCueWithSingleSegmentIsLineSynced() =
        runBlocking {
            val api =
                FakeApi(
                    playerJson = playerJson(Triple("en", "", "https://caption.test/en")),
                    captionText = """{"events":[{"tStartMs":1000,"dDurationMs":2000,"segs":[{"utf8":"Line one"}]}]}""",
                )
            val document = YouTubeSubtitleLyricsProvider(api, preferredLanguage = { "en" }).getLyricsDocument("dQw4w9WgXcQ")
            assertNotNull(document)
            assertEquals(LyricsTimingKind.LINE_SYNCED, document!!.timingKind())
            val line = document.lines.single()
            assertEquals("Line one", line.text)
            assertEquals(1_000L, line.startMs)
            assertEquals(3_000L, line.endMs)
            assertTrue(line.words.all { it.isLineTimed })
        }

    @Test
    fun getLyricsReturnsNullWhenBothCaptionAndTranscriptPathsAreEmpty() =
        runBlocking {
            val api = FakeApi(playerJson = "{}", cues = emptyList())
            assertNull(YouTubeSubtitleLyricsProvider(api).getLyricsDocument("dQw4w9WgXcQ"))
        }

    @Test
    fun cancellationIsNotSwallowed() =
        runBlocking {
            val api =
                object : YouTubeLyricsApi {
                    override suspend fun watchNext(videoId: String): JsonObject = throw CancellationException("cancelled")

                    override suspend fun browse(browseId: String): JsonObject = throw CancellationException("cancelled")

                    override suspend fun player(videoId: String): JsonObject = throw CancellationException("cancelled")

                    override suspend fun transcript(videoId: String): List<YouTubeTranscriptCue> = throw CancellationException("cancelled")

                    override suspend fun getText(url: String): String = throw CancellationException("cancelled")
                }
            try {
                YouTubeSubtitleLyricsProvider(api).getLyricsDocument("dQw4w9WgXcQ")
                fail("Expected CancellationException")
            } catch (_: CancellationException) {
            }
        }
}
