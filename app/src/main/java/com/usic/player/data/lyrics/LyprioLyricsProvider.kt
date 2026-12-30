/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Lyprio lyrics provider adapted to Utmusic's OkHttp transport and parsed model.
 */
package com.usic.player.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

class LyprioLyricsProvider internal constructor(
    private val client: OkHttpClient?,
    private val baseUrl: String,
    private val signingKey: ByteArray,
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1_000L },
    private val delayMillis: suspend (Long) -> Unit = { delay(it) },
    private val nextJitterMs: () -> Long = { Random.nextLong(1, MAX_JITTER_MS + 1) },
    private val isMlxFormat: (String) -> Boolean = MlxParser::isMlxFormat,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var v2UnsupportedUntil: Long? = null
    private val requestsLock = Any()
    private val inFlight = mutableMapOf<String, CompletableDeferred<SearchResult>>()

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
    ): String? = getLyricsDocument(title, artist, duration, album, videoId)?.let(::documentToMlx)

    suspend fun getLyricsDocument(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
    ): ParsedDocument? =
        withTimeout(SEARCH_TIMEOUT_MS) {
            var result = requestLyrics(title, artist, duration, album, videoId, allSources = false)
            if (result.complete && result.lyrics.isEmpty()) {
                result = requestLyrics(title, artist, duration, album, videoId, allSources = true)
            }
            result.lyrics.firstOrNull()
        }

    suspend fun getLyricsResults(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
    ): List<String> = requestLyrics(title, artist, duration, album, videoId, allSources = true).lyrics.map(::documentToMlx)

    private suspend fun requestLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String?,
        videoId: String?,
        allSources: Boolean,
    ): SearchResult {
        val request =
            LyprioLyricsRequest(
                title = title,
                artist = artist,
                album = album?.takeIf { it.isNotBlank() },
                duration = duration?.takeIf { it > 0 }?.div(1_000),
                videoId = videoId?.takeIf { it.isNotBlank() },
                allSources = allSources,
            )
        val body = json.encodeToString(request)
        return withTimeout(SEARCH_TIMEOUT_MS) { coalescedRequest(body, title, artist) }
    }

    private suspend fun coalescedRequest(
        body: String,
        title: String,
        artist: String,
    ): SearchResult {
        while (true) {
            val request = CompletableDeferred<SearchResult>()
            val pending = synchronized(requestsLock) { inFlight.getOrPut(body) { request } }
            if (pending !== request) {
                try {
                    return pending.await()
                } catch (error: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    synchronized(requestsLock) { if (inFlight[body] === pending) inFlight.remove(body) }
                    continue
                }
            }
            try {
                val result =
                    if (isV2Unsupported()) {
                        SearchResult(requestV1(body, title, artist), complete = true)
                    } else {
                        requestV2(body, title, artist)
                    }
                return result.also(request::complete)
            } catch (error: Throwable) {
                request.completeExceptionally(error)
                throw error
            } finally {
                synchronized(requestsLock) { if (inFlight[body] === request) inFlight.remove(body) }
            }
        }
    }

    private fun isV2Unsupported(): Boolean {
        val until = v2UnsupportedUntil ?: return false
        if (nowEpochSeconds() < until) return true
        v2UnsupportedUntil = null
        return false
    }

    private suspend fun requestV2(
        body: String,
        title: String,
        artist: String,
    ): SearchResult {
        val results = linkedMapOf<String, ConvertedLyrics>()
        var previousConversions = emptyMap<LyprioLyricsResult, ParsedDocument?>()

        fun accumulated(complete: Boolean): SearchResult =
            SearchResult(
                results.values.sortedByDescending { it.quality }.map { it.document },
                complete,
            )
        var totalWaitMs = 0L
        var response = sendRequest(V2_SEARCH_PATH, body)
        val pollingStarted = System.nanoTime()
        while (true) {
            val protocol = response.headers[PROTOCOL_HEADER.lowercase()]
            if ((response.status == 404 && protocol == null) || response.status == 405) {
                rememberV2Unsupported()
                return SearchResult(requestV1(body, title, artist), complete = true)
            }
            check(protocol == PROTOCOL_VERSION) { "Lyprio returned an invalid protocol marker" }
            v2UnsupportedUntil = null

            val responseBody = response.body ?: error("Lyprio response is too large")
            val payload = json.decodeFromString<LyprioLyricsResponse>(responseBody)
            val responseStatus = checkNotNull(payload.status) { "Lyprio response has no status" }
            checkNotNull(payload.complete) { "Lyprio response has no completion state" }

            when (response.status) {
                200 -> {
                    check(responseStatus == "ready") { "Lyprio returned an invalid ready response" }
                    check(payload.results.isNotEmpty()) { "Lyprio returned no usable lyrics" }
                    val matching = payload.results.filter { it.namesArtist(artist) }
                    val conversions =
                        matching.distinct().associateWith { result ->
                            if (result in previousConversions) previousConversions[result] else result.toDocument(title, artist)
                        }
                    previousConversions = conversions
                    check(matching.isEmpty() || conversions.values.any { it != null }) { "Lyprio returned no usable lyrics" }
                    for (result in matching) {
                        val document = conversions[result] ?: continue
                        val previous = results[result.subprovider]
                        val quality = document.timingKind().ordinal
                        if (previous == null || quality >= previous.quality) {
                            results[result.subprovider] = ConvertedLyrics(document, quality)
                        }
                    }
                    if (payload.complete) return accumulated(complete = true)
                }

                404 -> {
                    check(responseStatus == "not_found" && payload.complete) { "Lyprio returned an invalid miss response" }
                    check(payload.results.isEmpty()) { "Lyprio returned results with a miss status" }
                    return accumulated(complete = true)
                }

                202, 429, 503 -> {
                    val pending = response.status == 202
                    if (response.status == 503 && payload.complete) {
                        check(responseStatus == "unavailable") { "Lyprio returned an invalid unavailable response" }
                        // Every source failed or was skipped: not a confirmed miss, so skip the all-sources retry.
                        return accumulated(complete = false)
                    }
                    check(
                        if (pending) {
                            responseStatus == "pending" && !payload.complete
                        } else {
                            responseStatus == "unavailable" && !payload.complete
                        },
                    ) { "Lyprio returned an invalid temporary response" }
                }

                else -> {
                    error("Lyprio request failed with $response.status")
                }
            }

            val elapsedMs = (System.nanoTime() - pollingStarted) / 1_000_000L
            val remainingMs = MAX_TOTAL_WAIT_MS - maxOf(totalWaitMs, elapsedMs)
            val waitMs =
                retryDelayMs(
                    payload.retryAfterMs ?: READY_POLL_INTERVAL_MS.takeIf { response.status == 200 },
                    response.headers["retry-after"],
                )
            if (waitMs > remainingMs) break
            response = withTimeoutOrNull(remainingMs) {
                delayMillis(waitMs)
                sendRequest(V2_SEARCH_PATH, body)
            } ?: break
            totalWaitMs += waitMs
        }
        if (results.isEmpty()) {
            if (response.status == 503) throw LyricsHttpStatusException(503)
            error("Lyprio polling budget exhausted after HTTP ${response.status}")
        }
        return accumulated(complete = false)
    }

    private fun retryDelayMs(
        retryAfterMs: Long?,
        retryAfterHeader: String?,
    ): Long {
        val headerDelay =
            retryAfterHeader?.trim()?.let { value ->
                val seconds = value.toLongOrNull()
                when {
                    seconds != null -> {
                        check(seconds >= 0) { "Lyprio returned an invalid Retry-After" }
                        check(seconds <= Long.MAX_VALUE / 1_000) { "Lyprio Retry-After is too large" }
                        seconds * 1_000
                    }

                    value.isNotEmpty() && value.all { it in '0'..'9' } -> {
                        error("Lyprio Retry-After is too large")
                    }

                    else -> {
                        parseRetryAfter(value)
                    }
                }
            }
        val bodyDelay = retryAfterMs?.also { check(it >= 0) { "Lyprio returned an invalid retryAfterMs" } }
        val baseDelay = listOfNotNull(headerDelay, bodyDelay).maxOrNull() ?: error("Lyprio omitted its retry delay")
        val jitter = nextJitterMs()
        check(jitter in 1..MAX_JITTER_MS) { "Lyprio retry jitter is invalid" }
        check(baseDelay <= Long.MAX_VALUE - jitter) { "Lyprio retry delay is too large" }
        return baseDelay + jitter
    }

    private fun rememberV2Unsupported() {
        val now = nowEpochSeconds()
        v2UnsupportedUntil = if (now > Long.MAX_VALUE - UNSUPPORTED_TTL_SECONDS) Long.MAX_VALUE else now + UNSUPPORTED_TTL_SECONDS
    }

    private suspend fun requestV1(
        body: String,
        title: String,
        artist: String,
    ): List<ParsedDocument> {
        val response = sendRequest(V1_SEARCH_PATH, body, useClientRomanization = true)
        val responseBody = response.body ?: error("Lyprio response is too large")
        if (response.status == 404) return emptyList()
        check(response.status == 200) { "Lyprio request failed with ${response.status}" }
        return json
            .decodeFromString<LyprioLyricsResponse>(responseBody)
            .results
            .filter { it.namesArtist(artist) }
            .mapNotNull { result -> result.toDocument(title, artist) }
            .sortedByDescending { it.timingKind().ordinal }
    }

    private suspend fun sendRequest(
        path: String,
        body: String,
        useClientRomanization: Boolean = false,
    ): LyricsHttpResponse {
        val timestamp = nowEpochSeconds().toString()
        val headers = buildMap {
            put("X-Lyprio-Timestamp", timestamp)
            put("X-Lyprio-Signature", lyprioRequestSignature(signingKey, timestamp, body))
            if (useClientRomanization) put(ROMANIZATION_HEADER, CLIENT_ROMANIZATION)
        }
        return withTimeout(REQUEST_TIMEOUT_MS) {
            LyricsHttp.postRaw(
                url = "$baseUrl$path",
                body = body,
                headers = headers,
                maxBytes = MAX_RESPONSE_BYTES,
                client = client ?: com.usic.player.data.AppHttpClient.client,
                followRedirects = false,
            )
        }
    }

    private fun LyprioLyricsResult.namesArtist(artist: String): Boolean {
        if (!format.equals("mlx", ignoreCase = true)) return true
        val resultArtist = LyricsUtils.parseMlxDocument(lyrics)?.song?.artist ?: return true
        return MusicMatching.lyricsArtistsMatch(artist, resultArtist)
    }

    private fun LyprioLyricsResult.toDocument(
        title: String,
        artist: String,
    ): ParsedDocument? {
        val content = lyrics.takeIf { it.isNotBlank() } ?: return null
        val document =
            when (format.lowercase()) {
                "mlx" -> {
                    content.takeIf(isMlxFormat)?.let(::parseMlxDocument)
                }

                "ttml" -> {
                    parseTtmlDocument(content, title, artist, "Lyprio")
                }

                "lrc" -> {
                    if (syncQuality() == 2) {
                        enhancedLrcDocument(content, title, artist, "Lyprio")
                            ?: parseLrcDocument(content, title, artist, "Lyprio")
                    } else {
                        parseLrcDocument(content, title, artist, "Lyprio")
                    }
                }

                "plain" -> {
                    MlxBuilder()
                        .meta("Lyprio")
                        .song(title = title, artist = artist)
                        .apply { content.lineSequence().filter { it.isNotBlank() }.forEach { unsyncedLine(it.trimEnd()) } }
                        .build()
                        .let(::parseMlxDocument)
                }

                else -> {
                    null
                }
            }
        return document
            ?.copy(provider = "Lyprio", subprovider = subprovider.takeIf { it.isNotBlank() })
            ?.let { removeMatchingIntroHeader(it, title, artist) }
    }

    private fun LyprioLyricsResult.syncQuality(): Int =
        when (syncType.lowercase().replace('_', '-')) {
            "word", "words", "word-synced", "word-synchronized" -> 2
            "line", "lines", "line-synced", "line-synchronized" -> 1
            else -> 0
        }

    private data class ConvertedLyrics(
        val document: ParsedDocument,
        val quality: Int,
    )

    private data class SearchResult(
        val lyrics: List<ParsedDocument>,
        val complete: Boolean,
    )

    companion object {
        private const val V2_SEARCH_PATH = "/v2/lyrics/search"
        private const val V1_SEARCH_PATH = "/v1/lyrics/search"
        private const val PROTOCOL_HEADER = "X-Lyprio-Protocol"
        private const val PROTOCOL_VERSION = "2"
        private const val ROMANIZATION_HEADER = "X-Lyprio-Romanization"
        private const val CLIENT_ROMANIZATION = "client"
        private const val REQUEST_TIMEOUT_MS = 25_000L
        internal const val SEARCH_TIMEOUT_MS = 50_000L
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024

        private const val MAX_TOTAL_WAIT_MS = 20_000L
        private const val READY_POLL_INTERVAL_MS = 2_000L
        private const val MAX_JITTER_MS = 1_000L
        private const val UNSUPPORTED_TTL_SECONDS = 600L

        fun createOrNull(
            baseUrl: String,
            signingKeyBase64: String,
            allowInsecureHttp: Boolean = false,
            client: OkHttpClient? = null,
            nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1_000L },
            delayMillis: suspend (Long) -> Unit = { delay(it) },
            nextJitterMs: () -> Long = { Random.nextLong(1, MAX_JITTER_MS + 1) },
        ): LyprioLyricsProvider? {
            val endpoint = lyprioEndpointOrNull(baseUrl, signingKeyBase64, allowInsecureHttp) ?: return null
            return LyprioLyricsProvider(
                client = client,
                baseUrl = endpoint.baseUrl,
                signingKey = endpoint.signingKey,
                nowEpochSeconds = nowEpochSeconds,
                delayMillis = delayMillis,
                nextJitterMs = nextJitterMs,
            )
        }
    }
}

