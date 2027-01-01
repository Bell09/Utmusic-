package com.usic.player.data.ytm

import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.strategy.PlaybackClientCatalog
import com.metrolist.innertubex.sabr.SabrFailureKind
import com.metrolist.innertubex.sabr.SabrProtocolException
import com.metrolist.innertubex.sabr.findSabrProtocolException
import java.util.concurrent.atomic.AtomicLong

/**
 * Ported and adapted from Metrolist (GPL-3.0). Recovery ideas informed by YouLyPlus (MIT) and
 * Braccato (MIT); see project NOTICE.md for attribution details.
 *
 * Process-wide fingerprint of the YouTube session that resolved a stream. It is bumped whenever
 * the stream cache is cleared (sign-in, sign-out, quality change), so a pre-resolved stream
 * cannot leak across session identities.
 */
object PlaybackSessionFingerprint {
    private val generation = AtomicLong(0L)

    @Volatile
    private var sessionHash: Int = 0

    fun update(session: SanitizedSession?) {
        sessionHash = session?.hashCode() ?: 0
    }

    fun bump() {
        generation.incrementAndGet()
    }

    fun currentKey(): String = "${generation.get()}:$sessionHash"
}

/**
 * Remembers that YouTube recently rejected web PO tokens (SABR stuck in attestation pending,
 * or 403 on a tokenized profile). While set, resolution prefers the tokenless clients first.
 */
object WebPoTokenHealth {
    const val TOKENLESS_AUDIO_CLIENT = "VISIONOS_0_1"
    const val TOKENLESS_AUDIO_PROFILE = "${TOKENLESS_AUDIO_CLIENT}__nopo"
    const val TOKENLESS_PROGRESSIVE_CLIENT = "IOS_PRODUCER"
    val TOKENLESS_PROFILES = setOf(TOKENLESS_AUDIO_PROFILE, "${TOKENLESS_PROGRESSIVE_CLIENT}__nopo")

    private const val REJECTION_TTL_MS = 30 * 60_000L

    @Volatile
    private var rejectedUntilMs = 0L

    fun recordRejection(nowMs: Long = System.currentTimeMillis()) {
        rejectedUntilMs = nowMs + REJECTION_TTL_MS
    }

    fun tokensRejected(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < rejectedUntilMs

    fun reset() {
        rejectedUntilMs = 0L
    }
}

enum class PlaybackFailureCategory {
    CDN_FORBIDDEN,
    TOKEN,
    URL_EXPIRED,
    DECODER,
    SABR_PROTOCOL,
    SABR_ATTESTATION,
    TIMEOUT,
    RATE_LIMIT,
    NETWORK,
    RENDERER,
    PLAYABILITY,
    UNAVAILABLE,
    UNKNOWN,
}

/**
 * Maps ExoPlayer/media3 exceptions, HTTP statuses and InnerTubeX failures into a small set of
 * recovery categories instead of treating every error as the same retry.
 */
object PlaybackFailureClassifier {
    fun fromHttpStatus(status: Int): PlaybackFailureCategory =
        when (status) {
            401, 407 -> PlaybackFailureCategory.TOKEN
            403 -> PlaybackFailureCategory.CDN_FORBIDDEN
            404, 410 -> PlaybackFailureCategory.URL_EXPIRED
            408 -> PlaybackFailureCategory.TIMEOUT
            425 -> PlaybackFailureCategory.NETWORK
            429 -> PlaybackFailureCategory.RATE_LIMIT
            else -> if (status in 500..599) PlaybackFailureCategory.NETWORK else PlaybackFailureCategory.UNKNOWN
        }

    fun fromReason(reason: String?): PlaybackFailureCategory =
        when (reason?.uppercase().orEmpty()) {
            "AGE_RESTRICTED" -> PlaybackFailureCategory.PLAYABILITY
            "UNAVAILABLE", "NO_MUSIC_VIDEO" -> PlaybackFailureCategory.UNAVAILABLE
            "NO_PLAYABLE_STREAM", "EXPLICIT_UNSUPPORTED", "UNSAFE_STREAM_URL" ->
                PlaybackFailureCategory.PLAYABILITY
            "NETWORK", "EXTRACTION_ERROR" -> PlaybackFailureCategory.NETWORK
            "OFFLINE" -> PlaybackFailureCategory.NETWORK
            else -> PlaybackFailureCategory.UNKNOWN
        }

    fun fromThrowable(error: Throwable?): PlaybackFailureCategory {
        if (error == null) return PlaybackFailureCategory.UNKNOWN
        error.findSabrProtocolException()?.let { sabr ->
            sabr.httpStatusCode?.let { return fromHttpStatus(it) }
            return when (sabr.kind) {
                SabrFailureKind.ATTESTATION_REQUIRED -> PlaybackFailureCategory.SABR_ATTESTATION
                SabrFailureKind.PROTOCOL, SabrFailureKind.RELOAD_PLAYER ->
                    PlaybackFailureCategory.SABR_PROTOCOL
            }
        }
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 8) {
            val name = current::class.java.simpleName.orEmpty()
            when {
                current is StreamResolveException -> return fromReason(current.reason.name)
                current is SabrProtocolException -> {
                    current.httpStatusCode?.let { return fromHttpStatus(it) }
                    return when (current.kind) {
                        SabrFailureKind.ATTESTATION_REQUIRED -> PlaybackFailureCategory.SABR_ATTESTATION
                        SabrFailureKind.PROTOCOL, SabrFailureKind.RELOAD_PLAYER ->
                            PlaybackFailureCategory.SABR_PROTOCOL
                    }
                }
                name.contains("Sabr", ignoreCase = true) -> {
                    return when ((current as? SabrProtocolException)?.kind) {
                        SabrFailureKind.ATTESTATION_REQUIRED -> PlaybackFailureCategory.SABR_ATTESTATION
                        else -> PlaybackFailureCategory.SABR_PROTOCOL
                    }
                }
                name.contains("Decoder", ignoreCase = true) -> return PlaybackFailureCategory.DECODER
                name.contains("Renderer", ignoreCase = true) -> return PlaybackFailureCategory.RENDERER
            }
            connectionFailureCategory(name)?.let { return it }
            if (current.cause === current) break
            current = current.cause
            depth++
        }
        return PlaybackFailureCategory.UNKNOWN
    }

