package com.usic.player.data.ytm

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class SessionExpiryAndFallbackTest {

    private val sampleCredentials = YtmSessionCredentials(
        cookieHeader = "SID=sid_1; SAPISID=sapi_1",
        visitorData = "visitor_1",
        dataSyncId = "sync_1",
        profile = YtmAccountProfile(displayName = "Alex"),
    )

    private val refreshedCredentials = YtmSessionCredentials(
        cookieHeader = "SID=sid_2; SAPISID=sapi_2",
        visitorData = "visitor_2",
        dataSyncId = "sync_2",
        profile = YtmAccountProfile(displayName = "Alex New"),
    )

    private fun buildMockHttpClient(
        handler: (Request) -> Response,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain -> handler(chain.request()) }
        .build()

    private fun jsonResponse(
        request: Request,
        code: Int,
        body: String,
    ): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("HTTP $code")
        .header("Content-Type", "application/json; charset=utf-8")
        .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
        .build()

    private fun htmlResponse(
        request: Request,
        code: Int,
        body: String,
    ): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("HTTP $code")
        .header("Content-Type", "text/html; charset=utf-8")
        .body(body.toResponseBody("text/html; charset=utf-8".toMediaType()))
        .build()

    private fun validAccountMenuJson(name: String = "Alex"): String = """
        {
          "responseContext": {"mainAppWebResponseContext": {"loggedOut": false}},
          "actions": [{
            "openPopupAction": {
              "popup": {
                "multiPageMenuRenderer": {
                  "header": {
                    "activeAccountHeaderRenderer": {
                      "accountName": {"runs": [{"text": "$name"}]}
                    }
                  }
                }
              }
            }
          }]
        }
    """.trimIndent()

    @Test
    fun anonymousFallbackLoginRequiredDoesNotRequireAuthOrOverrideOtherErrors() = runBlocking {
        val mockHttp = buildMockHttpClient { req ->
            val clientName = req.header("X-YouTube-Client-Name")
            when (clientName) {
                "28", "5" -> {
                    // ANDROID_VR (28) & IOS (5) are anonymous and receive LOGIN_REQUIRED
                    assertNull(req.header("Cookie"))
                    jsonResponse(
                        req,
                        200,
                        """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}""",
                    )
                }
                "21" -> {
                    // ANDROID_MUSIC (21) sends cookies and receives UNPLAYABLE for this specific song
                    assertTrue(!req.header("Cookie").isNullOrBlank())
                    jsonResponse(
                        req,
                        200,
                        """{"playabilityStatus":{"status":"UNPLAYABLE","reason":"Song is not available in your region"}}""",
                    )
                }
                else -> jsonResponse(req, 500, "{}")
            }
        }

        val suspicionCalls = AtomicInteger(0)
        val client = YouTubeMusicClient(
            credentialsProvider = { sampleCredentials },
            onSessionSuspectedExpired = { _, _ ->
                suspicionCalls.incrementAndGet()
                true
            },
            httpClient = mockHttp,
        )

        val result = client.resolveAudioStreamFallback("vid_region_blocked")
        assertTrue(result is StreamResolutionResult.Error)
        val err = result as StreamResolutionResult.Error
        assertFalse(err.requiresAuth)
        assertEquals("Song is not available in your region", err.reason)
        assertEquals(0, suspicionCalls.get())
    }

    @Test
    fun playbackResolutionFailureNeverExpiresGlobalSession() {
        val authFailure = StreamResolutionResult.Error(
            reason = "LOGIN_REQUIRED",
            userMessage = "Sign in to YouTube Music to stream this track.",
            requiresAuth = true,
            retryable = false,
        )
        val outcomeWithSkip = handleTrackResolutionError(
            error = authFailure,
            autoSkipOnError = true,
            isRefresh = false,
            consecutiveAutoSkips = 0,
        )
        assertFalse(outcomeWithSkip.expiresGlobalSession)
        assertTrue(outcomeWithSkip.shouldAutoSkip)
        assertEquals("Sign in to YouTube Music to stream this track.", outcomeWithSkip.notice)

        val outcomeAtCap = handleTrackResolutionError(
            error = authFailure,
            autoSkipOnError = true,
            isRefresh = false,
            consecutiveAutoSkips = 5,
        )
        assertFalse(outcomeAtCap.expiresGlobalSession)
        assertFalse(outcomeAtCap.shouldAutoSkip)
    }

    @Test
    fun coordinatorConfirmsExpiryOnlyAfterRetryWithUnchangedSnapshotAndCleansUp() = runBlocking {
        var currentCreds: YtmSessionCredentials? = sampleCredentials
        var vaultCleared = false
        var streamCacheCleared = false
        var poTokenInvalidated = false
        var confirmedReason: String? = null
        val delays = mutableListOf<Long>()
        val accountMenuCalls = AtomicInteger(0)

        val coordinator = SessionExpiryCoordinator(
            activeCredentialsProvider = { currentCreds },
            verifyAccountMenu = {
                accountMenuCalls.incrementAndGet()
                AccountVerifyOutcome.Rejected("Rejected", 401)
            },
            onRefreshAuthenticated = { _, _, _ -> },
            onConfirmedExpiry = { _, reason ->
                currentCreds = null
                vaultCleared = true
                streamCacheCleared = true
                poTokenInvalidated = true
                confirmedReason = reason
            },
            retryDelayMs = 1_000L,
            delayFn = { ms -> delays.add(ms) },
        )

        val expired = coordinator.confirmIfSuspected(sampleCredentials, "Session expired")
        assertTrue(expired)
        assertEquals(2, accountMenuCalls.get())
        assertEquals(listOf(1_000L), delays)
        assertNull(currentCreds)
        assertTrue(vaultCleared)
        assertTrue(streamCacheCleared)
        assertTrue(poTokenInvalidated)
        assertEquals("Session expired", confirmedReason)
    }

    @Test
    fun coordinatorDoesNotExpireOnRetryRecoveryOrHtmlOrNetworkOrSnapshotChange() = runBlocking {
        // 1) First call Rejected, second call after ~1s delay Valid -> does NOT expire
        var creds1: YtmSessionCredentials? = sampleCredentials
        var expiredCount = 0
        var refreshedCount = 0
        val attempts = AtomicInteger(0)
        val recoverCoordinator = SessionExpiryCoordinator(
            activeCredentialsProvider = { creds1 },
            verifyAccountMenu = {
                if (attempts.incrementAndGet() == 1) {
                    AccountVerifyOutcome.Rejected("Transient 401", 401)
                } else {
                    AccountVerifyOutcome.Valid(YtmAccountProfile(displayName = "Alex"))
                }
            },
            onRefreshAuthenticated = { _, _, _ -> refreshedCount++ },
            onConfirmedExpiry = { _, _ -> expiredCount++ },
            retryDelayMs = 1_000L,
            delayFn = { },
        )
        assertFalse(recoverCoordinator.confirmIfSuspected(sampleCredentials, "Expired?"))
        assertEquals(2, attempts.get())
        assertEquals(1, refreshedCount)
        assertEquals(0, expiredCount)

        // 2) Second attempt hits TransientFailure (network / 5xx / HTML 403 block) -> does NOT expire
        val transientAttempts = AtomicInteger(0)
        val transientCoordinator = SessionExpiryCoordinator(
            activeCredentialsProvider = { creds1 },
            verifyAccountMenu = {
                if (transientAttempts.incrementAndGet() == 1) {
                    AccountVerifyOutcome.Rejected("Blip", 401)
                } else {
                    AccountVerifyOutcome.TransientFailure("HTTP 503")
                }
            },
            onRefreshAuthenticated = { _, _, _ -> },
            onConfirmedExpiry = { _, _ -> expiredCount++ },
            retryDelayMs = 1_000L,
            delayFn = { },
        )
        assertFalse(transientCoordinator.confirmIfSuspected(sampleCredentials, "Expired?"))
        assertEquals(0, expiredCount)

        // 3) Snapshot changed during ~1s delay -> aborts and does NOT expire new session
        var changingCreds: YtmSessionCredentials? = sampleCredentials
        val changeCoordinator = SessionExpiryCoordinator(
            activeCredentialsProvider = { changingCreds },
            verifyAccountMenu = { AccountVerifyOutcome.Rejected("Old session dead", 401) },
            onRefreshAuthenticated = { _, _, _ -> },
            onConfirmedExpiry = { _, _ -> expiredCount++ },
            retryDelayMs = 1_000L,
            delayFn = {
                // User completes re-sign-in during confirmation window
                changingCreds = refreshedCredentials
            },
        )
        assertFalse(changeCoordinator.confirmIfSuspected(sampleCredentials, "Expired?"))
        assertEquals(0, expiredCount)
        assertEquals(refreshedCredentials, changingCreds)
    }

    @Test
    fun fetchLibraryConfirmsWithAccountMenuAndIgnoresHtml403AndSingle403WhenAccountValid() = runBlocking {
        var currentCreds: YtmSessionCredentials? = sampleCredentials
        val accountMenuCalls = AtomicInteger(0)

        lateinit var client: YouTubeMusicClient
        val coordinator = SessionExpiryCoordinator(
            activeCredentialsProvider = { currentCreds },
            verifyAccountMenu = { creds ->
                accountMenuCalls.incrementAndGet()
                client.verifyAccountWithOutcome(creds)
            },
            onRefreshAuthenticated = { _, _, _ -> },
            onConfirmedExpiry = { _, _ ->
                currentCreds = null
                client.clearStreamCache()
            },
            retryDelayMs = 1_000L,
            delayFn = { },
        )

        val playlistJson = """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "gridRenderer": {
                              "items": [{
                                "musicTwoRowItemRenderer": {
                                  "title": {"runs": [{"text": "Favorites"}]},
                                  "subtitle": {"runs": [{"text": "Playlist"}]},
                                  "navigationEndpoint": {"browseEndpoint": {"browseId": "VLPL_FAV"}}
                                }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val mockHttp = buildMockHttpClient { req ->
            val path = req.url.encodedPath
            val bodyStr = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
            when {
                path.endsWith("/account/account_menu") ->
                    jsonResponse(req, 200, validAccountMenuJson())
                bodyStr.contains("FEmusic_liked_playlists") ->
                    jsonResponse(req, 200, playlistJson)
                bodyStr.contains("FEmusic_liked_videos") ->
                    // HTML 403 address block should NOT trigger expiry or even count as auth rejection
                    htmlResponse(req, 403, "<!DOCTYPE html><html><title>Error 403</title></html>")
                bodyStr.contains("FEmusic_library_corpus_artists") ->
                    // Single non-HTML 403 that account_menu refutes must NOT expire the session
                    jsonResponse(req, 403, """{"error":{"code":403}}""")
                bodyStr.contains("FEmusic_liked_albums") ->
                    jsonResponse(req, 200, """{"contents":{}}""")
                bodyStr.contains("VLLM") ->
                    jsonResponse(req, 200, """{"contents":{}}""")
                else -> throw IOException("Unexpected request: $path")
            }
        }

        client = YouTubeMusicClient(
            credentialsProvider = { currentCreds },
            onSessionSuspectedExpired = { snapshot, reason ->
                coordinator.confirmIfSuspected(snapshot, reason)
            },
            httpClient = mockHttp,
        )

        val lib = client.fetchLibrary()
        assertFalse(lib.authExpired)
        assertTrue(lib.playlists.any { it.name == "Favorites" })
        assertTrue(accountMenuCalls.get() >= 1)
        assertEquals(sampleCredentials, currentCreds)
    }

    @Test
    fun fetchLibraryMarksAuthExpiredOnlyWhenAccountMenuConfirmsRejectionAndClearsState() = runBlocking {
        var currentCreds: YtmSessionCredentials? = sampleCredentials
        var expiryCleared = false
        val accountMenuCalls = AtomicInteger(0)

        lateinit var client: YouTubeMusicClient
        val coordinator = SessionExpiryCoordinator(
            activeCredentialsProvider = { currentCreds },
            verifyAccountMenu = { creds ->
                accountMenuCalls.incrementAndGet()
                client.verifyAccountWithOutcome(creds)
            },
            onRefreshAuthenticated = { _, _, _ -> },
            onConfirmedExpiry = { _, _ ->
                currentCreds = null
                client.clearStreamCache()
                expiryCleared = true
            },
            retryDelayMs = 1_000L,
            delayFn = { },
        )

        val mockHttp = buildMockHttpClient { req ->
            val path = req.url.encodedPath
            when {
                path.endsWith("/account/account_menu") ->
                    jsonResponse(
                        req,
                        200,
                        """{"responseContext":{"mainAppWebResponseContext":{"loggedOut":true}}}""",
                    )
                else ->
                    jsonResponse(req, 401, """{"error":{"code":401,"status":"UNAUTHENTICATED"}}""")
            }
        }

        client = YouTubeMusicClient(
            credentialsProvider = { currentCreds },
            onSessionSuspectedExpired = { snapshot, reason ->
                coordinator.confirmIfSuspected(snapshot, reason)
            },
            httpClient = mockHttp,
        )
        client.streamCache.put(
            ResolvedStream(
                videoId = "cached_1",
                audioUrl = "https://rr1.googlevideo.com/videoplayback",
                mimeType = "audio/mp4",
                bitrateBps = 128_000,
                durationMs = 180_000L,
                expiresAtMs = System.currentTimeMillis() + 600_000L,
                clientUsed = "IOS",
                qualityLabel = "YTM 128kbps",
            ),
        )

        val lib = client.fetchLibrary()
        assertTrue(lib.authExpired)
        assertTrue(expiryCleared)
        assertNull(currentCreds)
        assertEquals(0, client.getStreamCacheSize())
        assertTrue(accountMenuCalls.get() >= 2)
    }
}
