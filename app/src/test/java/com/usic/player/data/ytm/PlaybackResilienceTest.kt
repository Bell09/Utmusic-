package com.usic.player.data.ytm

import com.metrolist.innertubex.sabr.SabrFailureKind
import com.metrolist.innertubex.sabr.SabrProtocolException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class PlaybackResilienceTest {

    @Before
    fun setUp() {
        WebPoTokenHealth.reset()
        PlaybackSessionFingerprint.update(null)
    }

    @After
    fun tearDown() {
        WebPoTokenHealth.reset()
        PlaybackSessionFingerprint.update(null)
    }

    @Test
    fun streamCacheScopesEntriesBySessionFingerprintAndBumpsOnClear() {
        val cache = StreamUrlCache(maxEntries = 10, safetyMarginMs = 60_000L)
        val now = 1_700_000_000_000L
        val stream = ResolvedStream(
            videoId = "vid_session",
            audioUrl = "https://rr1.googlevideo.com/videoplayback",
            mimeType = "audio/mp4",
            bitrateBps = 128_000,
            durationMs = 180_000L,
            expiresAtMs = now + 600_000L,
            clientUsed = "IOS",
            qualityLabel = "YTM 128kbps",
        )

        PlaybackSessionFingerprint.update(
            SanitizedSession(cookieHeader = "SID=a; SAPISID=b", visitorData = "v1", dataSyncId = null),
        )
        cache.put(stream)
        assertNotNull(cache.get("vid_session", now))

        // Different sign-in session must not see cached stream from previous identity.
        PlaybackSessionFingerprint.update(
            SanitizedSession(cookieHeader = "SID=c; SAPISID=d", visitorData = "v2", dataSyncId = null),
        )
        assertNull(cache.get("vid_session", now))

        val beforeClearKey = PlaybackSessionFingerprint.currentKey()
        cache.clear()
        assertFalse(beforeClearKey == PlaybackSessionFingerprint.currentKey())
    }

    @Test
    fun webPoTokenHealthTracksRejectionWindowAndReset() {
        val base = 10_000_000L
        assertFalse(WebPoTokenHealth.tokensRejected(base))
        WebPoTokenHealth.recordRejection(base)
        assertTrue(WebPoTokenHealth.tokensRejected(base + 60_000L))
        assertFalse(WebPoTokenHealth.tokensRejected(base + 31 * 60_000L))

        WebPoTokenHealth.recordRejection(base)
        WebPoTokenHealth.reset()
        assertFalse(WebPoTokenHealth.tokensRejected(base + 1_000L))
    }

    @Test
    fun playbackFailureClassifierMapsStatusesReasonsAndExceptions() {
        assertEquals(PlaybackFailureCategory.CDN_FORBIDDEN, PlaybackFailureClassifier.fromHttpStatus(403))
        assertEquals(PlaybackFailureCategory.TOKEN, PlaybackFailureClassifier.fromHttpStatus(401))
        assertEquals(PlaybackFailureCategory.URL_EXPIRED, PlaybackFailureClassifier.fromHttpStatus(410))
        assertEquals(PlaybackFailureCategory.RATE_LIMIT, PlaybackFailureClassifier.fromHttpStatus(429))
        assertEquals(PlaybackFailureCategory.NETWORK, PlaybackFailureClassifier.fromHttpStatus(503))

        assertEquals(PlaybackFailureCategory.PLAYABILITY, PlaybackFailureClassifier.fromReason("AGE_RESTRICTED"))
        assertEquals(PlaybackFailureCategory.UNAVAILABLE, PlaybackFailureClassifier.fromReason("NO_MUSIC_VIDEO"))

        val attestationErr = IOException("outer", SabrProtocolException("att", SabrFailureKind.ATTESTATION_REQUIRED))
        assertEquals(PlaybackFailureCategory.SABR_ATTESTATION, PlaybackFailureClassifier.fromThrowable(attestationErr))

        val protocolErr = SabrProtocolException("proto", SabrFailureKind.PROTOCOL)
        assertEquals(PlaybackFailureCategory.SABR_PROTOCOL, PlaybackFailureClassifier.fromThrowable(protocolErr))

        assertEquals(
            PlaybackFailureCategory.TIMEOUT,
            PlaybackFailureClassifier.fromHttpStatusAndError(SocketTimeoutException("timed out"), null),
        )
        assertEquals(
            PlaybackFailureCategory.CDN_FORBIDDEN,
            PlaybackFailureClassifier.fromHttpStatusAndError(IllegalStateException("opaque"), 403),
        )
    }

    @Test
    fun tokenlessStreamRenewalAppliesOnlyToShortLivedTokenlessStreams() {
        val shortLivedNopo = ResolvedStream(
            videoId = "vid_nopo",
            audioUrl = "https://rr1.googlevideo.com/videoplayback",
            mimeType = "audio/mp4",
            bitrateBps = 128_000,
            durationMs = 200_000L,
            expiresAtMs = 1_900_000_000_000L,
            clientUsed = "IOS_PRODUCER",
            qualityLabel = "YTM 128kbps",
            profileId = "IOS_PRODUCER__nopo",
        )
        assertTrue(TokenlessStreamRenewal.needsRenewal(shortLivedNopo))
        assertFalse(TokenlessStreamRenewal.canRenewNow(shortLivedNopo, positionMs = 10_000L, durationMs = 200_000L, isPlaying = true))
        assertTrue(TokenlessStreamRenewal.canRenewNow(shortLivedNopo, positionMs = 50_000L, durationMs = 200_000L, isPlaying = true))
        assertFalse(TokenlessStreamRenewal.canRenewNow(shortLivedNopo, positionMs = 190_000L, durationMs = 200_000L, isPlaying = true))
        assertFalse(TokenlessStreamRenewal.canRenewNow(shortLivedNopo, positionMs = 50_000L, durationMs = 200_000L, isPlaying = false))
        assertTrue("IOS_PRODUCER__nopo" in TokenlessStreamRenewal.recoveryExclusions(shortLivedNopo, positionMs = 50_000L))

        val visionOs = shortLivedNopo.copy(
            clientUsed = WebPoTokenHealth.TOKENLESS_AUDIO_CLIENT,
            profileId = WebPoTokenHealth.TOKENLESS_AUDIO_PROFILE,
        )
        assertFalse(TokenlessStreamRenewal.needsRenewal(visionOs))

        val local = shortLivedNopo.copy(audioUrl = "file:///storage/song.m4a", clientUsed = "local")
        assertFalse(TokenlessStreamRenewal.needsRenewal(local))
    }
}
