package com.usic.player.data.ytm

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Coordinates real YouTube Music session authentication, encrypted persistence,
 * live session verification, expiration handling, and full sign-out cleanup.
 *
 * Credentials stay encrypted at rest via [SecureSessionVault] and are never
 * logged, exported in backups, or exposed to UI layers.
 */
class YouTubeAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val vault = SecureSessionVault(appContext)

    @Volatile
    private var activeCredentials: YtmSessionCredentials? = null

    private val _authStatus = MutableStateFlow<YtmAuthStatus>(YtmAuthStatus.SignedOut)
    val authStatus: StateFlow<YtmAuthStatus> = _authStatus.asStateFlow()

    val client: YouTubeMusicClient = YouTubeMusicClient(
        credentialsProvider = { activeCredentials },
        onSessionExpired = { reason -> markExpired(reason) },
        appContext = appContext,
    )

    fun getActiveProfile(): YtmAccountProfile? = activeCredentials?.profile

    fun isAuthenticated(): Boolean = _authStatus.value is YtmAuthStatus.Authenticated

    suspend fun restoreSession() = withContext(Dispatchers.IO) {
        val stored = vault.load()
        if (stored == null || !stored.hasRequiredCookies()) {
            activeCredentials = null
            _authStatus.value = YtmAuthStatus.SignedOut
            return@withContext
        }
        activeCredentials = stored
        _authStatus.value = YtmAuthStatus.Checking
        verifySessionInternal(stored, isInitialRestore = true)
    }

    /**
     * Completes an in-app Google/YouTube Music WebView sign-in by validating
     * real session cookies against InnerTube `account/account_menu`.
     * Never fakes authentication when cookies are missing or rejected.
     */
    suspend fun completeWebViewSignIn(
        rawCookies: String,
        visitorData: String? = null,
        dataSyncId: String? = null,
    ): Result<YtmAccountProfile> = withContext(Dispatchers.IO) {
        val parsedMap = YouTubeCookieUtils.parseCookieHeader(rawCookies)
        if (!YouTubeCookieUtils.hasRequiredSessionCookies(parsedMap)) {
            return@withContext Result.failure(
                IllegalStateException("Sign-in did not produce valid YouTube Music session cookies. Please complete Google sign-in."),
            )
        }
        val cleanCookieHeader = YouTubeCookieUtils.sanitizeCookiesForRequest(parsedMap)
        val candidate = YtmSessionCredentials(
            cookieHeader = cleanCookieHeader,
            visitorData = visitorData?.takeIf { it.isNotBlank() },
            dataSyncId = dataSyncId?.takeIf { it.isNotBlank() },
            authenticatedAtMs = System.currentTimeMillis(),
            lastVerifiedMs = 0L,
        )

        _authStatus.value = YtmAuthStatus.Checking
        val verification = try {
            client.verifyAccount(overrideCredentials = candidate)
        } catch (ce: CancellationException) {
            if (_authStatus.value is YtmAuthStatus.Checking) {
                val existing = activeCredentials
                val existingProfile = existing?.profile
                _authStatus.value = if (existingProfile != null) {
                    YtmAuthStatus.Authenticated(account = existingProfile, lastVerifiedMs = existing.lastVerifiedMs)
                } else {
                    YtmAuthStatus.SignedOut
                }
            }
            throw ce
        }
        return@withContext verification.fold(
            onSuccess = { profile ->
                val now = System.currentTimeMillis()
                val verified = candidate.copy(lastVerifiedMs = now, profile = profile)
                activeCredentials = verified
                vault.save(verified)
                // Streams and PO tokens are bound to the previous session identity;
                // InnerTubeXStreams syncs the new fingerprint before its next extraction.
                client.clearStreamCache()
                runCatching { client.invalidatePoTokenAttestation() }
                _authStatus.value = YtmAuthStatus.Authenticated(account = profile, lastVerifiedMs = now)
                Result.success(profile)
            },
            onFailure = { err ->
                val hadSession = activeCredentials != null
                activeCredentials = null
                if (hadSession) {
                    client.clearStreamCache()
                    runCatching { client.invalidatePoTokenAttestation() }
                }
                _authStatus.value = YtmAuthStatus.Error(
                    err.message ?: "Could not verify your YouTube Music session.",
                )
                Result.failure(err)
            },
        )
    }

    suspend fun verifySession(): Boolean = withContext(Dispatchers.IO) {
        val creds = activeCredentials ?: run {
            _authStatus.value = YtmAuthStatus.SignedOut
            return@withContext false
        }
        _authStatus.value = YtmAuthStatus.Checking
        verifySessionInternal(creds, isInitialRestore = false)
    }

    private suspend fun verifySessionInternal(
        creds: YtmSessionCredentials,
        isInitialRestore: Boolean,
    ): Boolean {
        val res = try {
            client.verifyAccount(overrideCredentials = creds)
        } catch (ce: CancellationException) {
            if (_authStatus.value is YtmAuthStatus.Checking) {
                val profile = creds.profile
                _authStatus.value = if (profile != null) {
                    YtmAuthStatus.Expired(
                        account = profile,
                        reason = "Session check interrupted. Tap Verify to try again.",
                    )
                } else {
                    YtmAuthStatus.SignedOut
                }
            }
            throw ce
        }
        return res.fold(
            onSuccess = { profile ->
                val now = System.currentTimeMillis()
                val updated = creds.copy(lastVerifiedMs = now, profile = profile)
                activeCredentials = updated
                vault.save(updated)
                _authStatus.value = YtmAuthStatus.Authenticated(account = profile, lastVerifiedMs = now)
                true
            },
            onFailure = { err ->
                if (err is SecurityException) {
                    markExpired(err.message ?: "Your YouTube Music session expired. Please sign in again.")
                } else if (isInitialRestore && creds.profile != null) {
                    // Offline or transient network error on launch: keep saved profile as Expired/unverified
                    // rather than silently wiping valid credentials or faking fresh verification.
                    _authStatus.value = YtmAuthStatus.Expired(
                        account = creds.profile,
                        reason = "Could not verify session while offline. Tap Verify when connected.",
                    )
                } else {
                    _authStatus.value = YtmAuthStatus.Error(
                        err.message ?: "Could not verify YouTube Music session.",
                    )
                }
                false
            },
        )
    }

    fun markExpired(reason: String) {
        val profile = activeCredentials?.profile
        _authStatus.value = YtmAuthStatus.Expired(account = profile, reason = reason)
    }

    suspend fun signOut() {
        activeCredentials = null
        vault.clear()
        client.clearStreamCache()
        runCatching { client.invalidatePoTokenAttestation() }
        _authStatus.value = YtmAuthStatus.SignedOut
        withContext(Dispatchers.Main) {
            runCatching {
                val cm = CookieManager.getInstance()
                cm.removeAllCookies(null)
                cm.flush()
            }
            runCatching {
                WebStorage.getInstance().deleteAllData()
            }
        }
    }
}
