package com.usic.player.data.ytm

import com.usic.player.data.AppHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Dedicated YouTube Music InnerTube HTTP client supporting authenticated
 * account/library calls, search, browse (artist/album/playlist), home feed,
 * and multi-client adaptive audio stream resolution with bounded retries.
 */
class YouTubeMusicClient(
    private val credentialsProvider: () -> YtmSessionCredentials?,
    private val onSessionExpired: (String) -> Unit,
    val streamCache: StreamUrlCache = StreamUrlCache(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private data class InnerTubeProfile(
        val name: String,
        val clientName: String,
        val clientVersion: String,
        val headerId: String,
        val userAgent: String,
        val host: String,
        val extraFields: Map<String, Any> = emptyMap(),
        val sendCookies: Boolean = true,
    )

    private val webRemixProfile = InnerTubeProfile(
        name = "WEB_REMIX",
        clientName = "WEB_REMIX",
        clientVersion = "1.20250303.01.00",
        headerId = "67",
        userAgent = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
        host = "https://music.youtube.com",
        sendCookies = true,
    )

    private val playerProfiles = listOf(
        InnerTubeProfile(
            name = "IOS",
            clientName = "IOS",
            clientVersion = "20.10.4",
            headerId = "5",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
            host = "https://www.youtube.com",
            extraFields = mapOf(
                "deviceMake" to "Apple",
                "deviceModel" to "iPhone16,2",
                "osName" to "iPhone",
                "osVersion" to "18.3.2.22D82",
            ),
            sendCookies = false,
        ),
        InnerTubeProfile(
            name = "ANDROID_VR",
            clientName = "ANDROID_VR",
            clientVersion = "1.62.27",
            headerId = "28",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            host = "https://www.youtube.com",
            extraFields = mapOf(
                "deviceMake" to "Oculus",
                "deviceModel" to "Quest 3",
                "osName" to "Android",
                "osVersion" to "12L",
                "androidSdkVersion" to 32,
            ),
            sendCookies = false,
        ),
        webRemixProfile,
    )

    private data class HttpResult(
        val code: Int,
        val body: String?,
        val errorMessage: String? = null,
    )

    private fun buildContextJson(profile: InnerTubeProfile, visitorData: String?): JsonObject =
        buildJsonObject {
            putJsonObject("client") {
                put("clientName", profile.clientName)
                put("clientVersion", profile.clientVersion)
                put("hl", "en")
                put("gl", "US")
                if (!visitorData.isNullOrBlank()) {
                    put("visitorData", visitorData)
                }
                profile.extraFields.forEach { (k, v) ->
                    when (v) {
                        is String -> put(k, v)
                        is Int -> put(k, v)
                        is Boolean -> put(k, v)
                    }
                }
            }
        }

    private suspend fun postInnerTube(
        endpoint: String,
        bodyPayload: Map<String, Any>,
        profile: InnerTubeProfile = webRemixProfile,
        requireAuth: Boolean = false,
        overrideCredentials: YtmSessionCredentials? = null,
        maxRetries: Int = 2,
    ): HttpResult = withContext(Dispatchers.IO) {
        val creds = overrideCredentials ?: credentialsProvider()
        if (requireAuth && (creds == null || !creds.hasRequiredCookies())) {
            return@withContext HttpResult(401, null, "Authentication required")
        }

        val jsonBody = buildJsonObject {
            put("context", buildContextJson(profile, creds?.visitorData))
            bodyPayload.forEach { (k, v) ->
                when (v) {
                    is String -> put(k, v)
                    is Int -> put(k, v)
                    is Boolean -> put(k, v)
                }
            }
        }.toString()

        val url = "${profile.host}/youtubei/v1/$endpoint?prettyPrint=false"
        var lastError: String? = null

        for (attempt in 0..maxRetries) {
            if (attempt > 0) {
                delay(350L * attempt * attempt)
            }
            val reqBuilder = Request.Builder()
                .url(url)
                .post(jsonBody.toRequestBody(jsonMediaType))
                .header("User-Agent", profile.userAgent)
                .header("Content-Type", "application/json")
                .header("X-YouTube-Client-Name", profile.headerId)
                .header("X-YouTube-Client-Version", profile.clientVersion)
                .header("Origin", profile.host)
                .header("Referer", "${profile.host}/")

            if (creds != null && profile.sendCookies && creds.hasRequiredCookies()) {
                val safeCookieHeader = YouTubeCookieUtils.sanitizeCookiesForRequest(creds.cookies)
                if (safeCookieHeader.isNotEmpty()) {
                    reqBuilder.header("Cookie", safeCookieHeader)
                }
                val sapisid = creds.sapisid
                if (!sapisid.isNullOrBlank()) {
                    reqBuilder.header(
                        "Authorization",
                        YouTubeCookieUtils.buildSapisidHash(sapisid, origin = profile.host),
                    )
                    reqBuilder.header("X-Goog-AuthUser", "0")
                }
                if (!creds.visitorData.isNullOrBlank()) {
                    reqBuilder.header("X-Goog-Visitor-Id", creds.visitorData)
                }
            }

            try {
                AppHttpClient.client.newCall(reqBuilder.build()).execute().use { res ->
                    val responseBody = res.body?.string()
                    if (res.isSuccessful && responseBody != null) {
                        if (requireAuth && InnerTubeParser.isLoginRequired(responseBody)) {
                            onSessionExpired("Your YouTube Music session has expired. Please sign in again.")
                            return@withContext HttpResult(401, responseBody, "Session expired")
                        }
                        return@withContext HttpResult(res.code, responseBody)
                    }
                    if (res.code == 401 || res.code == 403) {
                        if (requireAuth) {
                            onSessionExpired("Your YouTube Music session is no longer valid. Please sign in again.")
                        }
                        return@withContext HttpResult(res.code, responseBody, "HTTP ${res.code}")
                    }
                    if (res.code in 500..599 && attempt < maxRetries) {
                        lastError = "Server error (${res.code})"
                    } else {
                        return@withContext HttpResult(res.code, responseBody, "HTTP ${res.code}")
                    }
                }
            } catch (ex: IOException) {
                lastError = ex.message ?: "Network error"
                if (attempt >= maxRetries) {
                    return@withContext HttpResult(-1, null, lastError)
                }
            } catch (ex: Exception) {
                return@withContext HttpResult(-1, null, ex.message ?: "Unexpected error")
            }
        }
        HttpResult(-1, null, lastError ?: "Request failed")
    }

    /** Verifies whether the supplied (or stored) session cookies are live and returns the real profile. */
    suspend fun verifyAccount(overrideCredentials: YtmSessionCredentials? = null): Result<YtmAccountProfile> {
        val creds = overrideCredentials ?: credentialsProvider()
        if (creds == null || !creds.hasRequiredCookies()) {
            return Result.failure(IllegalStateException("Missing YouTube Music session cookies."))
        }
        val res = postInnerTube(
            endpoint = "account/account_menu",
            bodyPayload = emptyMap(),
            profile = webRemixProfile,
            requireAuth = false,
            overrideCredentials = creds,
            maxRetries = 1,
        )
        if (res.code == 401 || res.code == 403) {
            return Result.failure(SecurityException("Session rejected by YouTube Music (HTTP ${res.code})."))
        }
        val body = res.body
            ?: return Result.failure(IOException(res.errorMessage ?: "Could not reach YouTube Music."))
        if (InnerTubeParser.isLoginRequired(body)) {
            return Result.failure(SecurityException("YouTube Music reported the session is signed out or expired."))
        }
        val profile = InnerTubeParser.parseAccountMenu(body)
            ?: return Result.failure(IllegalStateException("Could not verify Google account profile on YouTube Music."))
        return Result.success(profile)
    }

    suspend fun search(
        query: String,
        filter: YtmSearchFilter = YtmSearchFilter.ALL,
    ): YtmSearchResults {
        val clean = query.trim()
        if (clean.isEmpty()) return YtmSearchResults()
        val payload = buildMap<String, Any> {
            put("query", clean)
            filter.innerTubeParams?.let { put("params", it) }
        }
        val res = postInnerTube(
            endpoint = "search",
            bodyPayload = payload,
            profile = webRemixProfile,
            requireAuth = false,
        )
        val body = res.body ?: return YtmSearchResults(
            error = res.errorMessage ?: "Could not search YouTube Music.",
        )
        return InnerTubeParser.parseSearchResults(body)
    }

    suspend fun fetchHome(): YtmHomeData {
        val res = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf("browseId" to "FEmusic_home"),
            profile = webRemixProfile,
            requireAuth = false,
        )
        val body = res.body ?: return YtmHomeData(
            error = res.errorMessage ?: "Could not load YouTube Music home shelves.",
        )
        val parsed = InnerTubeParser.parseHomeFeed(body)
        return if (parsed.shelves.isEmpty() && parsed.quickPicks.isEmpty() && parsed.playlists.isEmpty()) {
            parsed.copy(error = "YouTube Music returned no home shelves right now.")
        } else parsed
    }

    suspend fun fetchExplore(): YtmExploreData {
        val res = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf("browseId" to "FEmusic_explore"),
            profile = webRemixProfile,
            requireAuth = false,
        )
        val body = res.body ?: return YtmExploreData(
            error = res.errorMessage ?: "Could not load YouTube Music explore shelves.",
        )
        val parsed = InnerTubeParser.parseExploreFeed(body)
        return if (parsed.shelves.isEmpty() && parsed.moodCategories.isEmpty()) {
            parsed.copy(error = "YouTube Music returned no explore shelves right now.")
        } else parsed
    }

    suspend fun fetchMoodShelves(browseId: String, params: String): Result<List<YtmShelf>> {
        val res = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf(
                "browseId" to browseId.ifBlank { "FEmusic_moods_and_genres_category" },
                "params" to params,
            ),
            profile = webRemixProfile,
            requireAuth = false,
        )
        val body = res.body
            ?: return Result.failure(IOException(res.errorMessage ?: "Could not load YouTube Music mood shelves."))
        return runCatching {
            val root = InnerTubeParser.json.parseToJsonElement(body).let { it as? kotlinx.serialization.json.JsonObject }
                ?: return@runCatching emptyList()
            InnerTubeParser.parseShelves(root, prefix = "mood")
        }
    }

    suspend fun fetchBrowseDetail(browseId: String): Result<YtmBrowseDetail> {
        if (browseId.isBlank()) return Result.failure(IllegalArgumentException("Empty browseId"))
        val res = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf("browseId" to browseId),
            profile = webRemixProfile,
            requireAuth = false,
        )
        val body = res.body
            ?: return Result.failure(IOException(res.errorMessage ?: "Failed to load YouTube Music item."))
        return Result.success(InnerTubeParser.parseBrowseDetail(browseId, body))
    }

    suspend fun fetchLibrary(): YtmLibraryData = coroutineScope {
        val creds = credentialsProvider()
        if (creds == null || !creds.hasRequiredCookies()) {
            return@coroutineScope YtmLibraryData(
                authExpired = true,
                error = "Sign in to YouTube Music to sync your library.",
            )
        }
        val playlistsDef = async {
            postInnerTube("browse", mapOf("browseId" to "FEmusic_liked_playlists"), requireAuth = true)
        }
        val likedDef = async {
            postInnerTube("browse", mapOf("browseId" to "FEmusic_liked_videos"), requireAuth = true)
        }
        val artistsDef = async {
            postInnerTube("browse", mapOf("browseId" to "FEmusic_library_corpus_track_artists"), requireAuth = true)
        }
        val albumsDef = async {
            postInnerTube("browse", mapOf("browseId" to "FEmusic_liked_albums"), requireAuth = true)
        }

        val plRes = playlistsDef.await()
        val lkRes = likedDef.await()
        val arRes = artistsDef.await()
        val alRes = albumsDef.await()

        val authExpired = listOf(plRes, lkRes, arRes, alRes).any { it.code == 401 || it.code == 403 }
        if (authExpired) {
            return@coroutineScope YtmLibraryData(
                authExpired = true,
                error = "Your YouTube Music session expired. Please sign in again.",
            )
        }

        val allFailed = listOf(plRes, lkRes, arRes, alRes).all { it.body == null }
        if (allFailed) {
            return@coroutineScope YtmLibraryData(
                error = plRes.errorMessage ?: "Could not sync YouTube Music library right now.",
            )
        }

        YtmLibraryData(
            playlists = plRes.body?.let { InnerTubeParser.parseLibraryPlaylists(it) }.orEmpty(),
            likedSongs = lkRes.body?.let { InnerTubeParser.parseLibraryTracks(it) }.orEmpty(),
            artists = arRes.body?.let { InnerTubeParser.parseLibraryArtists(it) }.orEmpty(),
            albums = alRes.body?.let { InnerTubeParser.parseLibraryAlbums(it) }.orEmpty(),
            lastSyncedMs = System.currentTimeMillis(),
        )
    }

    /**
     * Resolves a playable HTTPS audio URL for a YouTube Music `videoId`.
     * Uses [StreamUrlCache] unless [forceRefresh] is true, and falls back across
     * multiple InnerTube client profiles to find a direct audio-only format.
     */
    suspend fun resolveAudioStream(
        videoId: String,
        forceRefresh: Boolean = false,
    ): StreamResolutionResult {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) {
            return StreamResolutionResult.Error(
                reason = "EMPTY_VIDEO_ID",
                userMessage = "Invalid YouTube Music track ID.",
            )
        }

        if (!forceRefresh) {
            streamCache.get(cleanId)?.let { cached ->
                return StreamResolutionResult.Success(cached)
            }
        } else {
            streamCache.invalidate(cleanId)
        }

        var lastError: StreamResolutionResult.Error? = null

        for (profile in playerProfiles) {
            val res = postInnerTube(
                endpoint = "player",
                bodyPayload = mapOf(
                    "videoId" to cleanId,
                    "contentCheckOk" to true,
                    "racyCheckOk" to true,
                ),
                profile = profile,
                requireAuth = false,
                maxRetries = 1,
            )
            val body = res.body
            if (body == null) {
                lastError = StreamResolutionResult.Error(
                    reason = res.errorMessage ?: "NETWORK_ERROR",
                    userMessage = "Could not reach YouTube Music to resolve this stream.",
                    retryable = true,
                )
                continue
            }

            when (val parsed = InnerTubeParser.parsePlayerStream(cleanId, body, profile.name)) {
                is StreamResolutionResult.Success -> {
                    val enriched = parsed.stream.copy(
                        requestHeaders = mapOf("User-Agent" to profile.userAgent),
                    )
                    streamCache.put(enriched)
                    return StreamResolutionResult.Success(enriched)
                }
                is StreamResolutionResult.Error -> {
                    lastError = parsed
                    // If the video explicitly requires sign-in and we haven't tried WEB_REMIX yet, keep going.
                    if (!parsed.retryable && profile == webRemixProfile) {
                        return parsed
                    }
                }
            }
        }

        return lastError ?: StreamResolutionResult.Error(
            reason = "UNRESOLVED",
            userMessage = "Could not resolve a playable audio stream for this track.",
            retryable = true,
        )
    }

    fun getStreamCacheSize(): Int = streamCache.size()
    fun clearStreamCache(): Int = streamCache.clear()
}
