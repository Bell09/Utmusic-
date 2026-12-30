package com.usic.player.data.lyrics

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LyprioLyricsProviderTest {
    private val keyBytes = ByteArray(32) { it.toByte() }
    private val keyBase64 = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8="
    private val fixedNow = 1_700_000_000L
    private val json = Json { ignoreUnknownKeys = true }

    private fun provider(
        server: FakeHttpServer,
        delays: MutableList<Long> = mutableListOf(),
    ): LyprioLyricsProvider =
        requireNotNull(
            LyprioLyricsProvider.createOrNull(
                baseUrl = "https://lyprio.test",
                signingKeyBase64 = keyBase64,
                client = server.client(),
                nowEpochSeconds = { fixedNow },
                delayMillis = { delays.add(it) },
                nextJitterMs = { 1L },
            ),
        )

    private val readyHeaders = mapOf("X-Lyprio-Protocol" to "2")

    @Test
    fun endpointValidationRequiresHttpsPort443And32ByteKey() {
        assertEquals(
            "https://lyprio.example/api",
            lyprioEndpointOrNull("https://lyprio.example/api/", keyBase64, allowInsecureHttp = false)?.baseUrl,
        )
        assertNull(lyprioEndpointOrNull("http://lyprio.example", keyBase64, allowInsecureHttp = false))
        assertNotNull(lyprioEndpointOrNull("http://lyprio.example:8080", keyBase64, allowInsecureHttp = true))
        assertNull(lyprioEndpointOrNull("https://lyprio.example:8443", keyBase64, allowInsecureHttp = false))
        assertNull(lyprioEndpointOrNull("https://user:pass@lyprio.example", keyBase64, allowInsecureHttp = false))
        assertNull(lyprioEndpointOrNull("not a url", keyBase64, allowInsecureHttp = false))
        assertNull(lyprioEndpointOrNull("https://lyprio.example", "not-base64", allowInsecureHttp = false))
        assertNull(lyprioEndpointOrNull("https://lyprio.example", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHg==", allowInsecureHttp = false))
        assertNull(
            LyprioLyricsProvider.createOrNull(
                baseUrl = "",
                signingKeyBase64 = keyBase64,
            ),
        )
    }

    @Test
    fun requestSignatureMatchesKnownHmacSha256Vector() {
        val signature = lyprioRequestSignature(keyBytes, "1700000000", """{"title":"Song","artist":"Artist"}""")
        assertEquals("d21fe6e4807911c1a7152c85bc4bdb2519635c47d884676388844af43c50604e", signature)
    }

    @Test
    fun v2RequestSignsBodyAndRanksByParsedTimingRatherThanDeclaredSyncType() =
        runBlocking {
            val server =
                FakeHttpServer { _, _ ->
                    FakeHttpResponse(
                        code = 200,
                        headers = readyHeaders,
                        body =
                            """
                            {
                              "status":"ready",
                              "complete":true,
                              "results":[
                                {"subprovider":"A","format":"mlx","syncType":"word","lyrics":"[meta]\nprovider=LYPRIO\n[lyrics]\n[00:01.000]Plain line\n[00:02.000]Another line"},
                                {"subprovider":"B","format":"mlx","syncType":"line","lyrics":"[meta]\nprovider=LYPRIO\n[lyrics]\n[00:01.000~00:02.000]<00:01.000>Hello <00:01.500>world<00:02.000>"}
                              ]
                            }
                            """.trimIndent(),
                    )
                }
            val document =
                provider(server).getLyricsDocument(
                    title = "Song",
                    artist = "Artist",
                    duration = 180_000L,
                    album = "Album",
                    videoId = "dQw4w9WgXcQ",
                )
            assertNotNull(document)
            assertEquals("B", document!!.subprovider)
            assertEquals("Lyprio/B", document.providerLabel())
            assertEquals(LyricsTimingKind.WORD_SYNCED, document.timingKind())

            val request = server.requests.single()
            assertEquals("/v2/lyrics/search", request.url.encodedPath)
            assertEquals("POST", request.method)
            val timestamp = request.header("X-Lyprio-Timestamp")
            assertEquals(fixedNow.toString(), timestamp)
            val bodyText = request.bodyText()
            assertEquals(
                lyprioRequestSignature(keyBytes, timestamp!!, bodyText),
                request.header("X-Lyprio-Signature"),
            )
            assertNull(request.header("X-Lyprio-Romanization"))
            val body = json.parseToJsonElement(bodyText).jsonObject
            assertEquals("Song", body["title"]?.jsonPrimitive?.content)
            assertEquals("Artist", body["artist"]?.jsonPrimitive?.content)
            assertEquals("Album", body["album"]?.jsonPrimitive?.content)
            assertEquals("180", body["duration"]?.jsonPrimitive?.content)
            assertEquals("dQw4w9WgXcQ", body["videoId"]?.jsonPrimitive?.content)
            // `allSources` defaults to false and is omitted by the default Json encoder.
            assertTrue(body["allSources"] == null || body["allSources"]?.jsonPrimitive?.booleanOrNull == false)
        }

    @Test
    fun completeMissRetriesOnceWithAllSources() =
        runBlocking {
            val server =
                FakeHttpServer { request, _ ->
                    val allSources =
                        json.parseToJsonElement(request.bodyText()).jsonObject["allSources"]?.jsonPrimitive?.booleanOrNull == true
                    if (!allSources) {
                        FakeHttpResponse(
                            code = 404,
                            headers = readyHeaders,
                            body = """{"status":"not_found","complete":true,"results":[]}""",
                        )
                    } else {
                        FakeHttpResponse(
                            code = 200,
                            headers = readyHeaders,
                            body =
                                """
                                {
                                  "status":"ready",
                                  "complete":true,
                                  "results":[
                                    {"subprovider":"S","format":"lrc","syncType":"line","lyrics":"[00:01.00]First\n[00:02.00]Second"}
                                  ]
                                }
                                """.trimIndent(),
                        )
                    }
                }
            val document = provider(server).getLyricsDocument("Song", "Artist", 180_000L)
            assertNotNull(document)
            assertEquals("S", document!!.subprovider)
            assertEquals(LyricsTimingKind.LINE_SYNCED, document.timingKind())
            assertEquals(2, server.requests.size)
            val secondBody = json.parseToJsonElement(server.requests[1].bodyText()).jsonObject
            assertEquals(true, secondBody["allSources"]?.jsonPrimitive?.booleanOrNull)
        }

    @Test
    fun completeUnavailableDoesNotTriggerAllSourcesRetry() =
        runBlocking {
            val server =
                FakeHttpServer { _, _ ->
                    FakeHttpResponse(
                        code = 503,
                        headers = readyHeaders,
                        body = """{"status":"unavailable","complete":true,"results":[]}""",
                    )
                }
            assertNull(provider(server).getLyricsDocument("Song", "Artist", 180_000L))
            assertEquals(1, server.requests.size)
        }

    @Test
    fun transientUnavailableUsesRetryDelayAndPolling() =
        runBlocking {
            val delays = mutableListOf<Long>()
            val server =
                FakeHttpServer { _, index ->
                    if (index == 0) {
                        FakeHttpResponse(
                            code = 503,
                            headers = readyHeaders,
                            body = """{"status":"unavailable","complete":false,"retryAfterMs":0,"results":[]}""",
                        )
                    } else {
                        FakeHttpResponse(
                            code = 200,
                            headers = readyHeaders,
                            body =
                                """
                                {
                                  "status":"ready",
                                  "complete":true,
                                  "results":[
                                    {"subprovider":"S","format":"plain","syncType":"none","lyrics":"First line\nSecond line"}
                                  ]
                                }
                                """.trimIndent(),
                        )
                    }
                }
            val document = provider(server, delays).getLyricsDocument("Song", "Artist", 180_000L)
            assertNotNull(document)
            assertEquals(listOf(1L), delays)
            assertEquals(2, server.requests.size)
            assertEquals(LyricsTimingKind.UNSYNCED, document!!.timingKind())
        }

    @Test
    fun methodNotAllowedFallsBackToV1AndRemembersV2Unsupported() =
        runBlocking {
            val server =
                FakeHttpServer { request, _ ->
                    when (request.url.encodedPath) {
                        "/v2/lyrics/search" -> FakeHttpResponse(code = 405, body = "")
                        "/v1/lyrics/search" -> {
                            assertEquals("client", request.header("X-Lyprio-Romanization"))
                            FakeHttpResponse(
                                code = 200,
                                body =
                                    """
                                    {
                                      "results":[
                                        {"subprovider":"S","format":"lrc","syncType":"line","lyrics":"[00:01.00]First\n[00:02.00]Second"}
                                      ]
                                    }
                                    """.trimIndent(),
                            )
                        }
                        else -> FakeHttpResponse(code = 404)
                    }
                }
            val lyricsProvider = provider(server)
            val first = lyricsProvider.getLyricsDocument("Song", "Artist", 180_000L)
            val second = lyricsProvider.getLyricsDocument("Song", "Artist", 180_000L)
            assertNotNull(first)
            assertNotNull(second)
            assertEquals("Lyprio/S", first!!.providerLabel())
            assertEquals(3, server.requests.size)
            assertEquals(1, server.requests.count { it.url.encodedPath == "/v2/lyrics/search" })
            assertEquals(2, server.requests.count { it.url.encodedPath == "/v1/lyrics/search" })
        }

    @Test
    fun removesMatchingIntroHeaderFromMlxResult() =
        runBlocking {
            val server =
                FakeHttpServer { _, _ ->
                    FakeHttpResponse(
                        code = 200,
                        headers = readyHeaders,
                        body =
                            """
                            {
                              "status":"ready",
                              "complete":true,
                              "results":[
                                {"subprovider":"S","format":"mlx","syncType":"line","lyrics":"[meta]\nprovider=LYPRIO\n[lyrics]\n[00:00.00]Song - Artist\n[00:01.00]Actual lyric\n[00:02.00]Another line"}
                              ]
                            }
                            """.trimIndent(),
                    )
                }
            val document = provider(server).getLyricsDocument("Song", "Artist", 180_000L)
            assertNotNull(document)
            assertEquals(listOf("Actual lyric", "Another line"), document!!.lines.map { it.text })
        }

    @Test
    fun rejectsResponseWithoutV2ProtocolMarker() {
        runBlocking {
            val server =
                FakeHttpServer { _, _ ->
                    FakeHttpResponse(
                        code = 200,
                        body =
                            """
                            {
                              "status":"ready",
                              "complete":true,
                              "results":[
                                {"subprovider":"S","format":"plain","syncType":"none","lyrics":"Line"}
                              ]
                            }
                            """.trimIndent(),
                    )
                }
            assertThrows(IllegalStateException::class.java) {
                runBlocking { provider(server).getLyricsDocument("Song", "Artist", 180_000L) }
            }
        }
    }
}
