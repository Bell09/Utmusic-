package com.usic.player.data.lyrics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsHttpTest {
    @Test
    fun retriesServiceUnavailableOncePerAttemptAndReturnsSuccess() =
        runBlocking {
            val server =
                FakeHttpServer { _, index ->
                    if (index == 0) {
                        FakeHttpResponse(code = 503, headers = mapOf("Retry-After" to "0"))
                    } else {
                        FakeHttpResponse(code = 200, body = "ok")
                    }
                }
            val result = LyricsHttp.get("https://example.test/lyrics", client = server.client())
            assertEquals("ok", result)
            assertEquals(2, server.requests.size)
        }

    @Test
    fun singleAttemptDoesNotRetry503() {
        val server =
            FakeHttpServer { _, _ ->
                FakeHttpResponse(code = 503, headers = mapOf("Retry-After" to "0"))
            }
        val error =
            assertThrows(LyricsHttpStatusException::class.java) {
                runBlocking {
                    LyricsHttp.get("https://example.test/lyrics", singleAttempt = true, client = server.client())
                }
            }
        assertEquals(503, error.statusCode)
        assertEquals(1, server.requests.size)
    }

    @Test
    fun rejectsRetryAfterAboveFiveSecondsWithoutRetrying() {
        val server =
            FakeHttpServer { _, _ ->
                FakeHttpResponse(code = 503, headers = mapOf("Retry-After" to "6"))
            }
        val error =
            assertThrows(LyricsHttpStatusException::class.java) {
                runBlocking {
                    LyricsHttp.get("https://example.test/lyrics", client = server.client())
                }
            }
        assertEquals(503, error.statusCode)
        assertEquals(1, server.requests.size)
    }

    @Test
    fun maps404And204ToNullAndOtherErrorsToStatusException() {
        val notFound =
            FakeHttpServer { _, _ -> FakeHttpResponse(code = 404) }
        assertNull(runBlocking { LyricsHttp.get("https://example.test/lyrics", client = notFound.client()) })

        val noContent =
            FakeHttpServer { _, _ -> FakeHttpResponse(code = 204) }
        assertNull(runBlocking { LyricsHttp.get("https://example.test/lyrics", client = noContent.client()) })

        val failed =
            FakeHttpServer { _, _ -> FakeHttpResponse(code = 500) }
        val error =
            assertThrows(LyricsHttpStatusException::class.java) {
                runBlocking { LyricsHttp.get("https://example.test/lyrics", client = failed.client()) }
            }
        assertEquals(500, error.statusCode)
    }

    @Test
    fun enforcesMaximumResponseSize() {
        val server =
            FakeHttpServer { _, _ -> FakeHttpResponse(code = 200, body = "x".repeat(101)) }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { LyricsHttp.get("https://example.test/lyrics", maxBytes = 100, client = server.client()) }
        }
    }

    @Test
    fun parsesNumericAndHttpDateRetryAfterValues() {
        assertEquals(3_000L, parseRetryAfter("3"))
        assertEquals(0L, parseRetryAfter("-1"))
        assertNull(parseRetryAfter("not a date"))
        assertNull(parseRetryAfter("Wed, 21 Oct 2015 07:28:00 PST"))

        val future = System.currentTimeMillis() + 2_000L
        val formatted = formatRetryAfterGmt(future)
        val parsed = parseRetryAfter(formatted)
        // RFC1123 has one-second resolution.
        assertTrue(parsed in 900L..31_000L)
    }
}
