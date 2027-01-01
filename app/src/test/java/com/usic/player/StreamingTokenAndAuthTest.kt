package com.usic.player

import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.metrolist.innertubex.sabr.SabrProtocolException
import com.usic.player.data.ytm.SanitizedSession
import com.usic.player.data.ytm.YtmSessionCredentials
import com.usic.player.data.ytm.YouTubeCookieUtils
import com.usic.player.data.ytm.decodePoTokenBase64Url
import com.usic.player.data.ytm.providerSupportsKinds
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingTokenAndAuthTest {

    private class FakeTokenProvider(
        kinds: Set<PoTokenProviderKind>,
    ) : TokenProvider {
        override val capabilities = TokenProviderCapabilities(providers = kinds)

        override suspend fun getPoToken(
            videoId: String,
            visitorData: String,
            cookie: String?,
        ): PoTokenResult? = null
    }

    @Test
    fun decodesBase64UrlTokens() {
        assertArrayEquals("Hello".toByteArray(), decodePoTokenBase64Url("SGVsbG8"))
        assertArrayEquals("Hello".toByteArray(), decodePoTokenBase64Url("SGVsbG8="))
        assertArrayEquals(byteArrayOf(0xFB.toByte(), 0xFF.toByte()), decodePoTokenBase64Url("-_8"))
        assertArrayEquals(byteArrayOf(0), decodePoTokenBase64Url("AA"))
        assertArrayEquals(ByteArray(0), decodePoTokenBase64Url(""))
    }

    @Test
    fun rejectsMalformedOrOversizedTokens() {
        val invalid = listOf("A", "AB", "SGVsbG8*", "SGVsbG8==", "SGVsbG8=x", "====", "A===")
        for (token in invalid) {
            try {
                decodePoTokenBase64Url(token)
                throw AssertionError("Expected invalid token to be rejected: $token")
            } catch (_: SabrProtocolException) {
                // expected
            }
        }

        val oversized = "A".repeat(22_000)
        try {
            decodePoTokenBase64Url(oversized)
            throw AssertionError("Expected oversized token to be rejected")
        } catch (_: SabrProtocolException) {
            // expected
        }
    }

    @Test
    fun enforcesDecodedSizeLimit() {
        // 4 base64 chars decode to 3 bytes.
        assertArrayEquals(ByteArray(3), decodePoTokenBase64Url("AAAA", maxDecodedBytes = 3))
        try {
            decodePoTokenBase64Url("AAAA", maxDecodedBytes = 2)
            throw AssertionError("Expected size limit rejection")
        } catch (_: SabrProtocolException) {
            // expected
        }
    }

    @Test
    fun checksProviderCapabilitiesAgainstManifestKinds() {
        val webpage = FakeTokenProvider(setOf(PoTokenProviderKind.WEBPAGE_ATTESTATION))
        val external = FakeTokenProvider(setOf(PoTokenProviderKind.EXTERNAL))
        val none = FakeTokenProvider(emptySet())

        assertTrue(
            providerSupportsKinds(
                webpage,
                setOf(PoTokenProviderKind.WEBPAGE_ATTESTATION, PoTokenProviderKind.WEB_BOTGUARD),
            ),
        )
        assertFalse(providerSupportsKinds(webpage, setOf(PoTokenProviderKind.WEB_BOTGUARD)))
        assertTrue(providerSupportsKinds(external, setOf(PoTokenProviderKind.EXTERNAL)))
        assertFalse(providerSupportsKinds(none, setOf(PoTokenProviderKind.WEBPAGE_ATTESTATION)))
    }

    @Test
    fun sanitizesAuthenticatedSessionForInnerTube() {
        val credentials = YtmSessionCredentials(
            cookieHeader = "SID=abc123; SAPISID=xyz789; PREF=hl=en; BAD=val\r\nue",
            visitorData = "CgtVisitorData",
            dataSyncId = "1234567890",
        )

        val sanitized = YouTubeCookieUtils.sanitizeSessionCredentials(credentials)

        assertNotNull(sanitized)
        assertEquals("SID=abc123; SAPISID=xyz789; PREF=hl=en", sanitized!!.cookieHeader)
        assertEquals("CgtVisitorData", sanitized.visitorData)
        assertEquals("1234567890", sanitized.dataSyncId)
        assertFalse(sanitized.toString().contains("abc123"))
        assertFalse(sanitized.toString().contains("CgtVisitorData"))
    }

    @Test
    fun rejectsIncompleteOrUnsafeSessions() {
        assertNull(YouTubeCookieUtils.sanitizeSessionCredentials(null))
        assertNull(
            YouTubeCookieUtils.sanitizeSessionCredentials(
                YtmSessionCredentials(cookieHeader = "SID=abc; PREF=hl=en"),
            ),
        )
        assertNotNull(
            YouTubeCookieUtils.sanitizeSessionCredentials(
                YtmSessionCredentials(cookieHeader = "SAPISID=xyz; PREF=hl=en"),
            ),
        )
        // A required cookie containing a newline cannot be forwarded as a header.
        assertNull(
            YouTubeCookieUtils.sanitizeSessionCredentials(
                YtmSessionCredentials(cookieHeader = "SID=abc; SAPISID=bad\r\nX-Injected: 1"),
            ),
        )
        // Unsafe optional header fields are dropped, not allowed to fail a valid session.
        val sanitized = YouTubeCookieUtils.sanitizeSessionCredentials(
            YtmSessionCredentials(
                cookieHeader = "SID=abc; SAPISID=xyz",
                visitorData = "bad\r\nvalue",
                dataSyncId = "contains space",
            ),
        )
        assertEquals("SID=abc; SAPISID=xyz", sanitized?.cookieHeader)
        assertNull(sanitized?.visitorData)
        assertNull(sanitized?.dataSyncId)
    }

    @Test
    fun acceptsSupportedSapisidFamilyCookiesWithoutSid() {
        val cookies = listOf(
            "SAPISID=abc",
            "__Secure-3PAPISID=abc",
            "__Secure-1PAPISID=abc",
        )

        for (cookie in cookies) {
            assertTrue(
                "Should accept supported authentication cookie: ${cookie.substringBefore('=')}",
                YouTubeCookieUtils.hasRequiredSessionCookies(
                    YouTubeCookieUtils.parseCookieHeader(cookie),
                ),
            )
        }
    }

    @Test
    fun rejectsSidOnlySession() {
        val cookies = YouTubeCookieUtils.parseCookieHeader("SID=abc; PREF=hl=en")
        assertFalse(YouTubeCookieUtils.hasRequiredSessionCookies(cookies))
    }

    @Test
    fun cookieSanitizerDropsHeaderUnsafeEntries() {
        val header = YouTubeCookieUtils.sanitizeCookiesForRequest(
            linkedMapOf(
                "SID" to "ok",
                "SPACED" to "bad value",
                "NEWLINE" to "bad\nvalue",
                "CONTROL" to "bad\u0001value",
                "BAD=KEY" to "ok",
                "SEMICOLON" to "bad;value",
                "SAPISID" to "fine",
            ),
        )
        assertEquals("SID=ok; SAPISID=fine", header)
        assertTrue(YouTubeCookieUtils.sanitizeCookiesForRequest(emptyMap()).isEmpty())
    }

    @Test
    fun validatesStreamAndSignInUrls() {
        assertTrue(YouTubeCookieUtils.isValidStreamUrl("https://rr1---sn.googlevideo.com/videoplayback?x=1"))
        assertTrue(YouTubeCookieUtils.isValidStreamUrl("https://googlevideo.com/videoplayback"))
        assertFalse(YouTubeCookieUtils.isValidStreamUrl("http://rr1---sn.googlevideo.com/videoplayback"))
        assertFalse(YouTubeCookieUtils.isValidStreamUrl("https://evilgooglevideo.com/videoplayback"))
        assertFalse(YouTubeCookieUtils.isValidStreamUrl("https://googlevideo.com.evil.example/videoplayback"))
        assertFalse(YouTubeCookieUtils.isValidStreamUrl("sabr://dQw4w9WgXcQ"))
        assertFalse(YouTubeCookieUtils.isValidStreamUrl(""))

        assertTrue(YouTubeCookieUtils.isAllowedSignInUrl("https://accounts.google.com/ServiceLogin"))
        assertTrue(YouTubeCookieUtils.isAllowedSignInUrl("https://music.youtube.com/"))
        assertFalse(YouTubeCookieUtils.isAllowedSignInUrl("http://music.youtube.com/"))
        assertFalse(YouTubeCookieUtils.isAllowedSignInUrl("https://accounts.google.com.evil.example/"))
    }

    @Test
    fun sanitizedSessionToStringDoesNotLeakCookies() {
        val session = SanitizedSession(
            cookieHeader = "SID=secret; SAPISID=verysecret",
            visitorData = "visitor",
            dataSyncId = "sync",
        )
        val text = session.toString()
        assertTrue(text.contains("hasVisitorData=true"))
        assertTrue(text.contains("hasDataSyncId=true"))
        assertFalse(text.contains("secret"))
        assertFalse(text.contains("visitor"))
        assertFalse(text.contains("sync"))
    }
}
