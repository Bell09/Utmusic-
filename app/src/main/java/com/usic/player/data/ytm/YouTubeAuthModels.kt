package com.usic.player.data.ytm

import java.net.URI
import java.security.MessageDigest
import kotlinx.serialization.Serializable

@Serializable
data class YtmAccountProfile(
    val displayName: String,
    val handle: String? = null,
    val email: String? = null,
    val avatarUrl: String? = null,
    val isPremiumHint: Boolean = false,
)

@Serializable
data class YtmSessionCredentials(
    val cookieHeader: String,
    val visitorData: String? = null,
    val dataSyncId: String? = null,
    val authenticatedAtMs: Long = 0L,
    val lastVerifiedMs: Long = 0L,
    val profile: YtmAccountProfile? = null,
) {
    val cookies: Map<String, String>
        get() = YouTubeCookieUtils.parseCookieHeader(cookieHeader)

    val sapisid: String?
        get() = YouTubeCookieUtils.extractSapisid(cookies)

    fun hasRequiredCookies(): Boolean = YouTubeCookieUtils.hasRequiredSessionCookies(cookies)

    /** Redacted to prevent accidental leakage of cookies or session tokens in logs. */
    override fun toString(): String =
        "YtmSessionCredentials(hasSapisid=${!sapisid.isNullOrBlank()}, cookieCount=${cookies.size}, " +
            "hasVisitorData=${!visitorData.isNullOrBlank()}, hasProfile=${profile != null}, " +
            "lastVerifiedMs=$lastVerifiedMs)"
}

sealed interface YtmAuthStatus {
    data object SignedOut : YtmAuthStatus
    data object Checking : YtmAuthStatus
    data class Authenticated(
        val account: YtmAccountProfile,
        val lastVerifiedMs: Long,
    ) : YtmAuthStatus
    data class Expired(
        val account: YtmAccountProfile? = null,
        val reason: String,
    ) : YtmAuthStatus
    data class Error(val message: String) : YtmAuthStatus
}

/** Redacted, header-safe view of an authenticated YouTube Music session. */
data class SanitizedSession(
    val cookieHeader: String,
    val visitorData: String?,
    val dataSyncId: String?,
) {
    override fun toString(): String =
        "SanitizedSession(cookieCount=${cookieHeader.count { it == '=' }}, " +
            "hasVisitorData=${visitorData != null}, hasDataSyncId=${dataSyncId != null})"
}

object YouTubeCookieUtils {
    private val REQUIRED_SAPISID_KEYS = listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")
    private val REQUIRED_SID_KEYS = listOf("SID", "__Secure-3PSID", "__Secure-1PSID", "SSID")
    private const val MAX_SESSION_HEADER_LENGTH = 4096

    private val ALLOWED_AUTH_HOST_SUFFIXES = listOf(
        ".google.com",
        ".youtube.com",
        ".googleusercontent.com",
        ".gstatic.com",
    )
    private val ALLOWED_AUTH_EXACT_HOSTS = setOf(
        "google.com",
        "youtube.com",
        "accounts.google.com",
        "accounts.youtube.com",
        "music.youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "myaccount.google.com",
        "consent.google.com",
        "consent.youtube.com",
        "www.google.com",
        "gds.google.com",
    )
    private val ALLOWED_REGIONAL_GOOGLE_HOST = Regex(
        """^(?:(?:accounts|consent|myaccount|gds|www)\.)?google\.(?:[a-z]{2,3}|co\.[a-z]{2}|com\.[a-z]{2})$""",
    )

    private val ALLOWED_STREAM_HOST_SUFFIXES = listOf(
        ".googlevideo.com",
        ".youtube.com",
        ".youtube-nocookie.com",
    )

