package com.usic.player.data.ytm

import android.content.Context
import com.metrolist.innertubex.InnerTube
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
import com.metrolist.innertubex.sabr.ExperimentalSabrApi
import com.metrolist.innertubex.sabr.SabrAudioStream
import com.metrolist.innertubex.sabr.SabrProtocolException
import com.metrolist.innertubex.sabr.requireAllowedSabrUrl
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * Resolves playable audio through InnerTubeX (client fallback, player cipher handling,
 * SABR/HLS/progressive extraction, and WebView-minted PO tokens).
 */
class InnerTubeXStreams(
    context: Context,
    private val credentialsProvider: () -> YtmSessionCredentials?,
) {
    private val appContext = context.applicationContext

    // Shared by every SABR playback session; never create an HTTP client per stream open.
    internal val httpClient = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 60_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
    }
    private val tokenProvider = WebViewPoTokenProvider(appContext)
    private val innerTube = InnerTube(httpClient = httpClient)
    private val configStore = RemotePlayerConfigStore(
        httpClient = httpClient,
        repository = PlayerConfigRepository.disabled(),
    )
    private val cipher = YouTubeCipherService(httpClient, configStore)
    private val extractor = InnerTubeExtractor(
        configParser = YtConfigParserImpl(httpClient, innerTube, configStore, cipherService = cipher),
        cipherService = cipher,
        innerTube = innerTube,
        tokenProvider = tokenProvider,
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

    @OptIn(ExperimentalSabrApi::class)
    suspend fun resolve(
        videoId: String,
        audioQuality: AudioQuality = AudioQuality.HIGH,
    ): StreamResolutionResult = withContext(Dispatchers.IO) {
        try {
            syncSession()
            val stream = extractor.extract(
                videoId = videoId,
                hints = HINTS,
                audioQuality = audioQuality,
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
            val retryable =
                when (e.reason) {
                    StreamResolveException.Reason.NETWORK,
                    StreamResolveException.Reason.NO_PLAYABLE_STREAM,
                    StreamResolveException.Reason.UNKNOWN,
                    -> true
                    else -> false
                }
            failure(e.reason.name, userMessageFor(e.reason), retryable = retryable)
        } catch (e: SabrProtocolException) {
            failure("UNSAFE_STREAM_URL", "YouTube didn't return a playable stream for this song.", retryable = false)
        } catch (e: Exception) {
            // Only the type is kept: messages can contain signed URLs.
            failure(e.javaClass.simpleName, "Couldn't load this song from YouTube Music.", retryable = true)
        }
    }

    @OptIn(ExperimentalSabrApi::class)
    private fun buildSabrHandle(stream: ExtractedStream): SabrStreamHandle? {
        val bootstrap = stream.sabrBootstrap ?: return null
        runCatching { requireAllowedSabrUrl(bootstrap.serverAbrStreamingUrl) }
            .getOrElse { return null }
        val tokenSupplier = streamingTokenSupplier(
            bootstrap = bootstrap,
            profileId = stream.profileId,
            innerTube = innerTube,
            provider = tokenProvider,
        )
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
    ) = StreamResolutionResult.Error(
        reason = reason,
        userMessage = message,
        requiresAuth = false,
        retryable = retryable,
    )

    companion object {
        private const val DEFAULT_BITRATE_BPS = 128_000
        private const val MAX_LYRICS_JSON_BYTES = 4 * 1024 * 1024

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
