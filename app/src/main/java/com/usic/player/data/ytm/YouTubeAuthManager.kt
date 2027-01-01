package com.usic.player.data.ytm

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Coordinates real YouTube Music session authentication, encrypted persistence,
 * live session verification, confirmed expiration handling, and full sign-out cleanup.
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
        onSessionSuspectedExpired = { snapshot, reason ->
            expiryCoordinator.confirmIfSuspected(snapshot, reason)
        },
        appContext = appContext,
    )

    private val expiryCoordinator = SessionExpiryCoordinator(
        activeCredentialsProvider = { activeCredentials },
        verifyAccountMenu = { creds -> client.verifyAccountWithOutcome(overrideCredentials = creds) },
        onRefreshAuthenticated = { creds, profile, verifiedAtMs ->
            val updated = creds.copy(lastVerifiedMs = verifiedAtMs, profile = profile)
            activeCredentials = updated
            vault.save(updated)
            _authStatus.value = YtmAuthStatus.Authenticated(account = profile, lastVerifiedMs = verifiedAtMs)
        },
        onConfirmedExpiry = { profile, reason ->
            applyConfirmedExpiry(profile, reason)
        },
        onTransientRestoreFailure = { creds, message ->
            val profile = creds.profile
            _authStatus.value = if (profile != null) {
                YtmAuthStatus.Authenticated(account = profile, lastVerifiedMs = creds.lastVerifiedMs)
            } else {
                YtmAuthStatus.Error(message)
            }
        },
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
                expiryCoordinator.resetExpiredMarker()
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
        return try {
            expiryCoordinator.verifySessionWithConfirmation(creds, isInitialRestore = isInitialRestore)
        } catch (ce: CancellationException) {
            if (_authStatus.value is YtmAuthStatus.Checking) {
                val profile = creds.profile
                _authStatus.value = if (profile != null) {
                    YtmAuthStatus.Authenticated(
                        account = profile,
                        lastVerifiedMs = creds.lastVerifiedMs,
                    )
                } else {
                    YtmAuthStatus.SignedOut
                }
            }
            throw ce
        }
    }

    private suspend fun applyConfirmedExpiry(
        profile: YtmAccountProfile?,
        reason: String,
    ) {
        activeCredentials = null
        vault.clear()
        client.clearStreamCache()
        runCatching { client.invalidatePoTokenAttestation() }
        _authStatus.value = YtmAuthStatus.Expired(account = profile, reason = reason)
    }

    suspend fun signOut() {
        expiryCoordinator.resetExpiredMarker()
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

/**
 * Confirms suspected session expiry against `account/account_menu`:
 * - Only explicit account-menu rejections trigger global expiry.
 * - Retries once after [retryDelayMs] (~1s) before confirming.
 * - Ignores HTML 403 address-block responses and network/5xx/transient errors.
 * - Aborts if the cookie/session snapshot changed before or during confirmation.
 */
internal class SessionExpiryCoordinator(
    private val activeCredentialsProvider: () -> YtmSessionCredentials?,
    private val verifyAccountMenu: suspend (YtmSessionCredentials) -> AccountVerifyOutcome,
    private val onRefreshAuthenticated: (YtmSessionCredentials, YtmAccountProfile, Long) -> Unit,
    private val onConfirmedExpiry: suspend (YtmAccountProfile?, String) -> Unit,
    private val onTransientRestoreFailure: (YtmSessionCredentials, String) -> Unit = { _, _ -> },
    private val retryDelayMs: Long = 1_000L,
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) },
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private val mutex = Mutex()

    @Volatile
    private var lastConfirmedExpiredSnapshot: SanitizedSession? = null

    fun resetExpiredMarker() {
        lastConfirmedExpiredSnapshot = null
    }

    suspend fun confirmIfSuspected(
        snapshotCreds: YtmSessionCredentials?,
        reason: String,
    ): Boolean = mutex.withLock {
        val expectedSnapshot = YouTubeCookieUtils.sanitizeSessionCredentials(snapshotCreds)
            ?: return@withLock false
        val current = activeCredentialsProvider()
        if (!YouTubeCookieUtils.sameSessionSnapshot(snapshotCreds, current)) {
            return@withLock lastConfirmedExpiredSnapshot == expectedSnapshot && current == null
        }
        val targetCreds = current ?: snapshotCreds ?: return@withLock false
        verifyWithRetryLocked(
            creds = targetCreds,
            expectedSnapshot = expectedSnapshot,
            expiryReason = reason,
            reportTransient = false,
        ) == true
    }

    suspend fun verifySessionWithConfirmation(
        creds: YtmSessionCredentials,
        isInitialRestore: Boolean,
    ): Boolean = mutex.withLock {
        val expectedSnapshot = YouTubeCookieUtils.sanitizeSessionCredentials(creds)
            ?: return@withLock false
        if (!YouTubeCookieUtils.sameSessionSnapshot(creds, activeCredentialsProvider())) {
            return@withLock false
        }
        val expiredConfirmed = verifyWithRetryLocked(
            creds = creds,
            expectedSnapshot = expectedSnapshot,
            expiryReason = "Your YouTube Music session expired. Please sign in again.",
            reportTransient = true,
        )
        expiredConfirmed == false
    }

    /**
     * Returns `true` when session expiry is confirmed and applied, `false` when the session is
     * valid, or `null` when inconclusive (transient/network/5xx/HTML-block) or snapshot changed.
     */
    private suspend fun verifyWithRetryLocked(
        creds: YtmSessionCredentials,
        expectedSnapshot: SanitizedSession,
        expiryReason: String,
        reportTransient: Boolean,
    ): Boolean? {
        when (val first = verifyAccountMenu(creds)) {
            is AccountVerifyOutcome.Valid -> {
                if (YouTubeCookieUtils.sameSessionSnapshot(creds, activeCredentialsProvider())) {
                    lastConfirmedExpiredSnapshot = null
                    onRefreshAuthenticated(creds, first.profile, nowMs())
                }
                return false
            }
            is AccountVerifyOutcome.TransientFailure -> {
                if (reportTransient && YouTubeCookieUtils.sameSessionSnapshot(creds, activeCredentialsProvider())) {
                    onTransientRestoreFailure(creds, first.message)
                }
                return null
            }
            is AccountVerifyOutcome.Rejected -> {
                if (retryDelayMs > 0L) {
                    delayFn(retryDelayMs)
                }
                if (!YouTubeCookieUtils.sameSessionSnapshot(creds, activeCredentialsProvider())) {
                    return null
                }
                return when (val second = verifyAccountMenu(creds)) {
                    is AccountVerifyOutcome.Valid -> {
                        if (YouTubeCookieUtils.sameSessionSnapshot(creds, activeCredentialsProvider())) {
                            lastConfirmedExpiredSnapshot = null
                            onRefreshAuthenticated(creds, second.profile, nowMs())
                        }
                        false
                    }
                    is AccountVerifyOutcome.TransientFailure -> {
                        if (reportTransient && YouTubeCookieUtils.sameSessionSnapshot(creds, activeCredentialsProvider())) {
                            onTransientRestoreFailure(creds, second.message)
                        }
                        null
                    }
                    is AccountVerifyOutcome.Rejected -> {
                        if (!YouTubeCookieUtils.sameSessionSnapshot(creds, activeCredentialsProvider())) {
                            return null
                        }
                        lastConfirmedExpiredSnapshot = expectedSnapshot
                        val profile = activeCredentialsProvider()?.profile ?: creds.profile
                        onConfirmedExpiry(profile, expiryReason.ifBlank { second.reason })
                        true
                    }
                }
            }
        }
    }
}
