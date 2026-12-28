package com.usic.player

import com.metrolist.innertubex.sabr.SabrFailureKind
import com.metrolist.innertubex.sabr.SabrProtocolException
import com.usic.player.audio.PlaybackFailureKind
import com.usic.player.audio.PlaybackFailurePolicy
import com.usic.player.audio.PlaybackRecovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PlaybackFailurePolicyTest {

    @Test
    fun refreshesExpiredOrRejectedYouTubeStreamsUntilLimit() {
        val decision = PlaybackFailurePolicy.decide(
            kind = PlaybackFailureKind.BAD_HTTP_STATUS,
            isYouTubeTrack = true,
            hasVideoId = true,
            thrown = null,
            refreshAttempts = 0,
            maxRefreshAttempts = 3,
            attestationRefreshAttempted = false,
        )
        assertEquals(PlaybackRecovery.REFRESH_STREAM, decision.recovery)
    }

    @Test
    fun reportsErrorAfterRefreshAttemptsAreExhausted() {
        val decision = PlaybackFailurePolicy.decide(
            kind = PlaybackFailureKind.NETWORK_TIMEOUT,
            isYouTubeTrack = true,
            hasVideoId = true,
            thrown = null,
            refreshAttempts = 3,
            maxRefreshAttempts = 3,
            attestationRefreshAttempted = false,
        )
        assertEquals(PlaybackRecovery.REPORT_ERROR, decision.recovery)
        assertNotNull(decision.message)
    }

    @Test
    fun doesNotRefreshLocalOrDecodingFailures() {
        val local = PlaybackFailurePolicy.decide(
            kind = PlaybackFailureKind.IO_UNSPECIFIED,
            isYouTubeTrack = false,
            hasVideoId = false,
            thrown = null,
            refreshAttempts = 0,
            maxRefreshAttempts = 3,
            attestationRefreshAttempted = false,
        )
        assertEquals(PlaybackRecovery.REPORT_ERROR, local.recovery)

        val decoding = PlaybackFailurePolicy.decide(
            kind = PlaybackFailureKind.DECODING,
            isYouTubeTrack = true,
            hasVideoId = true,
            thrown = null,
            refreshAttempts = 0,
            maxRefreshAttempts = 3,
            attestationRefreshAttempted = false,
        )
        assertEquals(PlaybackRecovery.REPORT_ERROR, decoding.recovery)
        assertTrue(decoding.message.orEmpty().contains("decoded"))
    }

    @Test
    fun rejectsYouTubeTrackWithoutVideoId() {
        val decision = PlaybackFailurePolicy.decide(
            kind = PlaybackFailureKind.NETWORK_CONNECTION,
            isYouTubeTrack = true,
            hasVideoId = false,
            thrown = null,
            refreshAttempts = 0,
            maxRefreshAttempts = 3,
            attestationRefreshAttempted = false,
        )
        assertEquals(PlaybackRecovery.REPORT_ERROR, decision.recovery)
    }

    @Test
    fun refreshesAttestationOnceForSabrAttestationFailures() {
        val protocolError = SabrProtocolException(
            "attestation required",
            SabrFailureKind.ATTESTATION_REQUIRED,
        )
        val first = PlaybackFailurePolicy.decide(
            kind = PlaybackFailureKind.OTHER,
            isYouTubeTrack = true,
            hasVideoId = true,
            thrown = IOException("wrapped", protocolError),
            refreshAttempts = 0,
            maxRefreshAttempts = 3,
            attestationRefreshAttempted = false,
        )
        assertEquals(PlaybackRecovery.REFRESH_ATTESTATION, first.recovery)
        assertEquals(SabrFailureKind.ATTESTATION_REQUIRED, first.protocolFailure)

        val second = PlaybackFailurePolicy.decide(
            kind = PlaybackFailureKind.OTHER,
            isYouTubeTrack = true,
            hasVideoId = true,
            thrown = protocolError,
            refreshAttempts = 1,
            maxRefreshAttempts = 3,
            attestationRefreshAttempted = true,
        )
        assertEquals(PlaybackRecovery.REFRESH_STREAM, second.recovery)
    }

    @Test
    fun excludesProfileForReloadPlayerAndProtocolFailures() {
        for (kind in listOf(SabrFailureKind.RELOAD_PLAYER, SabrFailureKind.PROTOCOL)) {
            val decision = PlaybackFailurePolicy.decide(
                kind = PlaybackFailureKind.OTHER,
                isYouTubeTrack = true,
                hasVideoId = true,
                thrown = SabrProtocolException("failed", kind),
                refreshAttempts = 0,
                maxRefreshAttempts = 3,
                attestationRefreshAttempted = false,
            )
            assertEquals(PlaybackRecovery.REFRESH_STREAM, decision.recovery)
            assertEquals(kind, decision.protocolFailure)
        }
    }

    @Test
    fun reportsProtocolErrorWhenRefreshBudgetIsExhausted() {
        val decision = PlaybackFailurePolicy.decide(
            kind = PlaybackFailureKind.OTHER,
            isYouTubeTrack = true,
            hasVideoId = true,
            thrown = SabrProtocolException("attestation", SabrFailureKind.ATTESTATION_REQUIRED),
            refreshAttempts = 3,
            maxRefreshAttempts = 3,
            attestationRefreshAttempted = true,
        )
        assertEquals(PlaybackRecovery.REPORT_ERROR, decision.recovery)
        assertTrue(decision.message.orEmpty().isNotBlank())
        assertEquals(SabrFailureKind.ATTESTATION_REQUIRED, decision.protocolFailure)
    }
}