    fun fromHttpStatusAndError(
        error: Throwable?,
        httpStatus: Int?,
    ): PlaybackFailureCategory {
        val fromError = fromThrowable(error)
        if (fromError != PlaybackFailureCategory.UNKNOWN) return fromError
        return httpStatus?.let(::fromHttpStatus) ?: PlaybackFailureCategory.UNKNOWN
    }

    private fun connectionFailureCategory(typeName: String): PlaybackFailureCategory? =
        when {
            typeName.contains("Timeout", ignoreCase = true) -> PlaybackFailureCategory.TIMEOUT
            typeName.contains("Network", ignoreCase = true) || typeName in NETWORK_ERRORS ->
                PlaybackFailureCategory.NETWORK
            else -> null
        }

    private val NETWORK_ERRORS =
        setOf(
            "ConnectException",
            "SocketException",
            "UnknownHostException",
            "NoRouteToHostException",
            "UnresolvedAddressException",
            "PortUnreachableException",
            "StreamResetException",
            "ConnectionShutdownException",
            "SSLException",
            "SSLProtocolException",
        )
}

/**
 * Proactive renewal for short-lived tokenless profiles (adapted from Metrolist's
 * TokenlessStreamRenewal). Tokenless audio profiles that YouTube serves as complete songs are
 * left alone; profiles that can be cut off early are swapped to a fresh tokenized stream once
 * playback has made enough media progress.
 */
object TokenlessStreamRenewal {
    const val RENEW_AFTER_MEDIA_MS = 45_000L
    const val BACKGROUND_RENEW_AFTER_MEDIA_MS = 20_000L
    const val RESOLVE_TIMEOUT_MS = 6_000L
    const val RETRY_DELAY_MS = 5_000L
    const val MAX_ATTEMPTS = 3

    private val tokenlessProfiles: Set<String> =
        PlaybackClientCatalog.manifests.map { "${it.id}__nopo" }.toSet()

    fun needsRenewal(stream: ResolvedStream): Boolean =
        stream.profileId.endsWith("__nopo", ignoreCase = true) &&
            stream.profileId != WebPoTokenHealth.TOKENLESS_AUDIO_PROFILE &&
            !(stream.profileId in WebPoTokenHealth.TOKENLESS_PROFILES && WebPoTokenHealth.tokensRejected()) &&
            !stream.audioUrl.startsWith("file:", ignoreCase = true) &&
            !stream.clientUsed.equals("local", ignoreCase = true)

    fun renewalExclusions(current: ResolvedStream): Set<String> =
        if (WebPoTokenHealth.tokensRejected()) {
            tokenlessProfiles - WebPoTokenHealth.TOKENLESS_PROFILES + current.profileId
        } else {
            tokenlessProfiles + current.profileId
        }

    fun recoveryExclusions(stream: ResolvedStream?, positionMs: Long): Set<String> =
        if (stream != null && needsRenewal(stream) && positionMs >= RENEW_AFTER_MEDIA_MS) {
            renewalExclusions(stream)
        } else {
            emptySet()
        }

    fun canRenewNow(
        stream: ResolvedStream,
        positionMs: Long,
        durationMs: Long,
        isPlaying: Boolean,
    ): Boolean {
        if (!isPlaying || !needsRenewal(stream)) return false
        if (positionMs < RENEW_AFTER_MEDIA_MS) return false
        val nearEnd = durationMs > 0L && durationMs - positionMs <= 15_000L
        return !nearEnd
    }
}

internal data class TrackPlaybackErrorOutcome(
    val notice: String,
    val shouldAutoSkip: Boolean,
    val expiresGlobalSession: Boolean = false,
)

/**
 * Playback stream resolution errors are strictly track-scoped. Even when a client returns
 * `LOGIN_REQUIRED` / `requiresAuth`, the user's global YouTube Music session must never be
 * marked expired from playback failures.
 */
internal fun handleTrackResolutionError(
    error: StreamResolutionResult.Error,
    autoSkipOnError: Boolean,
    isRefresh: Boolean,
    consecutiveAutoSkips: Int,
    maxConsecutiveAutoSkips: Int = 5,
): TrackPlaybackErrorOutcome = TrackPlaybackErrorOutcome(
    notice = error.userMessage,
    shouldAutoSkip = autoSkipOnError && !isRefresh && consecutiveAutoSkips < maxConsecutiveAutoSkips,
    expiresGlobalSession = false,
)
