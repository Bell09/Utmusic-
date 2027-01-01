package com.usic.player.data.ytm

import android.content.Context
import android.util.Log
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.TranscriptCue
import com.metrolist.innertubex.bodyAsJsonObjectLimited
import com.metrolist.innertubex.fetchCaptionText
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.transcriptCues
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.extraction.strategy.ClientFailureKind
import com.metrolist.innertubex.extraction.strategy.ClientHealthContent
import com.metrolist.innertubex.extraction.strategy.ClientHealthMonitor
import com.metrolist.innertubex.extraction.strategy.ClientHealthScope
import com.metrolist.innertubex.extraction.strategy.ContentAwareFallbackStrategy
import com.metrolist.innertubex.extraction.strategy.PlaybackClientCatalog
import com.metrolist.innertubex.sabr.ExperimentalSabrApi
import com.metrolist.innertubex.sabr.SabrAudioStream
import com.metrolist.innertubex.sabr.SabrProtocolException
import com.metrolist.innertubex.sabr.requireAllowedSabrUrl
import com.usic.player.data.OfflineMode
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.ConnectionPool
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Resolves playable audio through InnerTubeX (client fallback, player cipher handling,
 * SABR/HLS/progressive extraction, and WebView-minted PO tokens).
 */
class InnerTubeXStreams(
    context: Context,
    private val credentialsProvider: () -> YtmSessionCredentials?,
) {
    private val appContext = context.applicationContext

    private val innerTubeLogger = InnerTubeLogger { event ->
        if (event.level == InnerTubeLogLevel.WARN || event.level == InnerTubeLogLevel.ERROR) {
            val safeMessage = redactUrlsAndSecrets(event.message)
            val tag = "InnerTubeX:${event.tag.take(20)}"
            if (event.level == InnerTubeLogLevel.ERROR) {
                Log.e(tag, safeMessage)
            } else {
                Log.w(tag, safeMessage)
            }
        }
    }

    // Shared by every SABR playback session; never create an HTTP client per stream open.
    // ContentNegotiation & ContentEncoding must be installed here because InnerTube's
    // authenticatedPostClient derives directly from this HttpClient via .config { ... }.
    internal val httpClient = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            config {
                retryOnConnectionFailure(true)
                connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
                addInterceptor { chain ->
                    if (OfflineMode.enabled) throw IOException("Offline mode is enabled")
                    chain.proceed(chain.request())
                }
            }
        }
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
        install(ContentEncoding) {
            gzip()
            deflate()
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 60_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
        }
    }
    private val tokenProvider = WebViewPoTokenProvider(appContext)
    private val innerTube = InnerTube(
        httpClient = httpClient,
        logger = innerTubeLogger,
    )
    private val configStore = RemotePlayerConfigStore(
        httpClient = httpClient,
        repository = PlayerConfigRepository.disabled(),
    )
    private val cipher = YouTubeCipherService(httpClient, configStore)
    private val healthMonitor = AdaptiveClientHealthMonitor()
    private val fallbackStrategy = ContentAwareFallbackStrategy(
        healthMonitor = healthMonitor,
        catalog = PlaybackClientCatalog,
    )
    private val extractor = InnerTubeExtractor(
        YtConfigParserImpl(
            httpClient = httpClient,
            innerTube = innerTube,
            remotePlayerConfigStore = configStore,
            logger = innerTubeLogger,
            cipherService = cipher,
        ),
        cipher,
        innerTube,
        fallbackStrategy,
        tokenProvider,
        healthMonitor,
        innerTubeLogger,
    )

    private var appliedSession: SanitizedSession? = null
    private var sessionInitialized = false

    /**
     * Only touch the InnerTube session when the sanitized credential fingerprint changes:
     * updating session fields bumps its generation and cancels in-flight requests.
     */
    @Synchronized
    private fun syncSession() {
        val safe = YouTubeCookieUtils.sanitizeSessionCredentials(credentialsProvider())
        PlaybackSessionFingerprint.update(safe)
        if (sessionInitialized && safe == appliedSession) return
        innerTube.cookie = safe?.cookieHeader
        innerTube.visitorData = safe?.visitorData
        innerTube.dataSyncId = safe?.dataSyncId
        appliedSession = safe
        sessionInitialized = true
    }

    // ---------- Lyrics bridge (captions / transcripts / official lyrics) ----------

    private fun JsonObject.hasCaptionTracks(): Boolean =
        ((this["captions"] as? JsonObject)?.get("playerCaptionsTracklistRenderer") as? JsonObject)
            ?.get("captionTracks")
            ?.let { it as? JsonArray }
            ?.isNotEmpty() == true

    suspend fun lyricsWatchNextJson(videoId: String): JsonObject =
        withContext(Dispatchers.IO) {
            syncSession()
            innerTube.next(YouTubeClient.WEB_REMIX, videoId = videoId).bodyAsJsonObjectLimited(MAX_LYRICS_JSON_BYTES)
        }

    suspend fun lyricsBrowseJson(
        client: YouTubeClient,
        browseId: String,
    ): JsonObject =
        withContext(Dispatchers.IO) {
            syncSession()
            innerTube.browse(client, browseId = browseId).bodyAsJsonObjectLimited(MAX_LYRICS_JSON_BYTES)
        }

    suspend fun lyricsBrowseJson(browseId: String): JsonObject =
        lyricsBrowseJson(YouTubeClient.WEB_REMIX, browseId)

    suspend fun lyricsPlayerJson(videoId: String): JsonObject =
        withContext(Dispatchers.IO) {
            syncSession()
            val web = innerTube.player(YouTubeClient.WEB, videoId).bodyAsJsonObjectLimited(MAX_LYRICS_JSON_BYTES)
            if (web.hasCaptionTracks()) return@withContext web
            // Signed out, WEB can answer UNPLAYABLE without captions; IOS still lists caption tracks.
            val ios = innerTube.player(YouTubeClient.IOS, videoId).bodyAsJsonObjectLimited(MAX_LYRICS_JSON_BYTES)
            if (ios.hasCaptionTracks()) ios else web
        }

    suspend fun lyricsTranscriptCues(videoId: String): List<TranscriptCue> =
        withContext(Dispatchers.IO) {
            syncSession()
            innerTube.transcriptCues(YouTubeClient.WEB, videoId)
        }

    suspend fun lyricsCaptionText(url: String): String =
        withContext(Dispatchers.IO) {
            syncSession()
            innerTube.fetchCaptionText(url)
        }

    suspend fun invalidatePoTokenAttestation() {
        tokenProvider.invalidateAttestation()
    }

    suspend fun close() {
        runCatching { tokenProvider.close() }
        runCatching { httpClient.close() }
    }

    private fun currentHealthScope(): ClientHealthScope =
        ClientHealthScope(
            content = ClientHealthContent.NORMAL,
            authenticated = !appliedSession?.cookieHeader.isNullOrBlank(),
            wantVideo = false,
        )

    fun recordStreamFailure(
        profileId: String?,
        clientUsed: String?,
        isForbidden: Boolean,
    ) {
        val scope = currentHealthScope()
        val kind = if (isForbidden) ClientFailureKind.MEDIA_FORBIDDEN else ClientFailureKind.MEDIA_FAILURE
        val targets = buildSet {
            profileId?.takeIf { it.isNotBlank() }?.let {
                add(it)
                add(it.substringBefore("__"))
            }
            clientUsed?.takeIf { it.isNotBlank() }?.let(::add)
        }
        if (targets.isEmpty()) return
        targets.forEach { target ->
            runCatching { healthMonitor.recordFailure(target, kind, scope) }
        }
        Log.w(TAG, "Recorded client failure kind=$kind targets=$targets")
    }

    fun recordStreamSuccess(
        profileId: String?,
        clientUsed: String?,
    ) {
        val scope = currentHealthScope()
        val targets = buildSet {
            profileId?.takeIf { it.isNotBlank() }?.let {
                add(it)
                add(it.substringBefore("__"))
            }
            clientUsed?.takeIf { it.isNotBlank() }?.let(::add)
        }
        targets.forEach { target ->
            runCatching { healthMonitor.recordSuccess(target, scope) }
        }
    }

    @OptIn(ExperimentalSabrApi::class)
    suspend fun resolve(
        videoId: String,
        audioQuality: AudioQuality = AudioQuality.HIGH,
        excludeProfiles: Set<String> = emptySet(),
    ): StreamResolutionResult = withContext(Dispatchers.IO) {
        if (OfflineMode.enabled) {
            return@withContext failure("OFFLINE", "Offline mode is enabled.", retryable = false)
        }
        try {
            syncSession()
            val normalizedExcluded = excludeProfiles
                .flatMap { listOf(it, it.substringBefore("__")) }
                .filter { it.isNotBlank() }
                .toSet()
            val stream = extractWithResilientFallback(
                videoId = videoId,
                audioQuality = audioQuality,
                excludeProfiles = normalizedExcluded,
            ) ?: return@withContext failure("NO_PLAYABLE_STREAM", "No playable audio for this track.")

            val transport = transportFor(stream)
            val bitrate = stream.bitrate ?: DEFAULT_BITRATE_BPS
            val sabrHandle =
                if (transport == StreamTransport.SABR) {
                    buildSabrHandle(stream)
                        ?: return@withContext failure(
                            "UNSAFE_STREAM_URL",
                            "YouTube didn't return a playable stream for this song.",
                            retryable = false,
                        )
                } else {
                    null
                }

            val audioUrl =
                if (transport == StreamTransport.SABR) {
                    "sabr://$videoId"
                } else {
                    stream.audioUrl.takeIf { YouTubeCookieUtils.isValidStreamUrl(it) }
                        ?: return@withContext failure(
                            "UNSAFE_STREAM_URL",
                            "YouTube didn't return a playable stream for this song.",
                            retryable = false,
                        )
                }

            val bounded = transport == StreamTransport.BOUNDED_RANGE
            val durationMs =
                stream.mediaMetadata?.durationSeconds?.takeIf { it > 0L }?.times(1_000L)
                    ?: stream.sabrBootstrap?.durationMs?.takeIf { it > 0L }
                    ?: 0L
            val mimeType = stream.mimeType?.substringBefore(';')?.trim().orEmpty().ifBlank {
                if (transport == StreamTransport.HLS) "application/x-mpegURL" else "audio/mp4"
            }
            StreamResolutionResult.Success(
                ResolvedStream(
                    videoId = videoId,
                    audioUrl = audioUrl,
                    mimeType = mimeType,
                    bitrateBps = bitrate,
                    durationMs = durationMs,
                    expiresAtMs = stream.expiresAt?.toEpochMilliseconds() ?: 0L,
                    clientUsed = stream.clientName,
                    qualityLabel = qualityLabel(transport, bitrate),
                    requestHeaders = stream.headers,
                    rangeChunkBytes = stream.rangeChunkSizeBytes.takeIf { bounded && it > 0L },
                    contentLength = stream.contentLengthBytes,
                    transport = transport,
                    profileId = stream.profileId,
                    sabr = sabrHandle,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: StreamResolveException) {
            val rootCause = e.cause
            val attemptSummary = e.diagnostics?.attempts
                ?.joinToString(", ") { "${it.clientName}:${redactUrlsAndSecrets(it.outcome)}" }
                .orEmpty()
            Log.w(
                TAG,
                "Stream resolve failed reason=${e.reason.name} cause=${rootCause?.javaClass?.simpleName ?: "none"} attempts=[$attemptSummary]",
            )
            if (e.reason == StreamResolveException.Reason.NETWORK && rootCause != null && !isNetworkThrowable(rootCause)) {
                return@withContext failure(
                    reason = "EXTRACTION_ERROR",
                    message = "Couldn't load this song from YouTube Music.",
                    retryable = true,
                )
            }
            val retryable =
                when (e.reason) {
                    StreamResolveException.Reason.NETWORK,
                    StreamResolveException.Reason.NO_PLAYABLE_STREAM,
                    StreamResolveException.Reason.UNKNOWN,
                    -> true
                    else -> false
                }
            failure(
                reason = e.reason.name,
                message = userMessageFor(e.reason),
                retryable = retryable,
                requiresAuth = e.reason == StreamResolveException.Reason.AGE_RESTRICTED &&
                    appliedSession?.cookieHeader.isNullOrBlank(),
            )
        } catch (e: SabrProtocolException) {
            Log.w(TAG, "SABR protocol failure kind=${e.kind}")
            failure("UNSAFE_STREAM_URL", "YouTube didn't return a playable stream for this song.", retryable = false)
        } catch (e: Exception) {
            // Only the type is kept: messages can contain signed URLs.
            Log.w(TAG, "Unexpected stream resolve failure type=${e.javaClass.simpleName}")
            failure(e.javaClass.simpleName, "Couldn't load this song from YouTube Music.", retryable = true)
        }
    }

    private suspend fun extractWithResilientFallback(
        videoId: String,
        audioQuality: AudioQuality,
        excludeProfiles: Set<String>,
    ): ExtractedStream? {
        var lastFailure: Throwable? = null

        suspend fun attempt(
            overrideClient: String?,
            excluded: Set<String>,
        ): ExtractedStream? =
            try {
                val hints =
                    if (overrideClient == null) HINTS
                    else HINTS.copy(playbackClientOverrideId = overrideClient)
                extractor.extract(
                    videoId,
                    hints,
                    excluded,
                    audioQuality,
                    generateClientPlaybackNonce(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastFailure = e
                null
            }

        fun isExcluded(client: String): Boolean =
            excludeProfiles.any {
                it.equals(client, ignoreCase = true) ||
                    it.equals("${client}__nopo", ignoreCase = true) ||
                    it.equals("${client}__po", ignoreCase = true)
            }

        fun tokenlessAllowedAfter(error: Throwable?): Boolean =
            when ((error as? StreamResolveException)?.reason) {
                StreamResolveException.Reason.NETWORK,
                StreamResolveException.Reason.AGE_RESTRICTED,
                StreamResolveException.Reason.UNAVAILABLE,
                StreamResolveException.Reason.NO_MUSIC_VIDEO,
                -> false
                else -> true
            }

        suspend fun tokenlessAttempt(): ExtractedStream? {
            val clients = buildList {
                add(WebPoTokenHealth.TOKENLESS_AUDIO_CLIENT)
                if (HINTS.allowProgressive) add(WebPoTokenHealth.TOKENLESS_PROGRESSIVE_CLIENT)
            }
            for (client in clients) {
                if (isExcluded(client)) continue
                val found =
                    try {
                        withTimeoutOrNull(TOKENLESS_ATTEMPT_TIMEOUT_MS) {
                            attempt(client, emptySet())
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastFailure = e
                        null
                    }
                if (found != null) return found
                if (!tokenlessAllowedAfter(lastFailure)) return null
            }
            return null
        }

        if (WebPoTokenHealth.tokensRejected()) {
            tokenlessAttempt()?.let {
                Log.i(TAG, "Resolved with tokenless client profile=${it.profileId}")
                return it
            }
        }

        val normal = attempt(null, excludeProfiles)
        if (normal != null) return normal
        if (!tokenlessAllowedAfter(lastFailure)) {
            lastFailure?.let { throw it }
            return null
        }

        tokenlessAttempt()?.let {
            Log.i(TAG, "Resolved with tokenless fallback profile=${it.profileId}")
            return it
        }
        lastFailure?.let { throw it }
        return null
    }

    @OptIn(ExperimentalSabrApi::class)
    private fun buildSabrHandle(stream: ExtractedStream): SabrStreamHandle? {
        val bootstrap = stream.sabrBootstrap ?: return null
        runCatching { requireAllowedSabrUrl(bootstrap.serverAbrStreamingUrl) }
            .getOrElse { return null }
        val tokenlessProfile =
            stream.profileId.endsWith("__nopo", ignoreCase = true) ||
                stream.profileId.startsWith(WebPoTokenHealth.TOKENLESS_AUDIO_CLIENT, ignoreCase = true) ||
                stream.profileId.startsWith(WebPoTokenHealth.TOKENLESS_PROGRESSIVE_CLIENT, ignoreCase = true)
        val tokenSupplier =
            if (tokenlessProfile) {
                null
            } else {
                streamingTokenSupplier(
                    bootstrap = bootstrap,
                    profileId = stream.profileId,
                    innerTube = innerTube,
                    provider = tokenProvider,
                )
            }
        return SabrStreamHandle(
            bootstrap = bootstrap,
            tokenSupplier = tokenSupplier,
            chunkFlow = { initialPlayerTimeMs, playbackPositionMs ->
                SabrAudioStream(
                    httpClient = httpClient,
                    bootstrap = bootstrap,
                    playbackPositionMs = playbackPositionMs,
                    initialPlayerTimeMs = initialPlayerTimeMs,
                    tokenSupplier = tokenSupplier,
                ).chunks()
            },
        )
    }

    private fun userMessageFor(reason: StreamResolveException.Reason): String =
        when (reason) {
            StreamResolveException.Reason.NETWORK -> "Network problem while loading this song."
            StreamResolveException.Reason.AGE_RESTRICTED -> "This song is age-restricted. Sign in to play it."
            StreamResolveException.Reason.UNAVAILABLE -> "This song is unavailable on YouTube Music."
            StreamResolveException.Reason.NO_MUSIC_VIDEO -> "YouTube Music has no song stream for this track."
            StreamResolveException.Reason.EXPLICIT_UNSUPPORTED ->
                "This track isn't available for playback with the current YouTube Music client."
            StreamResolveException.Reason.NO_PLAYABLE_STREAM ->
                "YouTube didn't return a playable stream for this song."
            StreamResolveException.Reason.UNKNOWN -> "Couldn't load this song from YouTube Music."
        }

    private fun failure(
        reason: String,
        message: String,
        retryable: Boolean = true,
        requiresAuth: Boolean = false,
    ) = StreamResolutionResult.Error(
        reason = reason,
        userMessage = message,
        requiresAuth = requiresAuth,
        retryable = retryable,
    )

    companion object {
        private const val TAG = "InnerTubeXStreams"
        private const val DEFAULT_BITRATE_BPS = 128_000
        private const val TOKENLESS_ATTEMPT_TIMEOUT_MS = 8_000L
        private const val MAX_LYRICS_JSON_BYTES = 4 * 1024 * 1024
        private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

        internal fun redactUrlsAndSecrets(raw: String): String =
            URL_REGEX.replace(raw, "[url]").take(240)

        internal fun isNetworkThrowable(error: Throwable?): Boolean {
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth < 6) {
                if (current is IOException || current is HttpRequestTimeoutException) {
                    return true
                }
                current = current.cause
                depth++
            }
            return false
        }

        internal val HINTS =
            ContentHints(wantVideo = false).withStreamCapabilities(
                allowHls = true,
                allowSabr = true,
                allowBoundedRange = true,
                allowProgressive = true,
                allowWebmVideo = false,
            )

        internal fun transportFor(stream: ExtractedStream): StreamTransport =
            when {
                stream.sabrBootstrap != null -> StreamTransport.SABR
                stream.mimeType?.contains("mpegurl", ignoreCase = true) == true ||
                    stream.audioUrl.contains(".m3u8", ignoreCase = true) -> StreamTransport.HLS
                stream.requireBoundedRange || stream.useRangeChunks -> StreamTransport.BOUNDED_RANGE
                else -> StreamTransport.PROGRESSIVE
            }

        internal fun qualityLabel(
            transport: StreamTransport,
            bitrateBps: Int,
        ): String =
            when (transport) {
                StreamTransport.SABR -> "YTM SABR ${bitrateBps / 1000}kbps"
                StreamTransport.HLS -> "YTM HLS"
                StreamTransport.BOUNDED_RANGE -> "YTM Range ${bitrateBps / 1000}kbps"
                StreamTransport.PROGRESSIVE -> "YTM ${bitrateBps / 1000}kbps"
            }
    }
}

/**
 * Thread-safe [ClientHealthMonitor] with decaying failure penalties so InnerTubeX rotates away
 * from clients that recently returned HTTP 403/401/410 or failed playback.
 */
private class AdaptiveClientHealthMonitor(
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) : ClientHealthMonitor {
    private data class Entry(
        val strikes: Int,
        val lastFailureMs: Long,
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    private fun key(clientId: String, scope: ClientHealthScope?): String {
        val scopeKey = if (scope == null) "global" else "${scope.content.name}:${scope.authenticated}:${scope.wantVideo}"
        return "$scopeKey:$clientId"
    }

    override fun scoreAdjustment(clientId: String, scope: ClientHealthScope?): Int {
        val entry = entries[key(clientId, scope)] ?: entries[key(clientId.substringBefore("__"), scope)] ?: return 0
        val ageMs = (nowMs() - entry.lastFailureMs).coerceAtLeast(0L)
        if (ageMs >= DECAY_WINDOW_MS) {
            entries.remove(key(clientId, scope))
            return 0
        }
        val decay = 1.0 - (ageMs.toDouble() / DECAY_WINDOW_MS.toDouble())
        val rawPenalty = min(MAX_PENALTY, entry.strikes * PENALTY_PER_STRIKE)
        return -(rawPenalty * decay).toInt()
    }

    override fun recordSuccess(clientId: String, scope: ClientHealthScope?) {
        entries.remove(key(clientId, scope))
        val baseId = clientId.substringBefore("__")
        if (baseId != clientId) {
            entries.remove(key(baseId, scope))
        }
    }

    override fun recordFailure(clientId: String, kind: ClientFailureKind, scope: ClientHealthScope?) {
        val weight = when (kind) {
            ClientFailureKind.MEDIA_FORBIDDEN -> 2
            ClientFailureKind.TOKEN,
            ClientFailureKind.PLAYABILITY,
            ClientFailureKind.MEDIA_FAILURE,
            ClientFailureKind.PLAYER_REQUEST,
            -> 1
        }
        val now = nowMs()
        entries.compute(key(clientId, scope)) { _, prev ->
            val priorStrikes = if (prev != null && now - prev.lastFailureMs < DECAY_WINDOW_MS) prev.strikes else 0
            Entry(strikes = min(MAX_STRIKES, priorStrikes + weight), lastFailureMs = now)
        }
    }

    private companion object {
        const val DECAY_WINDOW_MS = 10 * 60_000L
        const val PENALTY_PER_STRIKE = 200
        const val MAX_STRIKES = 5
        const val MAX_PENALTY = 1_000
    }
}
