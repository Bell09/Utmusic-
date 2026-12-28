package com.usic.player.audio

import com.metrolist.innertubex.sabr.SabrFailureKind
import com.metrolist.innertubex.sabr.SabrRecoveryAction
import com.metrolist.innertubex.sabr.findSabrProtocolException
import com.metrolist.innertubex.sabr.sabrRecoveryAction

enum class PlaybackFailureKind {
    BAD_HTTP_STATUS,
    FILE_NOT_FOUND,
    IO_UNSPECIFIED,
    NETWORK_CONNECTION,
    NETWORK_TIMEOUT,
    DECODING,
    OTHER,
}

enum class PlaybackRecovery {
    REFRESH_ATTESTATION,
    REFRESH_STREAM,
    REPORT_ERROR,
}

data class PlaybackFailureDecision(
    val recovery: PlaybackRecovery,
    val message: String? = null,
    val protocolFailure: SabrFailureKind? = null,
)

/**
 * Decides whether a playback failure should refresh the PO-token attestation, re-resolve the
 * stream, or surface an error. Kept free of Android types so it is unit-testable.
 */
object PlaybackFailurePolicy {
    fun decide(
        kind: PlaybackFailureKind,
        isYouTubeTrack: Boolean,
        hasVideoId: Boolean,
        thrown: Throwable?,
        refreshAttempts: Int,
        maxRefreshAttempts: Int,
        attestationRefreshAttempted: Boolean,
    ): PlaybackFailureDecision {
        val protocolError = thrown?.findSabrProtocolException()
        if (protocolError != null) {
            val action = sabrRecoveryAction(protocolError.kind, attestationRefreshAttempted)
            if (refreshAttempts < maxRefreshAttempts) {
                return if (action == SabrRecoveryAction.REFRESH_ATTESTATION) {
                    PlaybackFailureDecision(
                        recovery = PlaybackRecovery.REFRESH_ATTESTATION,
                        protocolFailure = protocolError.kind,
                    )
                } else {
                    PlaybackFailureDecision(
                        recovery = PlaybackRecovery.REFRESH_STREAM,
                        protocolFailure = protocolError.kind,
                    )
                }
            }
            return PlaybackFailureDecision(
                recovery = PlaybackRecovery.REPORT_ERROR,
                message = "Could not refresh YouTube's stream authorization for this song. Tap play to retry.",
                protocolFailure = protocolError.kind,
            )
        }

        val refreshable =
            when (kind) {
                PlaybackFailureKind.BAD_HTTP_STATUS,
                PlaybackFailureKind.FILE_NOT_FOUND,
                PlaybackFailureKind.IO_UNSPECIFIED,
                PlaybackFailureKind.NETWORK_CONNECTION,
                PlaybackFailureKind.NETWORK_TIMEOUT,
                -> true
                PlaybackFailureKind.DECODING,
                PlaybackFailureKind.OTHER,
                -> false
            }
        if (isYouTubeTrack && hasVideoId && refreshable && refreshAttempts < maxRefreshAttempts) {
            return PlaybackFailureDecision(recovery = PlaybackRecovery.REFRESH_STREAM)
        }
        return PlaybackFailureDecision(
            recovery = PlaybackRecovery.REPORT_ERROR,
            message =
                when (kind) {
                    PlaybackFailureKind.BAD_HTTP_STATUS -> "Stream URL was rejected or expired. Tap play to retry."
                    PlaybackFailureKind.NETWORK_CONNECTION,
                    PlaybackFailureKind.NETWORK_TIMEOUT,
                    -> "Network interrupted while streaming."
                    PlaybackFailureKind.DECODING -> "This audio format could not be decoded on this device."
                    else -> "Unable to stream this track right now."
                },
        )
    }
}