    fun parseCookieHeader(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        raw.split(';').forEach { part ->
            val trimmed = part.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0) {
                val key = trimmed.substring(0, eqIdx).trim()
                val value = trimmed.substring(eqIdx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    result[key] = value
                }
            }
        }
        return result
    }

    fun extractSapisid(cookies: Map<String, String>): String? {
        for (key in REQUIRED_SAPISID_KEYS) {
            val v = cookies[key]?.trim()
            if (!v.isNullOrEmpty()) return v
        }
        return null
    }

    fun hasRequiredSessionCookies(cookies: Map<String, String>): Boolean {
        val hasApiSid = REQUIRED_SAPISID_KEYS.any { !cookies[it].isNullOrBlank() }
        val hasSid = REQUIRED_SID_KEYS.any { !cookies[it].isNullOrBlank() }
        return hasApiSid && hasSid
    }

    internal fun isHeaderSafeValue(value: String): Boolean {
        if (value.isEmpty() || value.length > MAX_SESSION_HEADER_LENGTH) return false
        return value.all { ch -> ch.code in 0x21..0x7E }
    }

    /** Builds a clean Cookie header, dropping entries that are not header-safe ASCII. */
    fun sanitizeCookiesForRequest(cookies: Map<String, String>): String {
        val lengthBudget = StringBuilder()
        for ((rawKey, rawValue) in cookies) {
            val key = rawKey.trim()
            val value = rawValue.trim()
            if (!isHeaderSafeValue(key) || !isHeaderSafeValue(value)) continue
            if ('=' in key || ';' in key || ';' in value) continue
            val addition = if (lengthBudget.isEmpty()) "$key=$value" else "; $key=$value"
            if (lengthBudget.length + addition.length > MAX_SESSION_HEADER_LENGTH) continue
            lengthBudget.append(addition)
        }
        return lengthBudget.toString()
    }

    /** Strips unsafe visitorData/dataSyncId values before they reach request headers or the InnerTube session. */
    fun sanitizeSessionHeaderValue(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return trimmed.takeIf(::isHeaderSafeValue)
    }

    /**
     * Produces the exact session state that may be handed to InnerTubeX. Returns null when no
     * complete, header-safe authenticated session exists.
     */
    fun sanitizeSessionCredentials(credentials: YtmSessionCredentials?): SanitizedSession? {
        if (credentials == null) return null
        val parsed = parseCookieHeader(credentials.cookieHeader)
        if (!hasRequiredSessionCookies(parsed)) return null
        val safeCookie = sanitizeCookiesForRequest(parsed)
        if (safeCookie.isBlank() || !hasRequiredSessionCookies(parseCookieHeader(safeCookie))) return null
        return SanitizedSession(
            cookieHeader = safeCookie,
            visitorData = sanitizeSessionHeaderValue(credentials.visitorData),
            dataSyncId = sanitizeSessionHeaderValue(credentials.dataSyncId),
        )
    }

    /** Returns true if both credential objects represent the exact same non-empty sanitized session. */
    fun sameSessionSnapshot(
        first: YtmSessionCredentials?,
        second: YtmSessionCredentials?,
    ): Boolean {
        val s1 = sanitizeSessionCredentials(first) ?: return false
        val s2 = sanitizeSessionCredentials(second) ?: return false
        return s1 == s2
    }

    /**
     * Generates YouTube InnerTube SAPISIDHASH Authorization header:
     * `SAPISIDHASH <timestampSec>_<sha1(timestampSec + " " + sapisid + " " + origin)>`
     */
    fun buildSapisidHash(
        sapisid: String,
        origin: String = "https://music.youtube.com",
        timestampSec: Long = System.currentTimeMillis() / 1000L,
    ): String {
        val input = "$timestampSec $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append("0123456789abcdef"[v ushr 4])
            hex.append("0123456789abcdef"[v and 0x0F])
        }
        return "SAPISIDHASH ${timestampSec}_$hex"
    }

    /** Strictly allowlists HTTPS Google/YouTube authentication URLs inside the sign-in WebView. */
    fun isAllowedSignInUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        if (host in ALLOWED_AUTH_EXACT_HOSTS) return true
        if (ALLOWED_REGIONAL_GOOGLE_HOST.matches(host)) return true
        return ALLOWED_AUTH_HOST_SUFFIXES.any { host.endsWith(it) }
    }

    /** Strictly validates resolved YouTube Music audio stream URLs before passing to ExoPlayer. */
    fun isValidStreamUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return ALLOWED_STREAM_HOST_SUFFIXES.any { host.endsWith(it) } || host == "googlevideo.com"
    }

    /** Extracts the `expire` Unix epoch seconds query param from a googlevideo stream URL. */
    fun extractStreamExpiryMs(rawUrl: String): Long {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return 0L
        val query = uri.rawQuery ?: return 0L
        for (pair in query.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == "expire") {
                val sec = pair.substring(idx + 1).toLongOrNull()
                if (sec != null && sec > 1_000_000_000L) {
                    return sec * 1000L
                }
            }
        }
        return System.currentTimeMillis() + 50 * 60_000L // Conservative fallback: 50 min
    }

    /** Checks whether the WebView has landed back on YouTube Music post-login. */
    fun isYouTubeMusicHomeUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host?.equals("music.youtube.com", ignoreCase = true) == true
    }

    /** Checks whether the WebView hit a post-2FA Google/YouTube cookie handoff or YouTube destination. */
    fun isPostAuthRedirectUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        val path = uri.path?.lowercase().orEmpty()
        if (host == "music.youtube.com" || host == "www.youtube.com" || host == "m.youtube.com" || host == "youtube.com") {
            return true
        }
        if (host == "accounts.youtube.com" && (path.contains("setsid") || path.contains("checkconnection"))) {
            return true
        }
        if ((host == "accounts.google.com" || ALLOWED_REGIONAL_GOOGLE_HOST.matches(host)) &&
            (path.contains("checkcookie") || path.contains("setsid") || path.contains("merge"))
        ) {
            return true
        }
        return host == "gds.google.com"
    }
}