internal data class LyprioEndpoint(
    val baseUrl: String,
    val signingKey: ByteArray,
)

@OptIn(ExperimentalEncodingApi::class)
internal fun lyprioEndpointOrNull(
    baseUrl: String,
    signingKeyBase64: String,
    allowInsecureHttp: Boolean,
): LyprioEndpoint? {
    val normalizedUrl = baseUrl.trim().trimEnd('/')
    val parsed = normalizedUrl.toHttpUrlOrNull() ?: return null
    val validProtocol =
        parsed.scheme == "https" ||
            (allowInsecureHttp && parsed.scheme == "http")
    if (!validProtocol || parsed.host.isBlank() || parsed.username.isNotEmpty() || parsed.password.isNotEmpty() ||
        (parsed.scheme == "https" && parsed.port != 443)
    ) {
        return null
    }
    val key =
        runCatching { Base64.decode(signingKeyBase64.trim()) }
            .getOrNull()
            ?.takeIf { it.size == 32 }
            ?: return null
    return LyprioEndpoint(normalizedUrl, key)
}

internal fun lyprioRequestSignature(
    signingKey: ByteArray,
    timestamp: String,
    body: String,
): String {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(signingKey, "HmacSHA256"))
    return mac
        .doFinal("$timestamp\n$body".toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }
}

@Serializable
private data class LyprioLyricsRequest(
    val title: String,
    val artist: String,
    val album: String? = null,
    val duration: Long? = null,
    val videoId: String? = null,
    val allSources: Boolean = false,
)

@Serializable
private data class LyprioLyricsResponse(
    val results: List<LyprioLyricsResult> = emptyList(),
    val status: String? = null,
    val complete: Boolean? = null,
    val retryAfterMs: Long? = null,
)

@Serializable
private data class LyprioLyricsResult(
    val subprovider: String,
    val format: String,
    val syncType: String,
    val lyrics: String,
)
