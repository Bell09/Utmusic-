package com.usic.player.data.ytm

import android.content.Context
import android.util.Log
import com.metrolist.innertubex.extraction.AudioQuality
import com.usic.player.data.AppHttpClient
import com.usic.player.data.OfflineMode
import com.usic.player.data.lyrics.ParsedDocument
import com.usic.player.data.lyrics.YouTubeLyricsApi
import com.usic.player.data.lyrics.YouTubeSubtitleLyricsProvider
import com.usic.player.data.lyrics.YouTubeTranscriptCue
import com.usic.player.model.Track
import com.metrolist.innertubex.models.YouTubeClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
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
    private val onSessionSuspectedExpired: suspend (YtmSessionCredentials?, String) -> Boolean = { _, _ -> false },
    val streamCache: StreamUrlCache = StreamUrlCache(),
    private val appContext: Context? = null,
    private val httpClient: okhttp3.OkHttpClient = AppHttpClient.client,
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
        val sendOriginHeaders: Boolean = true,
    )

    private val webRemixProfile = InnerTubeProfile(
        name = "WEB_REMIX",
        clientName = "WEB_REMIX",
        clientVersion = "1.20250303.01.00",
        headerId = "67",
        userAgent = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
        host = "https://music.youtube.com",
        sendCookies = true,
        sendOriginHeaders = true,
    )

    /** ANDROID_MUSIC profile used for official timed-lyrics browse requests and authenticated stream fallback. */
    private val androidMusicProfile = InnerTubeProfile(
        name = "ANDROID_MUSIC",
        clientName = "ANDROID_MUSIC",
        clientVersion = "8.25.52",
        headerId = "21",
        userAgent = "com.google.android.apps.youtube.music/8.25.52 (Linux; U; Android 14) gzip",
        host = "https://music.youtube.com",
        sendCookies = true,
        sendOriginHeaders = false,
        extraFields = mapOf("androidSdkVersion" to 34),
    )

    private val androidVrProfile = InnerTubeProfile(
        name = "ANDROID_VR",
        clientName = "ANDROID_VR",
        clientVersion = "1.61.48",
        headerId = "28",
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 14; en_US; Quest 3; Build/UP1A.231005.007.A1; Cronet/132.0.6834.83)",
        host = "https://www.youtube.com",
        sendCookies = false,
        sendOriginHeaders = false,
        extraFields = mapOf(
            "androidSdkVersion" to 34,
            "osName" to "Android",
            "osVersion" to "14",
            "deviceMake" to "Oculus",
            "deviceModel" to "Quest 3",
        ),
    )

    private val iosPlayerProfile = InnerTubeProfile(
        name = "IOS",
        clientName = "IOS",
        clientVersion = "20.10.4",
        headerId = "5",
        userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
        host = "https://www.youtube.com",
        sendCookies = false,
        sendOriginHeaders = false,
        extraFields = mapOf(
            "deviceMake" to "Apple",
            "deviceModel" to "iPhone16,2",
            "osName" to "iPhone",
            "osVersion" to "18.3.2.22D82",
        ),
    )

    private val streamsLazy = lazy {
        val context = appContext?.applicationContext
            ?: error("Android application context is required to resolve streams.")
        InnerTubeXStreams(context, credentialsProvider)
    }
    private val streams by streamsLazy

    private data class HttpResult(
        val code: Int,
        val body: String?,
        val errorMessage: String? = null,
        val isHtmlBlocked: Boolean = false,
        val sessionExpiryConfirmed: Boolean = false,
    )

    private fun buildContextJson(
        profile: InnerTubeProfile,
        visitorData: String?,
        regionCode: String = "US",
    ): JsonObject =
        buildJsonObject {
            putJsonObject("client") {
                put("clientName", profile.clientName)
                put("clientVersion", profile.clientVersion)
                put("hl", "en")
                put("gl", InnerTubeParser.normalizeCountryGl(regionCode))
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
        regionCode: String = "US",
    ): HttpResult = withContext(Dispatchers.IO) {
        val creds = overrideCredentials ?: credentialsProvider()
        if (requireAuth && (creds == null || !creds.hasRequiredCookies())) {
            return@withContext HttpResult(401, null, "Authentication required")
        }

        val jsonBody = buildJsonObject {
            put("context", buildContextJson(profile, if (profile.sendCookies) creds?.visitorData else null, regionCode))
            bodyPayload.forEach { (k, v) ->
                when (v) {
                    is String -> put(k, v)
                    is Int -> put(k, v)
                    is Boolean -> put(k, v)
                    is JsonElement -> put(k, v)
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
            if (profile.sendOriginHeaders) {
                reqBuilder.header("Origin", profile.host)
                reqBuilder.header("Referer", "${profile.host}/")
            }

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

            val sendsAuth = profile.sendCookies && creds != null && creds.hasRequiredCookies()

            try {
                httpClient.newCall(reqBuilder.build()).execute().use { res ->
                    val responseBody = res.body?.string()
                    val contentType = res.header("Content-Type")
                    if (res.isSuccessful && responseBody != null) {
                        if (requireAuth && sendsAuth && endpoint != "account/account_menu" &&
                            InnerTubeParser.isYouTubeLoggedOut(responseBody)
                        ) {
                            val confirmed = onSessionSuspectedExpired(
                                creds,
                                "Your YouTube Music session has expired. Please sign in again.",
                            )
                            return@withContext HttpResult(
                                code = 401,
                                body = responseBody,
                                errorMessage = if (confirmed) "Session expired" else "Logged-out response unconfirmed",
                                sessionExpiryConfirmed = confirmed,
                            )
                        }
                        return@withContext HttpResult(res.code, responseBody)
                    }
                    val htmlBlock = res.code == 403 && InnerTubeParser.isHtmlErrorResponse(contentType, responseBody)
                    if (res.code == 401 || res.code == 403) {
                        if (htmlBlock) {
                            return@withContext HttpResult(
                                code = res.code,
                                body = responseBody,
                                errorMessage = "HTTP ${res.code}",
                                isHtmlBlocked = true,
                            )
                        }
                        val confirmed = if (requireAuth && sendsAuth && endpoint != "account/account_menu") {
                            onSessionSuspectedExpired(
                                creds,
                                "Your YouTube Music session is no longer valid. Please sign in again.",
                            )
                        } else {
                            false
                        }
                        return@withContext HttpResult(
                            code = res.code,
                            body = responseBody,
                            errorMessage = "HTTP ${res.code}",
                            sessionExpiryConfirmed = confirmed,
                        )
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

    /** Calls `account/account_menu` and classifies the outcome into valid, rejected, or transient failure. */
    suspend fun verifyAccountWithOutcome(
        overrideCredentials: YtmSessionCredentials? = null,
    ): AccountVerifyOutcome {
        val creds = overrideCredentials ?: credentialsProvider()
        if (creds == null || !creds.hasRequiredCookies()) {
            return AccountVerifyOutcome.TransientFailure("Missing YouTube Music session cookies.")
        }
        val res = postInnerTube(
            endpoint = "account/account_menu",
            bodyPayload = emptyMap(),
            profile = webRemixProfile,
            requireAuth = false,
            overrideCredentials = creds,
            maxRetries = 1,
        )
        if (res.isHtmlBlocked) {
            return AccountVerifyOutcome.TransientFailure(
                "YouTube Music returned an HTML block page (HTTP ${res.code}).",
            )
        }
        if (res.code == 401 || res.code == 403) {
            return AccountVerifyOutcome.Rejected(
                reason = "Session rejected by YouTube Music (HTTP ${res.code}).",
                code = res.code,
            )
        }
        if (res.code == -1 || res.code == 408 || res.code == 425 || res.code == 429 || res.code in 500..599) {
            return AccountVerifyOutcome.TransientFailure(res.errorMessage ?: "HTTP ${res.code}")
        }
        val body = res.body
            ?: return AccountVerifyOutcome.TransientFailure(res.errorMessage ?: "Could not reach YouTube Music.")
        if (InnerTubeParser.isHtmlErrorResponse(null, body)) {
            return AccountVerifyOutcome.TransientFailure("YouTube Music returned an HTML error response.")
        }
        if (InnerTubeParser.isYouTubeLoggedOut(body) || InnerTubeParser.hasUnauthenticatedJsonError(body)) {
            return AccountVerifyOutcome.Rejected(
                reason = "YouTube Music reported the session is signed out or expired.",
                code = 401,
            )
        }
        val profile = InnerTubeParser.parseAccountMenu(body)
            ?: return AccountVerifyOutcome.TransientFailure("Could not verify Google account profile on YouTube Music.")
        return AccountVerifyOutcome.Valid(profile)
    }

    /** Verifies whether the supplied (or stored) session cookies are live and returns the real profile. */
    suspend fun verifyAccount(overrideCredentials: YtmSessionCredentials? = null): Result<YtmAccountProfile> {
        val creds = overrideCredentials ?: credentialsProvider()
        if (creds == null || !creds.hasRequiredCookies()) {
            return Result.failure(IllegalStateException("Missing YouTube Music session cookies."))
        }
        return when (val outcome = verifyAccountWithOutcome(creds)) {
            is AccountVerifyOutcome.Valid -> Result.success(outcome.profile)
            is AccountVerifyOutcome.Rejected -> Result.failure(SecurityException(outcome.reason))
            is AccountVerifyOutcome.TransientFailure -> Result.failure(IOException(outcome.message, outcome.cause))
        }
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
        return InnerTubeParser.parseSearchResults(body, filter)
    }

    // ---------- Radio / mix queue (Phase B) ----------

    /** Starts a radio mix (`RDAMVM<videoId>`) and returns the parsed queue tracks. */
    suspend fun fetchRadio(videoId: String): Result<List<com.usic.player.model.Track>> {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty videoId"))
        val res = postInnerTube(
            endpoint = "next",
            bodyPayload = mapOf(
                "videoId" to cleanId,
                "playlistId" to "RDAMVM$cleanId",
            ),
            profile = webRemixProfile,
            requireAuth = false,
        )
        val body = res.body
            ?: return Result.failure(IOException(res.errorMessage ?: "Could not start YouTube Music radio."))
        val tracks = InnerTubeParser.parseRadioTracks(body)
        return if (tracks.isEmpty()) {
            Result.failure(IOException("YouTube Music returned no radio tracks."))
        } else {
            Result.success(tracks)
        }
    }

    // ---------- Search suggestions (Phase B) ----------

    /** Live query suggestions from `music/get_search_suggestions`. */
    suspend fun fetchSearchSuggestions(query: String): List<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val res = postInnerTube(
            endpoint = "music/get_search_suggestions",
            bodyPayload = mapOf("input" to clean),
            profile = webRemixProfile,
            requireAuth = false,
            maxRetries = 1,
        )
        val body = res.body ?: return emptyList()
        return InnerTubeParser.parseSearchSuggestions(body)
    }

    // ---------- Official timed lyrics (Phase B) ----------

    /**
     * Fetches official YouTube Music timed lyrics: `/next` resolves the `MPLYt…`
     * browse id, then an ANDROID_MUSIC `browse` returns `timedLyricsData` cue ranges.
     */
    suspend fun fetchYtmTimedLyrics(
        videoId: String,
        durationMs: Long,
    ): Result<List<com.usic.player.model.LyricLine>> {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty videoId"))
        val nextRes = postInnerTube(
            endpoint = "next",
            bodyPayload = mapOf("videoId" to cleanId),
            profile = webRemixProfile,
            requireAuth = false,
        )
        val nextBody = nextRes.body
            ?: return Result.failure(IOException(nextRes.errorMessage ?: "Could not reach YouTube Music."))
        val lyricsId = InnerTubeParser.extractLyricsBrowseId(nextBody)
            ?: return Result.failure(IOException("No official lyrics available for this track."))
        val browseRes = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf("browseId" to lyricsId),
            profile = androidMusicProfile,
            requireAuth = false,
        )
        val browseBody = browseRes.body
            ?: return Result.failure(IOException(browseRes.errorMessage ?: "Could not load official lyrics."))
        val lines = InnerTubeParser.parseYtmTimedLyrics(browseBody, durationMs)
            ?: return Result.failure(IOException("YouTube Music returned no lyrics content."))
        return Result.success(lines)
    }

    /** Fetches official YouTube Music lyrics as a parsed document (timed lines stay line-synced, plain fallback unsynced). */
    suspend fun fetchYtmLyricsDocument(
        videoId: String,
        durationMs: Long,
    ): Result<ParsedDocument> {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty videoId"))
        val nextRes = postInnerTube(
            endpoint = "next",
            bodyPayload = mapOf("videoId" to cleanId),
            profile = webRemixProfile,
            requireAuth = false,
        )
        val nextBody = nextRes.body
            ?: return Result.failure(IOException(nextRes.errorMessage ?: "Could not reach YouTube Music."))
        val lyricsId = InnerTubeParser.extractLyricsBrowseId(nextBody)
            ?: return Result.failure(IOException("No official lyrics available for this track."))
        val browseRes = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf("browseId" to lyricsId),
            profile = androidMusicProfile,
            requireAuth = false,
        )
        val browseBody = browseRes.body
            ?: return Result.failure(IOException(browseRes.errorMessage ?: "Could not load official lyrics."))
        val document = InnerTubeParser.parseYtmLyricsDocument(browseBody, durationMs)
            ?: return Result.failure(IOException("YouTube Music returned no lyrics content."))
        return Result.success(document)
    }

    private fun lyricsApi(): YouTubeLyricsApi {
        val bridge = streams
        return object : YouTubeLyricsApi {
            override suspend fun watchNext(videoId: String): JsonObject = bridge.lyricsWatchNextJson(videoId)

            override suspend fun browse(browseId: String): JsonObject = bridge.lyricsBrowseJson(browseId)

            override suspend fun browse(client: YouTubeClient, browseId: String): JsonObject =
                bridge.lyricsBrowseJson(client, browseId)

            override suspend fun player(videoId: String): JsonObject = bridge.lyricsPlayerJson(videoId)

            override suspend fun transcript(videoId: String): List<YouTubeTranscriptCue> =
                bridge.lyricsTranscriptCues(videoId).map { cue ->
                    YouTubeTranscriptCue(
                        text = cue.text,
                        startMs = cue.startMs,
                        durationMs = cue.durationMs,
                    )
                }

            override suspend fun getText(url: String): String = bridge.lyricsCaptionText(url)
        }
    }

    /** Fetches YouTube caption/transcript lyrics as a provider document. */
    suspend fun fetchSubtitleLyricsDocument(videoId: String): Result<ParsedDocument> {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty videoId"))
        if (appContext == null) return Result.failure(IllegalStateException("Android context is required for captions."))
        return try {
            val provider = YouTubeSubtitleLyricsProvider(
                youtubeLyricsApi = lyricsApi(),
                preferredLanguage = { java.util.Locale.getDefault().toLanguageTag() },
            )
            val document = provider.getLyricsDocument(cleanId)
                ?: return Result.failure(IOException("No caption or transcript lyrics returned."))
            Result.success(document)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    // ---------- Like / dislike voting (Phase B) ----------

    /**
     * Rates a video on YouTube Music while signed in.
     * [like] = true → like, false → dislike, null → remove rating.
     */
    suspend fun voteTrack(videoId: String, like: Boolean?): Result<Unit> {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty videoId"))
        val endpoint = when (like) {
            true -> "like/like"
            false -> "like/dislike"
            null -> "like/removelike"
        }
        val res = postInnerTube(
            endpoint = endpoint,
            bodyPayload = mapOf("target" to cleanId),
            profile = webRemixProfile,
            requireAuth = true,
            maxRetries = 1,
        )
        return if (res.code in 200..299) {
            Result.success(Unit)
        } else {
            Result.failure(IOException(res.errorMessage ?: "YouTube Music rejected the rating."))
        }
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
        val first = InnerTubeParser.parseHomeFeed(body, prefix = "home")
        val allShelves = first.shelves.toMutableList()
        val seenTitles = allShelves.mapTo(HashSet()) { it.title.trim().lowercase() }
        val allQuickPicks = first.quickPicks.toMutableList()
        val allTrending = first.trending.toMutableList()
        val allPlaylists = first.playlists.toMutableList()

        var token = InnerTubeParser.extractContinuationToken(body)
        var page = 1
        while (!token.isNullOrBlank() && page <= 2) {
            val nextRes = postInnerTube(
                endpoint = "browse",
                bodyPayload = mapOf("continuation" to token),
                profile = webRemixProfile,
                requireAuth = false,
            )
            val nextBody = nextRes.body ?: break
            val nextPage = InnerTubeParser.parseHomeFeed(nextBody, prefix = "home_p$page")
            nextPage.shelves.forEach { shelf ->
                if (seenTitles.add(shelf.title.trim().lowercase())) {
                    allShelves.add(shelf)
                }
            }
            allPlaylists.addAll(nextPage.playlists)
            if (allQuickPicks.isEmpty()) allQuickPicks.addAll(nextPage.quickPicks)
            if (allTrending.isEmpty()) allTrending.addAll(nextPage.trending)

            val nextToken = InnerTubeParser.extractContinuationToken(nextBody)
            if (nextToken == token) break
            token = nextToken
            page++
        }

        val uniqueTracks = allShelves.flatMap { it.tracks }.distinctBy { it.youtubeVideoId ?: it.id }
        val quickShelf = allShelves.firstOrNull {
            it.title.contains("quick pick", true) && it.tracks.isNotEmpty()
        }
        val trendingShelf = allShelves.firstOrNull {
            it.title.contains("trending", true) && it.tracks.isNotEmpty()
        }
        val merged = YtmHomeData(
            quickPicks = (quickShelf?.tracks ?: allQuickPicks).ifEmpty { uniqueTracks.take(16) }.take(16),
            trending = (trendingShelf?.tracks ?: allTrending).ifEmpty {
                uniqueTracks.drop(16).ifEmpty { uniqueTracks.take(12) }
            }.take(16),
            playlists = allPlaylists.distinctBy { it.id }.take(16),
            shelves = allShelves,
        )
        return if (merged.shelves.isEmpty() && merged.quickPicks.isEmpty() && merged.playlists.isEmpty()) {
            merged.copy(error = "YouTube Music returned no home shelves right now.")
        } else merged
    }

    suspend fun fetchExplore(countryCode: String = "ZZ"): YtmExploreData {
        val normalizedCountry = countryCode.trim().uppercase().ifBlank { "ZZ" }
        val res = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf("browseId" to "FEmusic_explore"),
            profile = webRemixProfile,
            requireAuth = false,
            regionCode = normalizedCountry,
        )
        val body = res.body ?: return YtmExploreData(
            countryCode = normalizedCountry,
            error = res.errorMessage ?: "Could not load YouTube Music explore shelves.",
        )
        val parsed = InnerTubeParser.parseExploreFeed(body, normalizedCountry)
        return if (parsed.shelves.isEmpty() && parsed.moodCategories.isEmpty()) {
            parsed.copy(error = "YouTube Music returned no explore shelves right now.")
        } else {
            parsed
        }
    }

    /** Fetches live regional Trending / Charts shelves from `FEmusic_charts`. */
    suspend fun fetchChartsShelves(countryCode: String = "ZZ"): List<YtmShelf> {
        val code = countryCode.trim().uppercase().ifBlank { "ZZ" }
        val formData = buildJsonObject {
            putJsonArray("selectedValues") {
                add(kotlinx.serialization.json.JsonPrimitive(code))
            }
        }
        val res = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf(
                "browseId" to "FEmusic_charts",
                "formData" to formData,
            ),
            profile = webRemixProfile,
            requireAuth = false,
            regionCode = code,
        )
        val body = res.body
        val shelves = body?.let { InnerTubeParser.parseChartsShelves(it) }.orEmpty()
        if (shelves.isNotEmpty()) return shelves

        // Fallback without formData in case the client region prefers gl-only routing.
        val fallback = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf("browseId" to "FEmusic_charts"),
            profile = webRemixProfile,
            requireAuth = false,
            regionCode = code,
        ).body ?: return emptyList()
        return InnerTubeParser.parseChartsShelves(fallback)
    }

    /**
     * Fetches "Similar to" shelves for a seed track via InnerTube `/next` -> `Related` (`MPTRt…`),
     * falling back cleanly to live radio tracks (`RDAMVM<videoId>`) if `Related` omits shelves.
     */
    suspend fun fetchRelatedShelves(
        videoId: String,
        seedTitle: String = "",
        seedArtist: String = "",
    ): Result<List<YtmShelf>> {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty videoId"))
        val nextRes = postInnerTube(
            endpoint = "next",
            bodyPayload = mapOf(
                "videoId" to cleanId,
                "playlistId" to "RDAMVM$cleanId",
            ),
            profile = webRemixProfile,
            requireAuth = false,
        )
        val nextBody = nextRes.body
            ?: return Result.failure(IOException(nextRes.errorMessage ?: "Could not load related recommendations."))

        val relatedId = InnerTubeParser.extractRelatedBrowseId(nextBody)
        if (!relatedId.isNullOrBlank()) {
            val browseRes = postInnerTube(
                endpoint = "browse",
                bodyPayload = mapOf("browseId" to relatedId),
                profile = webRemixProfile,
                requireAuth = false,
            )
            val browseBody = browseRes.body
            if (!browseBody.isNullOrBlank()) {
                val parsed = runCatching {
                    val root = InnerTubeParser.json.parseToJsonElement(browseBody).jsonObject
                    InnerTubeParser.parseShelves(root, prefix = "similar")
                }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) return Result.success(parsed)
            }
        }

        val radioTracks = InnerTubeParser.parseRadioTracks(nextBody)
            .filter { (it.youtubeVideoId ?: it.id) != cleanId }
        if (radioTracks.isNotEmpty()) {
            val heading = when {
                seedArtist.isNotBlank() -> "Similar to $seedArtist"
                seedTitle.isNotBlank() -> "More like $seedTitle"
                else -> "Recommended for you"
            }
            return Result.success(
                listOf(
                    YtmShelf(
                        id = "similar_radio_$cleanId",
                        title = heading,
                        subtitle = seedTitle.takeIf { it.isNotBlank() }?.let { "Based on $it" },
                        tracks = radioTracks.take(16),
                    ),
                ),
            )
        }
        return Result.failure(IOException("No similar tracks available right now."))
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
        val normalizedId = if (browseId.startsWith("MPLAUC")) browseId.removePrefix("MPLA") else browseId
        val hasAuth = credentialsProvider()?.hasRequiredCookies() == true

        val primaryRes = postInnerTube(
            endpoint = "browse",
            bodyPayload = mapOf("browseId" to normalizedId),
            profile = webRemixProfile,
            requireAuth = hasAuth && normalizedId.startsWith("VL"),
        )
        val primaryDetail = primaryRes.body?.let { InnerTubeParser.parseBrowseDetail(normalizedId, it) }

        val needsFallback = primaryDetail == null || (
            (normalizedId.startsWith("UC") || browseId.startsWith("MPLAUC")) &&
                primaryDetail.tracks.isEmpty() &&
                primaryDetail.albums.isEmpty() &&
                primaryDetail.singles.isEmpty()
            )
        if (!needsFallback) {
            val enriched = if ((normalizedId.startsWith("UC") || primaryDetail.kind == "artist") && primaryRes.body != null) {
                enrichArtistDetail(primaryDetail, primaryRes.body, hasAuth)
            } else {
                primaryDetail
            }
            return Result.success(enriched)
        }

        if (hasAuth) {
            val authRes = postInnerTube(
                endpoint = "browse",
                bodyPayload = mapOf("browseId" to normalizedId),
                profile = webRemixProfile,
                requireAuth = true,
            )
            val authDetail = authRes.body?.let { InnerTubeParser.parseBrowseDetail(normalizedId, it) }
            if (authDetail != null && (authDetail.tracks.isNotEmpty() || authDetail.albums.isNotEmpty() || authDetail.singles.isNotEmpty())) {
                val merged = authDetail.copy(
                    title = authDetail.title.takeUnless { it == "YouTube Music" } ?: primaryDetail?.title ?: authDetail.title,
                    artworkUrl = authDetail.artworkUrl ?: primaryDetail?.artworkUrl,
                    subtitle = authDetail.subtitle.ifBlank { primaryDetail?.subtitle.orEmpty() },
                )
                val enriched = if ((normalizedId.startsWith("UC") || merged.kind == "artist") && authRes.body != null) {
                    enrichArtistDetail(merged, authRes.body, hasAuth)
                } else {
                    merged
                }
                return Result.success(enriched)
            }
            if (browseId != normalizedId) {
                val origRes = postInnerTube(
                    endpoint = "browse",
                    bodyPayload = mapOf("browseId" to browseId),
                    profile = webRemixProfile,
                    requireAuth = true,
                )
                val origDetail = origRes.body?.let { InnerTubeParser.parseBrowseDetail(normalizedId, it) }
                if (origDetail != null && (origDetail.tracks.isNotEmpty() || origDetail.albums.isNotEmpty() || origDetail.singles.isNotEmpty())) {
                    val enriched = if ((normalizedId.startsWith("UC") || origDetail.kind == "artist") && origRes.body != null) {
                        enrichArtistDetail(origDetail, origRes.body, hasAuth)
                    } else {
                        origDetail
                    }
                    return Result.success(enriched)
                }
            }
        }

        return if (primaryDetail != null) {
            Result.success(primaryDetail)
        } else {
            Result.failure(IOException(primaryRes.errorMessage ?: "Failed to load YouTube Music item."))
        }
    }

    private suspend fun fetchBrowseBody(
        target: InnerTubeParser.BrowseTarget,
        hasAuth: Boolean,
    ): String? {
        val payload = buildMap<String, Any> {
            put("browseId", target.browseId)
            if (!target.params.isNullOrBlank()) put("params", target.params)
        }
        val first = postInnerTube(
            endpoint = "browse",
            bodyPayload = payload,
            profile = webRemixProfile,
            requireAuth = hasAuth && target.browseId.startsWith("VL"),
        )
        if (!first.body.isNullOrBlank()) return first.body
        if (hasAuth) {
            val retry = postInnerTube(
                endpoint = "browse",
                bodyPayload = payload,
                profile = webRemixProfile,
                requireAuth = true,
            )
            if (!retry.body.isNullOrBlank()) return retry.body
        }
        return null
    }

    private suspend fun enrichArtistDetail(
        detail: YtmBrowseDetail,
        rawArtistJson: String,
        hasAuth: Boolean,
    ): YtmBrowseDetail = coroutineScope {
        val links = InnerTubeParser.extractArtistSeeAllLinks(rawArtistJson)
        if (links.songs == null && links.albums == null && links.singles == null) {
            return@coroutineScope detail
        }
        val artistName = detail.title.takeUnless { it == "YouTube Music" }.orEmpty()

        val allSongsDef = links.songs?.let { target ->
            async {
                val collected = mutableListOf<Track>()
                val firstBody = fetchBrowseBody(target, hasAuth) ?: return@async emptyList<Track>()
                collected.addAll(InnerTubeParser.parseArtistSongsList(firstBody, detail.artworkUrl, artistName))
                var token = InnerTubeParser.extractContinuationToken(firstBody)
                var pages = 0
                while (!token.isNullOrBlank() && pages < 2) {
                    val nextRes = postInnerTube(
                        endpoint = "browse",
                        bodyPayload = mapOf("continuation" to token),
                        profile = webRemixProfile,
                        requireAuth = hasAuth && target.browseId.startsWith("VL"),
                    )
                    val nextBody = nextRes.body ?: break
                    val pageTracks = InnerTubeParser.parseArtistSongsList(nextBody, detail.artworkUrl, artistName)
                    if (pageTracks.isEmpty()) break
                    collected.addAll(pageTracks)
                    val nextToken = InnerTubeParser.extractContinuationToken(nextBody)
                    if (nextToken == token) break
                    token = nextToken
                    pages++
                }
                collected
            }
        }

        val allAlbumsDef = links.albums?.let { target ->
            async {
                val body = fetchBrowseBody(target, hasAuth) ?: return@async emptyList<YtmAlbumItem>()
                InnerTubeParser.parseArtistReleasesList(body, artistName)
            }
        }

        val allSinglesDef = links.singles?.let { target ->
            async {
                val body = fetchBrowseBody(target, hasAuth) ?: return@async emptyList<YtmAlbumItem>()
                InnerTubeParser.parseArtistReleasesList(body, artistName)
            }
        }

        val extraSongs = allSongsDef?.await().orEmpty()
        val extraAlbums = allAlbumsDef?.await().orEmpty()
        val extraSingles = allSinglesDef?.await().orEmpty()

        val mergedSongs = (detail.tracks + extraSongs).distinctBy { it.youtubeVideoId ?: it.id }
        val mergedAlbums = (detail.albums + extraAlbums).distinctBy { it.browseId }
        val albumIdSet = mergedAlbums.mapTo(HashSet()) { it.browseId }
        val mergedSingles = (detail.singles + extraSingles)
            .distinctBy { it.browseId }
            .filterNot { it.browseId in albumIdSet }

        detail.copy(
            tracks = mergedSongs,
            albums = mergedAlbums,
            singles = mergedSingles,
        )
    }

    suspend fun fetchLibrary(): YtmLibraryData = coroutineScope {
        val creds = credentialsProvider()
        if (creds == null || !creds.hasRequiredCookies()) {
            return@coroutineScope YtmLibraryData(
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
            postInnerTube("browse", mapOf("browseId" to "FEmusic_library_corpus_artists"), requireAuth = true)
        }
        val albumsDef = async {
            postInnerTube("browse", mapOf("browseId" to "FEmusic_liked_albums"), requireAuth = true)
        }

        val plRes = playlistsDef.await()
        val lkRes = likedDef.await()
        val arRes = artistsDef.await()
        val alRes = albumsDef.await()

        val initialResults = listOf(plRes, lkRes, arRes, alRes)
        if (initialResults.any { it.sessionExpiryConfirmed }) {
            return@coroutineScope YtmLibraryData(
                authExpired = true,
                error = "Your YouTube Music session expired. Please sign in again.",
            )
        }

        var likedSongs = lkRes.body?.takeIf { !lkRes.isHtmlBlocked && !InnerTubeParser.isYouTubeLoggedOut(it) }
            ?.let { InnerTubeParser.parseLibraryTracks(it) }.orEmpty()
        if (likedSongs.isEmpty()) {
            // Fallback to the official Liked Music playlist ID (VLLM) which returns liked tracks reliably.
            val vllmRes = postInnerTube("browse", mapOf("browseId" to "VLLM"), requireAuth = true)
            if (vllmRes.sessionExpiryConfirmed) {
                return@coroutineScope YtmLibraryData(
                    authExpired = true,
                    error = "Your YouTube Music session expired. Please sign in again.",
                )
            }
            likedSongs = vllmRes.body?.takeIf { !vllmRes.isHtmlBlocked && !InnerTubeParser.isYouTubeLoggedOut(it) }
                ?.let { InnerTubeParser.parseLibraryTracks(it) }.orEmpty()
        }

        val playlists = plRes.body?.takeIf { !plRes.isHtmlBlocked && !InnerTubeParser.isYouTubeLoggedOut(it) }
            ?.let { InnerTubeParser.parseLibraryPlaylists(it) }.orEmpty()
        val artists = arRes.body?.takeIf { !arRes.isHtmlBlocked && !InnerTubeParser.isYouTubeLoggedOut(it) }
            ?.let { InnerTubeParser.parseLibraryArtists(it) }.orEmpty()
        val albums = alRes.body?.takeIf { !alRes.isHtmlBlocked && !InnerTubeParser.isYouTubeLoggedOut(it) }
            ?.let { InnerTubeParser.parseLibraryAlbums(it) }.orEmpty()

        val allFailed = initialResults.all { it.body == null || it.code !in 200..299 } && likedSongs.isEmpty()
        if (allFailed) {
            return@coroutineScope YtmLibraryData(
                error = plRes.errorMessage ?: "Could not sync YouTube Music library right now.",
            )
        }

        YtmLibraryData(
            playlists = playlists,
            likedSongs = likedSongs,
            artists = artists,
            albums = albums,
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
        quality: AudioQuality = AudioQuality.HIGH,
        excludeProfiles: Set<String> = emptySet(),
        preferHlsFallback: Boolean = false,
    ): StreamResolutionResult {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) {
            return StreamResolutionResult.Error(
                reason = "EMPTY_VIDEO_ID",
                userMessage = "Invalid YouTube Music track ID.",
            )
        }

        if (OfflineMode.enabled) {
            return StreamResolutionResult.Error(
                reason = "OFFLINE",
                userMessage = "Offline mode is enabled.",
                retryable = false,
            )
        }

        if (!forceRefresh) {
            streamCache.get(cleanId)?.let { cached ->
                return StreamResolutionResult.Success(cached)
            }
        } else {
            streamCache.invalidate(cleanId)
        }

        // If a previous progressive attempt was rejected with 403, try direct IOS HLS right away on fallback
        // while also giving InnerTubeX a chance with the rejected profiles excluded.
        var result = streams.resolve(cleanId, quality, excludeProfiles = excludeProfiles)
        if (result is StreamResolutionResult.Success) {
            streamCache.put(result.stream)
            return result
        }

        val firstError = result as StreamResolutionResult.Error
        if ((firstError.retryable || firstError.reason == "EXPLICIT_UNSUPPORTED") && firstError.reason != "OFFLINE") {
            if (firstError.reason in setOf("NETWORK", "EXTRACTION_ERROR", "UNKNOWN")) {
                delay(350L)
                result = streams.resolve(cleanId, quality, excludeProfiles = excludeProfiles)
                if (result is StreamResolutionResult.Success) {
                    streamCache.put(result.stream)
                    return result
                }
            }
            val latestError = (result as? StreamResolutionResult.Error) ?: firstError
            if (latestError.retryable || latestError.reason == "EXPLICIT_UNSUPPORTED") {
                val fallback = resolveAudioStreamFallback(
                    videoId = cleanId,
                    excludeProfiles = excludeProfiles,
                    preferHls = preferHlsFallback,
                )
                if (fallback is StreamResolutionResult.Success) {
                    streamCache.put(fallback.stream)
                    return fallback
                }
                if (fallback is StreamResolutionResult.Error && fallback.requiresAuth) {
                    return fallback
                }
            }
        }
        return result
    }

    /**
     * Direct OkHttp `/youtubei/v1/player` fallback across client profiles when InnerTubeX
     * encounters a transient client/config/network extraction failure or when a client URL was rejected.
     */
    internal suspend fun resolveAudioStreamFallback(
        videoId: String,
        excludeProfiles: Set<String> = emptySet(),
        preferHls: Boolean = false,
    ): StreamResolutionResult {
        if (OfflineMode.enabled) {
            return StreamResolutionResult.Error(
                reason = "OFFLINE",
                userMessage = "Offline mode is enabled.",
                retryable = false,
            )
        }
        val normalizedExcluded = excludeProfiles
            .flatMap { listOf(it.uppercase(), it.substringBefore("__").uppercase()) }
            .toSet()
        val creds = credentialsProvider()
        val hasSignedInSession = creds != null && creds.hasRequiredCookies()
        val orderedProfiles = buildList {
            if (preferHls) {
                add(iosPlayerProfile)
                add(androidVrProfile)
            } else {
                add(androidVrProfile)
                add(iosPlayerProfile)
            }
            if (hasSignedInSession) add(androidMusicProfile)
        }
        val filtered = orderedProfiles.filterNot { profile ->
            profile.name.uppercase() in normalizedExcluded ||
                (normalizedExcluded.any { it.startsWith("${profile.name.uppercase()}_") } && profile.name == "ANDROID_VR" && !preferHls)
        }.ifEmpty { orderedProfiles }

        var lastError: StreamResolutionResult.Error? = null
        var authError: StreamResolutionResult.Error? = null
        for (profile in filtered) {
            val sentCookies = profile.sendCookies && hasSignedInSession
            val res = postInnerTube(
                endpoint = "player",
                bodyPayload = mapOf(
                    "videoId" to videoId,
                    "contentCheckOk" to true,
                    "racyCheckOk" to true,
                ),
                profile = profile,
                requireAuth = false,
                overrideCredentials = creds,
                maxRetries = 1,
            )
            val body = res.body
            if (body.isNullOrBlank()) {
                runCatching { Log.w("YouTubeMusicClient", "Fallback /player failed client=${profile.name} code=${res.code}") }
                continue
            }
            when (
                val parsed = InnerTubeParser.parsePlayerStream(
                    videoId = videoId,
                    rawJson = body,
                    clientUsed = profile.name,
                    preferHls = preferHls && profile.name == "IOS",
                    authenticatedRequest = sentCookies,
                )
            ) {
                is StreamResolutionResult.Success -> {
                    val enriched = parsed.stream.copy(
                        profileId = profile.name,
                        requestHeaders = parsed.stream.requestHeaders.ifEmpty {
                            mapOf("User-Agent" to profile.userAgent)
                        },
                    )
                    return StreamResolutionResult.Success(enriched)
                }
                is StreamResolutionResult.Error -> {
                    runCatching { Log.w("YouTubeMusicClient", "Fallback parse failed client=${profile.name} reason=${parsed.reason}") }
                    // Only treat requiresAuth from an actually authenticated profile; never let
                    // anonymous client LOGIN_REQUIRED/auth errors override real errors.
                    if (sentCookies && parsed.requiresAuth) {
                        authError = parsed
                    }
                    lastError = parsed
                }
            }
        }
        return authError ?: lastError ?: StreamResolutionResult.Error(
            reason = "NETWORK",
            userMessage = "Network problem while loading this song.",
            retryable = true,
        )
    }

    fun recordStreamFailure(
        profileId: String?,
        clientUsed: String?,
        isForbidden: Boolean,
    ) {
        if (streamsLazy.isInitialized()) {
            streams.recordStreamFailure(profileId, clientUsed, isForbidden)
        }
    }

    fun recordStreamSuccess(
        profileId: String?,
        clientUsed: String?,
    ) {
        if (streamsLazy.isInitialized()) {
            streams.recordStreamSuccess(profileId, clientUsed)
        }
    }

    /** Clears cached stream URLs and any WebView PO-token attestation after session changes. */
    suspend fun invalidatePoTokenAttestation() {
        if (streamsLazy.isInitialized()) streams.invalidatePoTokenAttestation()
    }

    suspend fun close() {
        if (streamsLazy.isInitialized()) streams.close()
    }

    /** Caption track of a video as LRC (line timed), or null. */
    suspend fun fetchCaptionLrc(videoId: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val body = postInnerTube(
                endpoint = "player",
                bodyPayload = mapOf("videoId" to videoId),
                profile = webRemixProfile,
                requireAuth = false,
            ).body ?: return@runCatching null
            val tracks = Json.parseToJsonElement(body).jsonObject["captions"]?.jsonObject
                ?.get("playerCaptionsTracklistRenderer")?.jsonObject
                ?.get("captionTracks")?.jsonArray?.map { it.jsonObject }.orEmpty()
            // Uploaded captions only: auto-generated speech recognition is unreliable for singing.
            val url = tracks.firstOrNull { it["kind"]?.jsonPrimitive?.contentOrNull != "asr" }
                ?.get("baseUrl")?.jsonPrimitive?.contentOrNull ?: return@runCatching null
            val request = Request.Builder().url(url.replace(Regex("&fmt=[^&]*"), "") + "&fmt=json3").build()
            val raw = AppHttpClient.client.newCall(request).execute().use { it.body?.string() }
                ?: return@runCatching null
            Json.parseToJsonElement(raw).jsonObject["events"]?.jsonArray.orEmpty().mapNotNull { el ->
                val event = el.jsonObject
                val start = event["tStartMs"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val text = event["segs"]?.jsonArray.orEmpty()
                    .joinToString("") { it.jsonObject["utf8"]?.jsonPrimitive?.contentOrNull.orEmpty() }
                    .replace('\n', ' ').trim('♪', ' ')
                if (text.isBlank()) return@mapNotNull null
                "[%02d:%02d.%03d]%s".format(java.util.Locale.US, start / 60000, start / 1000 % 60, start % 1000, text)
            }.joinToString("\n").ifBlank { null }
        }.getOrNull()
    }

    fun getStreamCacheSize(): Int = streamCache.size()
    fun clearStreamCache(): Int = streamCache.clear()
}
