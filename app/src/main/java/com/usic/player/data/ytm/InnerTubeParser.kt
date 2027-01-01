package com.usic.player.data.ytm

import com.usic.player.data.lyrics.ParsedDocument
import com.usic.player.data.lyrics.ParsedLine
import com.usic.player.model.LyricLine
import com.usic.player.model.MoodId
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import com.usic.player.model.pickPalette
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Pure JSON parser for YouTube Music InnerTube responses.
 * Safely handles schema variations without throwing on missing fields.
 */
object InnerTubeParser {
    val json = Json { ignoreUnknownKeys = true }

    private val exactYearRegex = Regex("""^\d{4}$""")
    private val durationRegex = Regex("""^\d+:\d{2}(:\d{2})?$""")
    private val artworkSizeRegex = Regex("""=w\d+-h\d+""")
    private val squareAvatarSizeRegex = Regex("""=s\d+(-c)?""")
    private val slugRegex = Regex("""[^a-z0-9]+""")
    private val separatorRegex = Regex("""[•·]""")
    private val viewPlayCountRegex = Regex("""(?i)\b\d+(?:[.,]\d+)?\s*[KMBT]?\s*(?:views?|plays?)\b""")

    private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.arr(): JsonArray? = this as? JsonArray
    private fun JsonElement?.str(): String? = runCatching { this?.jsonPrimitive?.contentOrNull }.getOrNull()
    private fun JsonElement?.boolVal(): Boolean? = runCatching { this?.jsonPrimitive?.booleanOrNull }.getOrNull()
    private fun JsonElement?.intVal(): Int? = runCatching { this?.jsonPrimitive?.intOrNull }.getOrNull()
    private fun JsonElement?.longVal(): Long? = runCatching { this?.jsonPrimitive?.longOrNull }.getOrNull()

    private fun runsText(el: JsonElement?): String {
        val obj = el.obj() ?: return ""
        obj["simpleText"].str()?.let { return it }
        return obj["runs"].arr()
            ?.mapNotNull { it.obj()?.get("text").str() }
            ?.joinToString("")
            ?.trim()
            .orEmpty()
    }

    private fun bestThumbnail(thumbnailEl: JsonElement?): String? {
        val list = thumbnailEl.obj()?.get("thumbnails").arr()
            ?: thumbnailEl.obj()?.get("musicThumbnailRenderer").obj()?.get("thumbnail").obj()?.get("thumbnails").arr()
            ?: thumbnailEl.obj()?.get("croppedSquareThumbnailRenderer").obj()?.get("thumbnail").obj()?.get("thumbnails").arr()
            ?: return null
        val candidates = list.mapNotNull { it.obj() }.filter { !it["url"].str().isNullOrBlank() }
        if (candidates.isEmpty()) return null
        val best = candidates.maxByOrNull { obj ->
            val w = obj["width"].intVal() ?: 0
            val h = obj["height"].intVal() ?: 0
            w.toLong() * h.toLong()
        } ?: candidates.last()
        val rawUrl = best["url"].str() ?: return null
        val w = best["width"].intVal() ?: 0
        val h = best["height"].intVal() ?: 0
        val isWideVideoThumb = w > 0 && h > 0 && w > h * 1.25
        val normalized = when {
            rawUrl.startsWith("//") -> "https:$rawUrl"
            rawUrl.startsWith("http://") -> rawUrl.replaceFirst("http://", "https://")
            else -> rawUrl
        }
        return upgradeArtworkSize(normalized, preserveWide = isWideVideoThumb)
    }

    private fun upgradeArtworkSize(url: String, preserveWide: Boolean = false): String {
        if (artworkSizeRegex.containsMatchIn(url)) {
            return if (preserveWide) {
                url.replace(artworkSizeRegex, "=w720-h405")
            } else {
                url.replace(artworkSizeRegex, "=w544-h544")
            }
        }
        if (squareAvatarSizeRegex.containsMatchIn(url)) {
            return url.replace(squareAvatarSizeRegex) { match ->
                val cropSuffix = match.groupValues.getOrNull(1).orEmpty()
                "=s544$cropSuffix"
            }
        }
        return url
    }

    private fun hasExplicitBadge(item: JsonObject): Boolean {
        val badges = item["badges"].arr() ?: return false
        return badges.any { entry ->
            val badge = entry.obj()?.get("musicInlineBadgeRenderer").obj() ?: return@any false
            val iconType = badge["icon"].obj()?.get("iconType").str().orEmpty()
            val label = badge["accessibilityData"].obj()
                ?.get("accessibilityData").obj()
                ?.get("label").str().orEmpty()
            iconType.equals("MUSIC_EXPLICIT_BADGE", ignoreCase = true) ||
                label.contains("explicit", ignoreCase = true)
        }
    }

    private fun extractWatchEndpointFromItem(item: JsonObject): JsonObject? {
        return item["overlay"].obj()
            ?.get("musicItemThumbnailOverlayRenderer").obj()
            ?.get("content").obj()
            ?.get("musicPlayButtonRenderer").obj()
            ?.get("playNavigationEndpoint").obj()
            ?.get("watchEndpoint").obj()
            ?: item["navigationEndpoint"].obj()?.get("watchEndpoint").obj()
            ?: item["flexColumns"].arr()?.firstOrNull()?.obj()
                ?.get("musicResponsiveListItemFlexColumnRenderer").obj()
                ?.get("text").obj()?.get("runs").arr()?.firstOrNull()?.obj()
                ?.get("navigationEndpoint").obj()?.get("watchEndpoint").obj()
    }

    internal fun parseDurationMs(text: String): Long {
        val parts = text.trim().split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    /**
     * Strictly checks whether InnerTube indicates the global Google/YouTube session is logged out:
     * true ONLY when `responseContext.mainAppWebResponseContext.loggedOut == true` or
     * a `GFEEDBACK` entry in `responseContext.serviceTrackingParams` has `logged_in == "0"`.
     * Never uses playabilityStatus, signInEndpoint, musicSignInPromoRenderer, or generic params.
     */
    fun isYouTubeLoggedOut(rawJson: String): Boolean {
        if (rawJson.isBlank()) return false
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val responseContext = root["responseContext"].obj() ?: return false
            val webLoggedOut = responseContext["mainAppWebResponseContext"].obj()
                ?.get("loggedOut").boolVal() == true
            if (webLoggedOut) return true
            responseContext["serviceTrackingParams"].arr()?.any { st ->
                val obj = st.obj() ?: return@any false
                if (!obj["service"].str().equals("GFEEDBACK", ignoreCase = true)) return@any false
                obj["params"].arr()?.any { p ->
                    val param = p.obj() ?: return@any false
                    param["key"].str() == "logged_in" && param["value"].str() == "0"
                } == true
            } == true
        }.getOrDefault(false)
    }

    /** Returns true when a response looks like an HTML error/address-block page instead of InnerTube JSON. */
    fun isHtmlErrorResponse(contentType: String?, body: String?): Boolean {
        if (contentType?.contains("text/html", ignoreCase = true) == true) return true
        val trimmed = body?.trimStart() ?: return false
        if (trimmed.isEmpty() || trimmed.startsWith("{") || trimmed.startsWith("[")) return false
        val prefix = trimmed.take(512).lowercase()
        return prefix.startsWith("<!doctype") ||
            prefix.startsWith("<html") ||
            prefix.startsWith("<head") ||
            prefix.startsWith("<body") ||
            "<html" in prefix ||
            "</html>" in prefix
    }

    /** Checks if a JSON payload explicitly contains a top-level UNAUTHENTICATED / 401 error object (used on account_menu). */
    fun hasUnauthenticatedJsonError(rawJson: String): Boolean {
        if (rawJson.isBlank()) return false
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val errorObj = root["error"].obj() ?: return false
            errorObj["code"].intVal() == 401 ||
                errorObj["status"].str().equals("UNAUTHENTICATED", ignoreCase = true)
        }.getOrDefault(false)
    }

    /** Parses authenticated `account/account_menu` response into a real [YtmAccountProfile]. */
    fun parseAccountMenu(rawJson: String): YtmAccountProfile? {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val header = findFirstObjectByKey(root, "activeAccountHeaderRenderer") ?: return null
            val name = runsText(header["accountName"]).ifBlank { return null }
            val handle = runsText(header["channelHandle"]).takeIf { it.isNotBlank() }
            val email = runsText(header["email"]).takeIf { it.isNotBlank() }
            val avatar = bestThumbnail(header["accountPhoto"])
            val isPremium = rawJson.contains("Premium", ignoreCase = true) &&
                rawJson.contains("paid_memberships", ignoreCase = true)
            YtmAccountProfile(
                displayName = name,
                handle = handle,
                email = email,
                avatarUrl = avatar,
                isPremiumHint = isPremium,
            )
        }.getOrNull()
    }

    /**
     * Parses InnerTube `/player` JSON and selects the best unencrypted HTTPS audio-only stream.
     * Never returns fake URLs; only sets `requiresAuth = true` when [authenticatedRequest] is true.
     */
    fun parsePlayerStream(
        videoId: String,
        rawJson: String,
        clientUsed: String,
        preferHls: Boolean = false,
        authenticatedRequest: Boolean = false,
    ): StreamResolutionResult {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val playability = root["playabilityStatus"].obj()
            val status = playability?.get("status").str().orEmpty()
            val reason = playability?.get("reason").str().orEmpty()

            if (status.equals("LOGIN_REQUIRED", ignoreCase = true)) {
                return if (authenticatedRequest) {
                    StreamResolutionResult.Error(
                        reason = reason.ifBlank { "LOGIN_REQUIRED" },
                        userMessage = "Sign in to YouTube Music to stream this track.",
                        requiresAuth = true,
                        retryable = false,
                    )
                } else {
                    StreamResolutionResult.Error(
                        reason = reason.ifBlank { "LOGIN_REQUIRED" },
                        userMessage = reason.ifBlank { "This track is unavailable with the current client." },
                        requiresAuth = false,
                        retryable = false,
                    )
                }
            }
            val topErrorCode = root["error"].obj()?.get("code").intVal()
            val topErrorStatus = root["error"].obj()?.get("status").str().orEmpty()
            if (topErrorCode == 401 || topErrorStatus.equals("UNAUTHENTICATED", ignoreCase = true)) {
                return StreamResolutionResult.Error(
                    reason = topErrorStatus.ifBlank { "UNAUTHENTICATED" },
                    userMessage = if (authenticatedRequest) {
                        "Sign in to YouTube Music to stream this track."
                    } else {
                        "This track is unavailable with the current client."
                    },
                    requiresAuth = authenticatedRequest,
                    retryable = !authenticatedRequest,
                )
            }
            if (status.isNotEmpty() && !status.equals("OK", ignoreCase = true)) {
                return StreamResolutionResult.Error(
                    reason = reason.ifBlank { status },
                    userMessage = reason.ifBlank { "This YouTube Music track is unavailable right now." },
                    requiresAuth = false,
                    retryable = status.equals("ERROR", ignoreCase = true),
                )
            }

            val streamingData = root["streamingData"].obj()
                ?: return StreamResolutionResult.Error(
                    reason = "MISSING_STREAMING_DATA",
                    userMessage = "YouTube Music did not return audio stream data.",
                    retryable = true,
                )

            val hlsUrl = streamingData["hlsManifestUrl"].str()
            val validHlsResult: StreamResolutionResult.Success? =
                if (!hlsUrl.isNullOrBlank() && YouTubeCookieUtils.isValidStreamUrl(hlsUrl)) {
                    val durMs = root["videoDetails"].obj()?.get("lengthSeconds").str()?.toLongOrNull()?.times(1000L) ?: 0L
                    val expiresAtMs = YouTubeCookieUtils.extractStreamExpiryMs(hlsUrl)
                    StreamResolutionResult.Success(
                        ResolvedStream(
                            videoId = videoId,
                            audioUrl = hlsUrl,
                            mimeType = "application/x-mpegURL",
                            bitrateBps = 128_000,
                            durationMs = durMs,
                            expiresAtMs = expiresAtMs,
                            clientUsed = clientUsed,
                            qualityLabel = "YTM HLS",
                            transport = StreamTransport.HLS,
                        ),
                    )
                } else {
                    null
                }

            if (preferHls && validHlsResult != null) {
                return validHlsResult
            }

            val adaptive = streamingData["adaptiveFormats"].arr().orEmpty()
            val progressive = streamingData["formats"].arr().orEmpty()
            val allFormats = (adaptive + progressive).mapNotNull { it.obj() }

            val audioFormats = allFormats.filter { fmt ->
                val mime = fmt["mimeType"].str().orEmpty()
                mime.startsWith("audio/", ignoreCase = true)
            }

            var sawCipheredAudio = false
            val directAudioCandidates = mutableListOf<Triple<String, JsonObject, Int>>()

            for (fmt in audioFormats) {
                val directUrl = fmt["url"].str()
                if (!directUrl.isNullOrBlank()) {
                    if (YouTubeCookieUtils.isValidStreamUrl(directUrl)) {
                        val bitrate = fmt["averageBitrate"].intVal() ?: fmt["bitrate"].intVal() ?: 0
                        val mime = fmt["mimeType"].str().orEmpty()
                        // Slight preference for mp4/aac (universal ExoPlayer compatibility) at equal bitrates
                        val score = bitrate + if (mime.contains("mp4", ignoreCase = true)) 15_000 else 0
                        directAudioCandidates.add(Triple(directUrl, fmt, score))
                    }
                } else if (!fmt["signatureCipher"].str().isNullOrBlank() || !fmt["cipher"].str().isNullOrBlank()) {
                    sawCipheredAudio = true
                }
            }

            val best = directAudioCandidates.maxByOrNull { it.third }
            if (best != null) {
                val (url, fmt, _) = best
                val mimeRaw = fmt["mimeType"].str().orEmpty()
                val mimeClean = mimeRaw.substringBefore(';').trim().ifBlank { "audio/mp4" }
                val bitrate = fmt["averageBitrate"].intVal() ?: fmt["bitrate"].intVal() ?: 128_000
                val durMs = fmt["approxDurationMs"].str()?.toLongOrNull()
                    ?: root["videoDetails"].obj()?.get("lengthSeconds").str()?.toLongOrNull()?.times(1000L)
                    ?: 0L
                val expiresAtMs = YouTubeCookieUtils.extractStreamExpiryMs(url)
                val kbps = (bitrate / 1000).coerceAtLeast(32)
                val codec = if (mimeClean.contains("webm")) "Opus" else "AAC"
                return StreamResolutionResult.Success(
                    ResolvedStream(
                        videoId = videoId,
                        audioUrl = url,
                        mimeType = mimeClean,
                        bitrateBps = bitrate,
                        durationMs = durMs,
                        expiresAtMs = expiresAtMs,
                        clientUsed = clientUsed,
                        qualityLabel = "YTM $codec ${kbps}kbps",
                    ),
                )
            }

            // Fall back to HLS manifest URL (commonly returned by IOS client) when direct audio URLs are unavailable.
            if (validHlsResult != null) {
                return validHlsResult
            }

            if (sawCipheredAudio) {
                return StreamResolutionResult.Error(
                    reason = "CIPHERED_STREAM_ONLY",
                    userMessage = "Stream requires signature deciphering not available on this track yet.",
                    retryable = true,
                )
            }

            StreamResolutionResult.Error(
                reason = "NO_PLAYABLE_AUDIO_FORMAT",
                userMessage = "No direct audio stream was returned for this track.",
                retryable = true,
            )
        }.getOrElse { ex ->
            StreamResolutionResult.Error(
                reason = ex.message ?: "PARSE_ERROR",
                userMessage = "Could not parse YouTube Music stream response.",
                retryable = true,
            )
        }
    }

    /** Parses InnerTube `/search` results into songs, videos, artists, albums, and playlists. */
    fun parseSearchResults(
        rawJson: String,
        filter: YtmSearchFilter = YtmSearchFilter.ALL,
    ): YtmSearchResults {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val songs = mutableListOf<Track>()
            val videos = mutableListOf<Track>()
            val artists = mutableListOf<YtmArtistItem>()
            val albums = mutableListOf<YtmAlbumItem>()
            val playlists = mutableListOf<Playlist>()

            val collected = collectMultipleByKeys(
                root,
                setOf("musicResponsiveListItemRenderer", "musicCardShelfRenderer"),
            )
            val listRenderers = collected["musicResponsiveListItemRenderer"].orEmpty()
            for (item in listRenderers) {
                val track = parseListItemAsTrack(item)
                if (track != null) {
                    val isVideo = filter == YtmSearchFilter.VIDEOS || isVideoListItem(item)
                    if (isVideo) {
                        videos.add(track.copy(qualityLabel = "Video"))
                    } else {
                        songs.add(track)
                    }
                    continue
                }
                val browseNav = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj() ?: continue
                val browseId = browseNav["browseId"].str() ?: continue
                val pageType = browseNav["browseEndpointContextSupportedConfigs"]?.obj()
                    ?.get("browseEndpointContextMusicConfig")?.obj()
                    ?.get("pageType").str().orEmpty()
                val title = flexColumnText(item, 0)
                val subtitle = flexColumnText(item, 1)
                val art = bestThumbnail(item["thumbnail"])
                if (title.isBlank()) continue

                when {
                    pageType.contains("ARTIST", true) || browseId.startsWith("UC") -> {
                        artists.add(YtmArtistItem(browseId, title, subtitle, art))
                    }
                    pageType.contains("ALBUM", true) || browseId.startsWith("MPREb_") -> {
                        val parts = subtitle.split(separatorRegex).map { it.trim() }
                        val artistName = parts.getOrNull(1) ?: parts.getOrNull(0).orEmpty()
                        val year = parts.firstOrNull { exactYearRegex.matches(it) }.orEmpty()
                        albums.add(YtmAlbumItem(browseId, title, artistName, year, art))
                    }
                    pageType.contains("PLAYLIST", true) || browseId.startsWith("VL") || browseId.startsWith("PL") -> {
                        val (c1, c2) = pickPalette(browseId)
                        playlists.add(
                            Playlist(
                                id = "ytm-pl-$browseId",
                                name = title,
                                description = cleanSubtitleWithoutCounts(subtitle).ifBlank { "YouTube Music Playlist" },
                                artworkUrl = art,
                                accent = c1,
                                accentSecondary = c2,
                                source = "youtube:$browseId",
                            ),
                        )
                    }
                }
            }

            // Also grab card shelf featured top result
            val cardRenderers = collected["musicCardShelfRenderer"].orEmpty()
            for (card in cardRenderers) {
                val watchEndpoint = card["onTap"].obj()?.get("watchEndpoint").obj()
                    ?: card["title"].obj()?.get("runs").arr()?.firstOrNull()?.obj()
                        ?.get("navigationEndpoint").obj()?.get("watchEndpoint").obj()
                val watchVideoId = watchEndpoint?.get("videoId").str()
                if (!watchVideoId.isNullOrBlank()) {
                    val title = runsText(card["title"]).ifBlank { "Untitled" }
                    val sub = runsText(card["subtitle"])
                    val subParts = sub.split(separatorRegex).map { it.trim() }.filter { it.isNotEmpty() }
                    val isVideoCard = filter == YtmSearchFilter.VIDEOS ||
                        subParts.any { it.equals("Video", true) } ||
                        isVideoWatchEndpoint(watchEndpoint)
                    val artist = subParts.firstOrNull {
                        !it.equals("Song", true) && !it.equals("Video", true) &&
                            !exactYearRegex.matches(it) && !isViewOrPlayCount(it)
                    }.orEmpty().ifBlank { "YouTube Music" }
                    val cardYear = subParts.firstOrNull { exactYearRegex.matches(it) }?.toIntOrNull() ?: 2025
                    val art = bestThumbnail(card["thumbnail"])
                    val (c1, c2) = pickPalette(watchVideoId)
                    val cardTrack = Track(
                        id = "ytm-$watchVideoId",
                        title = title,
                        artist = artist,
                        album = "YouTube Music",
                        year = cardYear,
                        artworkUrl = art,
                        youtubeVideoId = watchVideoId,
                        accent = c1,
                        accentSecondary = c2,
                        source = TrackSource.YOUTUBE,
                        isExplicit = hasExplicitBadge(card),
                        qualityLabel = if (isVideoCard) "Video" else "YouTube Music",
                    )
                    if (isVideoCard) {
                        videos.add(0, cardTrack)
                    } else {
                        songs.add(0, cardTrack)
                    }
                }
            }

            YtmSearchResults(
                songs = songs.distinctBy { it.youtubeVideoId ?: it.id },
                videos = videos.distinctBy { it.youtubeVideoId ?: it.id },
                artists = artists.distinctBy { it.browseId },
                albums = albums.distinctBy { it.browseId },
                playlists = playlists.distinctBy { it.id },
            )
        }.getOrElse {
            YtmSearchResults(error = "Could not parse YouTube Music search results.")
        }
    }

    private fun isVideoWatchEndpoint(watchEndpoint: JsonObject?): Boolean {
        val videoType = watchEndpoint
            ?.get("watchEndpointMusicSupportedConfigs").obj()
            ?.get("watchEndpointMusicConfig").obj()
            ?.get("musicVideoType").str().orEmpty()
        return videoType.contains("OMV", true) || videoType.contains("UGC", true)
    }

    private fun isVideoListItem(item: JsonObject): Boolean {
        val metaParts = flexColumnText(item, 1).split(separatorRegex).map { it.trim() }
        if (metaParts.any { it.equals("Video", true) }) return true
        return isVideoWatchEndpoint(extractWatchEndpointFromItem(item))
    }

    /** Parses InnerTube `/browse` response for Home feed shelves. */
    fun parseHomeFeed(rawJson: String, prefix: String = "home"): YtmHomeData {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val shelves = parseShelves(root, prefix = prefix)
            val tracks = shelves.flatMap { it.tracks }.distinctBy { it.youtubeVideoId ?: it.id }.toMutableList()
            val playlists = shelves.flatMap { it.playlists }.distinctBy { it.id }.toMutableList()

            // Fallback sweep if InnerTube omits carousel headers on a variant payload
            if (tracks.isEmpty()) {
                val listItems = mutableListOf<JsonObject>()
                collectObjectsByKey(root, "musicResponsiveListItemRenderer", listItems)
                for (item in listItems) {
                    parseListItemAsTrack(item)?.let { tracks.add(it) }
                }
            }
            if (playlists.isEmpty()) {
                val twoRowItems = mutableListOf<JsonObject>()
                collectObjectsByKey(root, "musicTwoRowItemRenderer", twoRowItems)
                for (item in twoRowItems) {
                    parseTwoRowAsPlaylist(item)?.let { playlists.add(it) }
                }
            }

            val uniqueTracks = tracks.distinctBy { it.youtubeVideoId ?: it.id }
            val uniquePlaylists = playlists.distinctBy { it.id }
            val quickShelf = shelves.firstOrNull {
                it.title.contains("quick pick", true) && it.tracks.isNotEmpty()
            }
            val trendingShelf = shelves.firstOrNull {
                it.title.contains("trending", true) && it.tracks.isNotEmpty()
            }
            YtmHomeData(
                quickPicks = quickShelf?.tracks?.take(16) ?: uniqueTracks.take(16),
                trending = trendingShelf?.tracks?.take(16)
                    ?: uniqueTracks.drop(16).ifEmpty { uniqueTracks.take(12) },
                playlists = uniquePlaylists.take(16),
                shelves = shelves,
            )
        }.getOrDefault(YtmHomeData())
    }

    /** Normalizes a chart country code (`ZZ` Global -> `US` for InnerTube `gl`). */
    fun normalizeCountryGl(countryCode: String): String {
        val upper = countryCode.trim().uppercase()
        return when {
            upper.isBlank() || upper == "ZZ" -> "US"
            upper.length == 2 && upper.all { it.isLetter() } -> upper
            else -> "US"
        }
    }

    /** Parses InnerTube `/browse` response for Explore shelves and mood/genre buttons. */
    fun parseExploreFeed(rawJson: String, countryCode: String = "ZZ"): YtmExploreData {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val shelves = parseShelves(root, prefix = "explore")
            val moods = parseMoodCategories(root)
            YtmExploreData(
                countryCode = countryCode.trim().uppercase().ifBlank { "ZZ" },
                shelves = shelves,
                moodCategories = moods,
                tracks = shelves.flatMap { it.tracks }.distinctBy { it.youtubeVideoId ?: it.id },
                playlists = shelves.flatMap { it.playlists }.distinctBy { it.id },
                albums = shelves.flatMap { it.albums }.distinctBy { it.browseId },
                artists = shelves.flatMap { it.artists }.distinctBy { it.browseId },
            )
        }.getOrDefault(YtmExploreData(countryCode = countryCode))
    }

    /** Parses InnerTube `/browse` response for `FEmusic_charts` regional Trending/Charts shelves. */
    fun parseChartsShelves(rawJson: String): List<YtmShelf> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            parseShelves(root, prefix = "charts")
        }.getOrDefault(emptyList())
    }

    /** Parses titled carousel and list shelves from an InnerTube browse response. */
    fun parseShelves(root: JsonObject, prefix: String = "shelf"): List<YtmShelf> {
        val result = mutableListOf<YtmShelf>()
        val collected = collectMultipleByKeys(
            root,
            setOf("musicCarouselShelfRenderer", "musicShelfRenderer"),
        )
        val carousels = collected["musicCarouselShelfRenderer"].orEmpty()
        carousels.forEachIndexed { idx, carousel ->
            val header = carousel["header"].obj()
                ?.get("musicCarouselShelfBasicHeaderRenderer").obj()
            val title = runsText(header?.get("title")).trim()
            if (title.isBlank()) return@forEachIndexed
            val subtitle = runsText(header?.get("strapline")).trim().takeIf { it.isNotBlank() }
            val contents = carousel["contents"].arr().orEmpty()
            val shelf = buildShelfFromContents(
                id = "${prefix}_c_${idx}_${title.lowercase().replace(slugRegex, "_").trim('_')}",
                title = title,
                subtitle = subtitle,
                contents = contents,
            )
            if (!shelf.isEmpty) {
                result.add(shelf)
            }
        }

        val listShelves = collected["musicShelfRenderer"].orEmpty()
        listShelves.forEachIndexed { idx, listShelf ->
            val title = runsText(listShelf["title"]).trim()
            if (title.isBlank()) return@forEachIndexed
            val contents = listShelf["contents"].arr().orEmpty()
            val shelf = buildShelfFromContents(
                id = "${prefix}_l_${idx}_${title.lowercase().replace(slugRegex, "_").trim('_')}",
                title = title,
                subtitle = null,
                contents = contents,
            )
            if (!shelf.isEmpty) {
                result.add(shelf)
            }
        }

        return result.distinctBy { it.title.lowercase() }
    }

    /** Parses real YouTube Music Moods & Genres navigation buttons on Explore. */
    fun parseMoodCategories(root: JsonObject): List<YtmMoodCategory> {
        val buttons = mutableListOf<JsonObject>()
        collectObjectsByKey(root, "musicNavigationButtonRenderer", buttons)
        return buttons.mapNotNull { btn ->
            val label = runsText(btn["buttonText"]).trim()
            if (label.isBlank()) return@mapNotNull null
            val endpoint = btn["clickCommand"].obj()?.get("browseEndpoint").obj() ?: return@mapNotNull null
            val params = endpoint["params"].str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val browseId = endpoint["browseId"].str()?.takeIf { it.isNotBlank() }
                ?: "FEmusic_moods_and_genres_category"
            val stripeColor = btn["solid"].obj()?.get("leftStripeColor").longVal()
            val colorHex = if (stripeColor != null) {
                val rgb = stripeColor and 0xFFFFFFL
                String.format("#%06X", rgb)
            } else {
                val (c1, _) = pickPalette(label)
                c1
            }
            YtmMoodCategory(
                label = label,
                params = params,
                browseId = browseId,
                colorHex = colorHex,
            )
        }.distinctBy { it.label.lowercase() }
    }

    private fun buildShelfFromContents(
        id: String,
        title: String,
        subtitle: String?,
        contents: List<JsonElement>,
    ): YtmShelf {
        val tracks = mutableListOf<Track>()
        val playlists = mutableListOf<Playlist>()
        val albums = mutableListOf<YtmAlbumItem>()
        val artists = mutableListOf<YtmArtistItem>()

        for (el in contents) {
            val itemObj = el.obj() ?: continue
            itemObj["musicResponsiveListItemRenderer"].obj()?.let { row ->
                val track = parseListItemAsTrack(row)
                if (track != null) {
                    tracks.add(track)
                    return@let
                }
                val nav = row["navigationEndpoint"].obj()?.get("browseEndpoint").obj()
                val browseId = nav?.get("browseId").str()
                if (!browseId.isNullOrBlank()) {
                    val rowTitle = flexColumnText(row, 0)
                    val rowSub = flexColumnText(row, 1)
                    val art = bestThumbnail(row["thumbnail"])
                    when {
                        browseId.startsWith("UC") -> artists.add(YtmArtistItem(browseId, rowTitle, rowSub, art))
                        browseId.startsWith("MPREb_") -> {
                            val parts = rowSub.split(separatorRegex).map { it.trim() }
                            albums.add(
                                YtmAlbumItem(
                                    browseId = browseId,
                                    title = rowTitle,
                                    artist = parts.getOrNull(1) ?: parts.getOrNull(0).orEmpty(),
                                    year = parts.firstOrNull { exactYearRegex.matches(it) }.orEmpty(),
                                    artworkUrl = art,
                                ),
                            )
                        }
                        browseId.startsWith("VL") ||
                            browseId.startsWith("PL") ||
                            browseId.startsWith("RDCLAK") ||
                            browseId.startsWith("OLAK5uy_") -> {
                            val (c1, c2) = pickPalette(browseId)
                            playlists.add(
                                Playlist(
                                    id = "ytm-pl-$browseId",
                                    name = rowTitle,
                                    description = rowSub.ifBlank { "YouTube Music" },
                                    artworkUrl = art,
                                    accent = c1,
                                    accentSecondary = c2,
                                    source = "youtube:$browseId",
                                ),
                            )
                        }
                    }
                }
            }
            itemObj["musicTwoRowItemRenderer"].obj()?.let { card ->
                val nav = card["navigationEndpoint"].obj()
                val videoId = nav?.get("watchEndpoint").obj()?.get("videoId").str()
                val browseEndpoint = nav?.get("browseEndpoint").obj()
                val browseId = browseEndpoint?.get("browseId").str()
                val pageType = browseEndpoint?.get("browseEndpointContextSupportedConfigs")?.obj()
                    ?.get("browseEndpointContextMusicConfig")?.obj()
                    ?.get("pageType").str().orEmpty()
                val cardTitle = runsText(card["title"]).trim()
                val cardSub = runsText(card["subtitle"]).trim()
                val art = bestThumbnail(card["thumbnailRenderer"])
                if (cardTitle.isBlank()) return@let

                if (!videoId.isNullOrBlank()) {
                    val artist = cardSub.split(separatorRegex)
                        .map { it.trim() }
                        .firstOrNull { part ->
                            part.isNotBlank() &&
                                !part.equals("Song", true) &&
                                !part.equals("Video", true) &&
                                !part.equals("Episode", true) &&
                                !exactYearRegex.matches(part) &&
                                !isViewOrPlayCount(part)
                        }.orEmpty().ifBlank { "YouTube Music" }
                    val (c1, c2) = pickPalette(videoId)
                    tracks.add(
                        Track(
                            id = "ytm-$videoId",
                            title = cardTitle,
                            artist = artist,
                            album = "YouTube Music",
                            artworkUrl = art,
                            youtubeVideoId = videoId,
                            accent = c1,
                            accentSecondary = c2,
                            source = TrackSource.YOUTUBE,
                            qualityLabel = "YouTube Music",
                        ),
                    )
                } else if (!browseId.isNullOrBlank()) {
                    when {
                        pageType.contains("ARTIST", true) || browseId.startsWith("UC") -> {
                            artists.add(YtmArtistItem(browseId, cardTitle, cardSub, art))
                        }
                        pageType.contains("ALBUM", true) || browseId.startsWith("MPREb_") -> {
                            val parts = cardSub.split(separatorRegex).map { it.trim() }
                            albums.add(
                                YtmAlbumItem(
                                    browseId = browseId,
                                    title = cardTitle,
                                    artist = parts.getOrNull(1) ?: parts.getOrNull(0).orEmpty(),
                                    year = parts.firstOrNull { exactYearRegex.matches(it) }.orEmpty(),
                                    artworkUrl = art,
                                ),
                            )
                        }
                        pageType.contains("PLAYLIST", true) ||
                            browseId.startsWith("VL") ||
                            browseId.startsWith("PL") ||
                            browseId.startsWith("RDCLAK") ||
                            browseId.startsWith("OLAK5uy_") -> {
                            val (c1, c2) = pickPalette(browseId)
                            playlists.add(
                                Playlist(
                                    id = "ytm-pl-$browseId",
                                    name = cardTitle,
                                    description = cleanSubtitleWithoutCounts(cardSub).ifBlank { "YouTube Music" },
                                    artworkUrl = art,
                                    accent = c1,
                                    accentSecondary = c2,
                                    source = "youtube:$browseId",
                                ),
                            )
                        }
                    }
                }
            }
        }

        return YtmShelf(
            id = id,
            title = title,
            subtitle = subtitle,
            tracks = tracks.distinctBy { it.youtubeVideoId ?: it.id },
            playlists = playlists.distinctBy { it.id },
            albums = albums.distinctBy { it.browseId },
            artists = artists.distinctBy { it.browseId },
        )
    }

    private fun parseTwoRowAsPlaylist(item: JsonObject): Playlist? {
        val browseId = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
            ?: return null
        if (!browseId.startsWith("VL") && !browseId.startsWith("MPREb_") && !browseId.startsWith("RDCLAK") && !browseId.startsWith("PL")) {
            return null
        }
        val title = runsText(item["title"]).trim()
        if (title.isBlank()) return null
        val subtitle = runsText(item["subtitle"]).trim()
        val art = bestThumbnail(item["thumbnailRenderer"])
        val (c1, c2) = pickPalette(browseId)
        return Playlist(
            id = "ytm-pl-$browseId",
            name = title,
            description = cleanSubtitleWithoutCounts(subtitle).ifBlank { "YouTube Music" },
            artworkUrl = art,
            accent = c1,
            accentSecondary = c2,
            source = "youtube:$browseId",
        )
    }

    /** Parses InnerTube `/browse` detail for an Artist, Album, or Playlist page. */
    fun parseBrowseDetail(browseId: String, rawJson: String): YtmBrowseDetail {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val header = findFirstObjectByKey(root, "musicResponsiveHeaderRenderer")
                ?: findFirstObjectByKey(root, "musicDetailHeaderRenderer")
                ?: findFirstObjectByKey(root, "musicImmersiveHeaderRenderer")
                ?: findFirstObjectByKey(root, "musicVisualHeaderRenderer")

            val title = runsText(header?.get("title")).ifBlank { "YouTube Music" }
            val rawSubtitle = runsText(header?.get("subtitle"))
            val straplineArtist = runsText(header?.get("straplineTextOne")).trim()
            val description = runsText(header?.get("description"))
            val art = bestThumbnail(header?.get("thumbnail"))
                ?: bestThumbnail(header?.get("foregroundThumbnail"))

            val kind = when {
                browseId.startsWith("UC") || browseId.startsWith("MPLAUC") -> "artist"
                browseId.startsWith("MPREb_") -> "album"
                else -> "playlist"
            }

            val collected = collectMultipleByKeys(
                root,
                setOf(
                    "musicResponsiveListItemRenderer",
                    "musicCarouselShelfRenderer",
                    "musicTwoRowItemRenderer",
                ),
            )

            val rawSubParts = rawSubtitle.split(separatorRegex).map { it.trim() }.filter { it.isNotEmpty() }
            val releaseTypeWords = setOf("album", "single", "ep", "playlist", "compilation", "mixtape", "soundtrack", "podcast")
            val subtitleArtistCandidate = rawSubParts.firstOrNull { part ->
                val lower = part.lowercase()
                lower !in releaseTypeWords &&
                    !exactYearRegex.matches(part) &&
                    !lower.contains("song") &&
                    !lower.contains("view") &&
                    !lower.contains("play") &&
                    lower != "youtube music"
            }.orEmpty()
            val headerArtist = when {
                kind == "artist" -> title.takeIf { it != "YouTube Music" }.orEmpty()
                straplineArtist.isNotBlank() && !straplineArtist.equals("YouTube Music", ignoreCase = true) -> straplineArtist
                subtitleArtistCandidate.isNotBlank() -> subtitleArtistCandidate
                else -> ""
            }
            val headerYear = rawSubParts.firstOrNull { exactYearRegex.matches(it) }.orEmpty()
            val subtitle = when {
                kind == "album" && headerArtist.isNotBlank() -> {
                    if (headerYear.isNotBlank()) "$headerArtist • $headerYear" else headerArtist
                }
                else -> rawSubtitle
            }

            val tracks = mutableListOf<Track>()
            val listItems = collected["musicResponsiveListItemRenderer"].orEmpty()
            for (item in listItems) {
                parseListItemAsTrack(
                    item = item,
                    fallbackArt = art,
                    fallbackAlbum = title,
                    fallbackArtist = headerArtist,
                )?.let { tracks.add(it) }
            }

            val albums = mutableListOf<YtmAlbumItem>()
            val singles = mutableListOf<YtmAlbumItem>()
            val seenReleaseIds = HashSet<String>()

            val carousels = collected["musicCarouselShelfRenderer"].orEmpty()
            for (carousel in carousels) {
                val shelfTitle = runsText(
                    carousel["header"].obj()
                        ?.get("musicCarouselShelfBasicHeaderRenderer").obj()
                        ?.get("title"),
                ).trim()
                val isSingleShelf = shelfTitle.contains("single", ignoreCase = true) ||
                    shelfTitle.contains("ep", ignoreCase = true)
                val isAlbumShelf = shelfTitle.contains("album", ignoreCase = true)
                val shelfContents = carousel["contents"].arr().orEmpty()
                for (entry in shelfContents) {
                    val item = entry.obj()?.get("musicTwoRowItemRenderer").obj() ?: continue
                    val bId = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
                    val itemTitle = runsText(item["title"]).trim()
                    val itemSub = runsText(item["subtitle"]).trim()
                    val itemArt = bestThumbnail(item["thumbnailRenderer"])
                    if (!bId.isNullOrBlank() && bId.startsWith("MPREb_") && itemTitle.isNotBlank() && seenReleaseIds.add(bId)) {
                        val release = YtmAlbumItem(bId, itemTitle, title, itemSub, itemArt)
                        val looksLikeSingle = isSingleShelf ||
                            (!isAlbumShelf && (
                                itemSub.contains("Single", ignoreCase = true) ||
                                    itemSub.contains("EP", ignoreCase = true)
                                ))
                        if (looksLikeSingle) singles.add(release) else albums.add(release)
                    }
                }
            }

            val twoRow = collected["musicTwoRowItemRenderer"].orEmpty()
            for (item in twoRow) {
                val bId = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
                val itemTitle = runsText(item["title"]).trim()
                val itemSub = runsText(item["subtitle"]).trim()
                val itemArt = bestThumbnail(item["thumbnailRenderer"])
                if (!bId.isNullOrBlank() && bId.startsWith("MPREb_") && itemTitle.isNotBlank() && seenReleaseIds.add(bId)) {
                    val release = YtmAlbumItem(bId, itemTitle, title, itemSub, itemArt)
                    if (itemSub.contains("Single", ignoreCase = true) || itemSub.contains("EP", ignoreCase = true)) {
                        singles.add(release)
                    } else {
                        albums.add(release)
                    }
                }
            }

            YtmBrowseDetail(
                browseId = browseId,
                title = title,
                subtitle = subtitle,
                description = description,
                artworkUrl = art,
                tracks = tracks.distinctBy { it.youtubeVideoId ?: it.id },
                albums = albums.distinctBy { it.browseId },
                singles = singles.distinctBy { it.browseId },
                kind = kind,
            )
        }.getOrElse {
            YtmBrowseDetail(browseId = browseId, title = "YouTube Music")
        }
    }

    data class BrowseTarget(
        val browseId: String,
        val params: String? = null,
    )

    data class ArtistSeeAllLinks(
        val songs: BrowseTarget? = null,
        val albums: BrowseTarget? = null,
        val singles: BrowseTarget? = null,
    )

    /** Extracts "See all" / "More" browse endpoints for Songs, Albums, and Singles from an artist `/browse` page. */
    fun extractArtistSeeAllLinks(rawJson: String): ArtistSeeAllLinks {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            var songsTarget: BrowseTarget? = null
            var albumsTarget: BrowseTarget? = null
            var singlesTarget: BrowseTarget? = null

            fun extractTarget(endpointObj: JsonObject?): BrowseTarget? {
                val be = endpointObj?.get("browseEndpoint").obj() ?: return null
                val id = be["browseId"].str()?.takeIf { it.isNotBlank() } ?: return null
                val params = be["params"].str()?.takeIf { it.isNotBlank() }
                return BrowseTarget(browseId = id, params = params)
            }

            fun firstRunTarget(textObj: JsonElement?): BrowseTarget? {
                val runs = textObj.obj()?.get("runs").arr() ?: return null
                for (run in runs) {
                    extractTarget(run.obj()?.get("navigationEndpoint").obj())?.let { return it }
                }
                return null
            }

            val collected = collectMultipleByKeys(
                root,
                setOf("musicShelfRenderer", "musicCarouselShelfRenderer"),
            )
            val shelves = collected["musicShelfRenderer"].orEmpty()
            for (shelf in shelves) {
                val shelfTitle = runsText(shelf["title"]).trim()
                val looksLikeSongs = shelfTitle.contains("song", ignoreCase = true) ||
                    shelfTitle.contains("top", ignoreCase = true)
                if (songsTarget == null && looksLikeSongs) {
                    songsTarget = extractTarget(shelf["bottomEndpoint"].obj())
                        ?: firstRunTarget(shelf["title"])
                        ?: extractTarget(
                            shelf["header"].obj()
                                ?.get("musicShelfHeaderRenderer").obj()
                                ?.get("moreContentButton").obj()
                                ?.get("buttonRenderer").obj()
                                ?.get("navigationEndpoint").obj(),
                        )
                }
            }

            val carousels = collected["musicCarouselShelfRenderer"].orEmpty()
            for (carousel in carousels) {
                val basicHeader = carousel["header"].obj()
                    ?.get("musicCarouselShelfBasicHeaderRenderer").obj()
                    ?: continue
                val shelfTitle = runsText(basicHeader["title"]).trim()
                val target = extractTarget(
                    basicHeader["moreContentButton"].obj()
                        ?.get("buttonRenderer").obj()
                        ?.get("navigationEndpoint").obj(),
                ) ?: firstRunTarget(basicHeader["title"]) ?: continue

                when {
                    shelfTitle.contains("single", ignoreCase = true) ||
                        shelfTitle.contains("ep", ignoreCase = true) -> {
                        if (singlesTarget == null) singlesTarget = target
                    }
                    shelfTitle.contains("album", ignoreCase = true) -> {
                        if (albumsTarget == null) albumsTarget = target
                    }
                }
            }

            ArtistSeeAllLinks(
                songs = songsTarget,
                albums = albumsTarget,
                singles = singlesTarget,
            )
        }.getOrElse { ArtistSeeAllLinks() }
    }

    /** Parses every song row from an artist's full Songs playlist or continuation response. */
    fun parseArtistSongsList(
        rawJson: String,
        fallbackArt: String?,
        fallbackArtist: String,
    ): List<Track> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val tracks = mutableListOf<Track>()
            val listItems = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "musicResponsiveListItemRenderer", listItems)
            for (item in listItems) {
                parseListItemAsTrack(
                    item = item,
                    fallbackArt = fallbackArt,
                    fallbackAlbum = "",
                    fallbackArtist = fallbackArtist,
                )?.let { tracks.add(it) }
            }
            tracks.distinctBy { it.youtubeVideoId ?: it.id }
        }.getOrElse { emptyList() }
    }

    /** Parses every album/single release card from an artist's full Albums or Singles `/browse` page. */
    fun parseArtistReleasesList(
        rawJson: String,
        artistName: String,
    ): List<YtmAlbumItem> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val releases = mutableListOf<YtmAlbumItem>()
            val seen = HashSet<String>()
            val twoRow = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "musicTwoRowItemRenderer", twoRow)
            for (item in twoRow) {
                val bId = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
                val itemTitle = runsText(item["title"]).trim()
                val itemSub = runsText(item["subtitle"]).trim()
                val itemArt = bestThumbnail(item["thumbnailRenderer"])
                if (!bId.isNullOrBlank() && bId.startsWith("MPREb_") && itemTitle.isNotBlank() && seen.add(bId)) {
                    releases.add(YtmAlbumItem(bId, itemTitle, artistName, itemSub, itemArt))
                }
            }
            releases
        }.getOrElse { emptyList() }
    }

    /**
     * Finds the first InnerTube continuation token across both legacy
     * (`nextContinuationData.continuation`) and newer
     * (`continuationItemRenderer.continuationEndpoint.continuationCommand.token`) schemas.
     */
    fun extractContinuationToken(rawJson: String): String? {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val collected = collectMultipleByKeys(
                root,
                setOf("nextContinuationData", "continuationItemRenderer", "continuationCommand"),
            )
            collected["nextContinuationData"]?.firstNotNullOfOrNull {
                it["continuation"].str()?.takeIf { tok -> tok.isNotBlank() }
            }?.let { return@runCatching it }
            collected["continuationItemRenderer"]?.firstNotNullOfOrNull {
                it["continuationEndpoint"].obj()
                    ?.get("continuationCommand").obj()
                    ?.get("token").str()
                    ?.takeIf { tok -> tok.isNotBlank() }
            }?.let { return@runCatching it }
            collected["continuationCommand"]?.firstNotNullOfOrNull {
                it["token"].str()?.takeIf { tok -> tok.isNotBlank() }
            }
        }.getOrNull()
    }

    /** Parses authenticated library playlists/albums/artists grid items. */
    fun parseLibraryPlaylists(rawJson: String): List<Playlist> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val playlists = mutableListOf<Playlist>()
            val twoRow = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "musicTwoRowItemRenderer", twoRow)
            for (item in twoRow) {
                val browseEndpoint = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj()
                val browseId = browseEndpoint?.get("browseId").str() ?: continue
                if (!browseId.startsWith("VL") && !browseId.startsWith("PL")) continue
                // Skip duplicate auto "Liked Music" entry since the app displays its dedicated Liked Songs playlist
                if (browseId == "VLLM") continue
                val pageType = browseEndpoint?.get("browseEndpointContextSupportedConfigs")
                    .obj()?.get("browseEndpointContextMusicConfig")
                    .obj()?.get("pageType").str()
                if (pageType == "MUSIC_PAGE_TYPE_ALBUM" ||
                    pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
                    pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL"
                ) continue
                val title = runsText(item["title"]).trim()
                if (title.isBlank()) continue
                val subtitle = runsText(item["subtitle"]).trim()
                val art = bestThumbnail(item["thumbnailRenderer"])
                val (c1, c2) = pickPalette(browseId)
                playlists.add(
                    Playlist(
                        id = "ytm-pl-$browseId",
                        name = title,
                        description = subtitle.ifBlank { "YouTube Music Library" },
                        artworkUrl = art,
                        accent = c1,
                        accentSecondary = c2,
                        source = "youtube:$browseId",
                    ),
                )
            }
            playlists.distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    fun parseLibraryTracks(rawJson: String): List<Track> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val items = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "musicResponsiveListItemRenderer", items)
            items.mapNotNull { parseListItemAsTrack(it) }.distinctBy { it.youtubeVideoId ?: it.id }
        }.getOrDefault(emptyList())
    }

    fun parseLibraryArtists(rawJson: String): List<YtmArtistItem> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val result = mutableListOf<YtmArtistItem>()
            val collected = collectMultipleByKeys(
                root,
                setOf("musicResponsiveListItemRenderer", "musicTwoRowItemRenderer"),
            )
            val listItems = collected["musicResponsiveListItemRenderer"].orEmpty()
            for (item in listItems) {
                val browseId = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
                    ?: continue
                if (!browseId.startsWith("UC") && !browseId.startsWith("MPLAUC")) continue
                val cleanId = if (browseId.startsWith("MPLAUC")) browseId.removePrefix("MPLA") else browseId
                val name = flexColumnText(item, 0).trim()
                if (name.isBlank()) continue
                result.add(
                    YtmArtistItem(
                        browseId = cleanId,
                        name = name,
                        subtitle = flexColumnText(item, 1).trim(),
                        artworkUrl = bestThumbnail(item["thumbnail"]),
                    ),
                )
            }
            val twoRowItems = collected["musicTwoRowItemRenderer"].orEmpty()
            for (item in twoRowItems) {
                val browseId = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
                    ?: continue
                if (!browseId.startsWith("UC") && !browseId.startsWith("MPLAUC")) continue
                val cleanId = if (browseId.startsWith("MPLAUC")) browseId.removePrefix("MPLA") else browseId
                val name = runsText(item["title"]).trim()
                if (name.isBlank()) continue
                result.add(
                    YtmArtistItem(
                        browseId = cleanId,
                        name = name,
                        subtitle = runsText(item["subtitle"]).trim(),
                        artworkUrl = bestThumbnail(item["thumbnailRenderer"]),
                    ),
                )
            }
            result.distinctBy { it.browseId }
        }.getOrDefault(emptyList())
    }

    fun parseLibraryAlbums(rawJson: String): List<YtmAlbumItem> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val twoRow = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "musicTwoRowItemRenderer", twoRow)
            twoRow.mapNotNull { item ->
                val browseId = item["navigationEndpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
                    ?: return@mapNotNull null
                if (!browseId.startsWith("MPREb_")) return@mapNotNull null
                val title = runsText(item["title"]).trim()
                if (title.isBlank()) return@mapNotNull null
                val subParts = runsText(item["subtitle"]).split(separatorRegex).map { it.trim() }
                YtmAlbumItem(
                    browseId = browseId,
                    title = title,
                    artist = subParts.getOrNull(1) ?: subParts.getOrNull(0).orEmpty(),
                    year = subParts.firstOrNull { exactYearRegex.matches(it) }.orEmpty(),
                    artworkUrl = bestThumbnail(item["thumbnailRenderer"]),
                )
            }.distinctBy { it.browseId }
        }.getOrDefault(emptyList())
    }

    private fun parseListItemAsTrack(
        item: JsonObject,
        fallbackArt: String? = null,
        fallbackAlbum: String = "YouTube Music",
        fallbackArtist: String = "",
    ): Track? {
        val videoId = item["playlistItemData"].obj()?.get("videoId").str()
            ?: extractWatchEndpointFromItem(item)?.get("videoId").str()
            ?: return null

        val title = flexColumnText(item, 0).ifBlank { return null }
        val metaRaw = flexColumnText(item, 1)
        val metaParts = metaRaw.split(separatorRegex).map { it.trim() }.filter { it.isNotEmpty() }
        val year = metaParts.firstOrNull { exactYearRegex.matches(it) }?.toIntOrNull() ?: 2025
        val filteredParts = metaParts.filterNot {
            it.equals("Song", true) || it.equals("Video", true) || it.equals("Episode", true) ||
                it.equals("Album", true) || it.equals("Single", true) || it.equals("EP", true) ||
                it.equals("Playlist", true) || exactYearRegex.matches(it) ||
                durationRegex.matches(it) || isViewOrPlayCount(it)
        }
        val artist = filteredParts.getOrNull(0).orEmpty()
            .ifBlank { fallbackArtist }
            .ifBlank { "YouTube Music" }
        val album = filteredParts.getOrNull(1).orEmpty().ifBlank { fallbackAlbum }
        val durStr = metaParts.firstOrNull { durationRegex.matches(it) }
            ?: item["fixedColumns"].arr()?.firstOrNull()?.obj()
                ?.get("musicResponsiveListItemFixedColumnRenderer").obj()
                ?.get("text")?.let { runsText(it) }
            ?: ""
        val durMs = parseDurationMs(durStr).takeIf { it > 0L } ?: 210_000L
        val art = bestThumbnail(item["thumbnail"]) ?: fallbackArt
        val (c1, c2) = pickPalette(videoId)

        return Track(
            id = "ytm-$videoId",
            title = title,
            artist = artist,
            album = album,
            year = year,
            durationMs = durMs,
            moods = listOf(MoodId.AUTOPLAY),
            genre = "YouTube Music",
            accent = c1,
            accentSecondary = c2,
            artworkUrl = art,
            youtubeVideoId = videoId,
            source = TrackSource.YOUTUBE,
            isExplicit = hasExplicitBadge(item),
            qualityLabel = "YouTube Music",
        )
    }

    private fun isViewOrPlayCount(text: String): Boolean =
        viewPlayCountRegex.containsMatchIn(text.trim())

    private fun cleanSubtitleWithoutCounts(raw: String): String =
        raw.split(separatorRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !isViewOrPlayCount(it) }
            .joinToString(" • ")

    private fun flexColumnText(item: JsonObject, index: Int): String {
        val cols = item["flexColumns"].arr() ?: return ""
        val col = cols.getOrNull(index)?.obj()
            ?.get("musicResponsiveListItemFlexColumnRenderer").obj() ?: return ""
        return runsText(col["text"]).trim()
    }

    private fun findFirstObjectByKey(element: JsonElement, key: String): JsonObject? {
        when (element) {
            is JsonObject -> {
                element[key]?.obj()?.let { return it }
                for ((_, v) in element) {
                    findFirstObjectByKey(v, key)?.let { return it }
                }
            }
            is JsonArray -> {
                for (v in element) {
                    findFirstObjectByKey(v, key)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    private fun collectObjectsByKey(element: JsonElement, key: String, out: MutableList<JsonObject>) {
        when (element) {
            is JsonObject -> {
                element[key]?.obj()?.let { out.add(it) }
                for ((_, v) in element) {
                    collectObjectsByKey(v, key, out)
                }
            }
            is JsonArray -> {
                for (v in element) {
                    collectObjectsByKey(v, key, out)
                }
            }
            else -> Unit
        }
    }

    /** Collects multiple object keys across the JSON tree in a single recursive pass. */
    private fun collectMultipleByKeys(
        element: JsonElement,
        keys: Set<String>,
        out: MutableMap<String, MutableList<JsonObject>> = HashMap(keys.size),
    ): Map<String, List<JsonObject>> {
        when (element) {
            is JsonObject -> {
                for ((k, v) in element) {
                    if (k in keys) {
                        v.obj()?.let { obj -> out.getOrPut(k) { mutableListOf() }.add(obj) }
                    }
                    collectMultipleByKeys(v, keys, out)
                }
            }
            is JsonArray -> {
                for (v in element) {
                    collectMultipleByKeys(v, keys, out)
                }
            }
            else -> Unit
        }
        return out
    }

    // ---------- Radio queue (Phase B) ----------

    /**
     * Parses a `/next` radio/mix response (`playlistId = RDAMVM<videoId>`) into playable tracks.
     * Handles both plain panel items and wrapper-renderer variants.
     */
    fun parseRadioTracks(rawJson: String): List<Track> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val panels = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "playlistPanelRenderer", panels)
            val contents = panels.firstOrNull()?.get("contents").arr().orEmpty()
            val tracks = mutableListOf<Track>()
            val seen = HashSet<String>()
            for (item in contents) {
                val renderer = item.obj()?.get("playlistPanelVideoRenderer").obj()
                    ?: item.obj()?.get("playlistPanelVideoWrapperRenderer").obj()
                        ?.get("primaryRenderer").obj()?.get("playlistPanelVideoRenderer").obj()
                    ?: continue
                val videoId = renderer["videoId"].str() ?: continue
                if (!seen.add(videoId)) continue
                val title = runsText(renderer["title"]).trim()
                if (title.isBlank()) continue
                val longByline = runsText(renderer["longBylineText"])
                    .split(separatorRegex)
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() && !exactYearRegex.matches(it) && !isViewOrPlayCount(it) }
                    .orEmpty()
                val artist = longByline.ifBlank {
                    runsText(renderer["shortBylineText"])
                        .split(separatorRegex)
                        .map { it.trim() }
                        .firstOrNull { it.isNotEmpty() && !exactYearRegex.matches(it) && !isViewOrPlayCount(it) }
                        .orEmpty()
                }
                val year = runsText(renderer["longBylineText"])
                    .split(separatorRegex)
                    .map { it.trim() }
                    .firstOrNull { exactYearRegex.matches(it) }
                    ?.toIntOrNull() ?: 2025
                val art = bestThumbnail(renderer["thumbnail"])
                val durationMs = runsText(renderer["lengthText"]).takeIf { it.isNotBlank() }
                    ?.let { parseDurationMs(it) } ?: 0L
                val (c1, c2) = pickPalette(videoId)
                tracks.add(
                    Track(
                        id = "ytm-$videoId",
                        title = title,
                        artist = artist.ifBlank { "YouTube Music" },
                        album = "YouTube Music",
                        year = year,
                        durationMs = if (durationMs > 0L) durationMs else 180_000L,
                        artworkUrl = art,
                        youtubeVideoId = videoId,
                        accent = c1,
                        accentSecondary = c2,
                        source = TrackSource.YOUTUBE,
                        isExplicit = hasExplicitBadge(renderer),
                        qualityLabel = "YouTube Music",
                    ),
                )
            }
            tracks
        }.getOrDefault(emptyList())
    }

    /** Finds the `MPLYt…` browse id for lyrics inside a `/next` watch response. */
    fun extractLyricsBrowseId(rawJson: String): String? {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val tabs = root["contents"].obj()
                ?.get("singleColumnMusicWatchNextResultsRenderer").obj()
                ?.get("tabbedRenderer").obj()
                ?.get("watchNextTabbedResultsRenderer").obj()
                ?.get("tabs").arr().orEmpty()
            for (tab in tabs) {
                val tabRenderer = tab.obj()?.get("tabRenderer").obj() ?: continue
                val browseId = tabRenderer["endpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
                if (!browseId.isNullOrBlank() && browseId.startsWith("MPLYt")) return browseId
                if (tabRenderer["title"].str() == "Lyrics") {
                    browseId?.let { return it }
                }
            }
            // Fallback: scan ALL browseEndpoint objects for any MPLYt browse id.
            val endpoints = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "browseEndpoint", endpoints)
            endpoints.firstNotNullOfOrNull { ep ->
                ep["browseId"].str()?.takeIf { it.startsWith("MPLYt") }
            }
        }.getOrNull()
    }

    /** Finds the `MPTRt…` browse id for the "Related" tab inside a `/next` watch response. */
    fun extractRelatedBrowseId(rawJson: String): String? {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val tabs = root["contents"].obj()
                ?.get("singleColumnMusicWatchNextResultsRenderer").obj()
                ?.get("tabbedRenderer").obj()
                ?.get("watchNextTabbedResultsRenderer").obj()
                ?.get("tabs").arr().orEmpty()
            for (tab in tabs) {
                val tabRenderer = tab.obj()?.get("tabRenderer").obj() ?: continue
                val browseId = tabRenderer["endpoint"].obj()?.get("browseEndpoint").obj()?.get("browseId").str()
                if (!browseId.isNullOrBlank() && browseId.startsWith("MPTRt")) return browseId
                if (tabRenderer["title"].str().equals("Related", ignoreCase = true)) {
                    browseId?.let { return it }
                }
            }
            val endpoints = mutableListOf<JsonObject>()
            collectObjectsByKey(root, "browseEndpoint", endpoints)
            endpoints.firstNotNullOfOrNull { ep ->
                ep["browseId"].str()?.takeIf { it.startsWith("MPTRt") }
            }
        }.getOrNull()
    }

    /**
     * Parses an ANDROID_MUSIC lyrics browse response into timed [LyricLine]s.
     * Uses `timedLyricsData` cue ranges when present, otherwise the plain description.
     */
    fun parseYtmTimedLyrics(rawJson: String, fallbackDurationMs: Long): List<LyricLine>? {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val timed = mutableListOf<Triple<Long, Long, String>>()
            collectTimedLyricLines(root, timed)
            if (timed.isNotEmpty()) {
                timed.sortBy { it.first }
                val lines = mutableListOf<LyricLine>()
                timed.forEachIndexed { idx, (startMs, endMs, text) ->
                    if (text.isBlank()) return@forEachIndexed
                    val nextStart = timed.getOrNull(idx + 1)?.first
                    val resolvedEnd = endMs.takeIf { it > startMs }
                        ?: nextStart?.coerceAtLeast(startMs + 300L)
                        ?: maxOf(startMs + 4_000L, fallbackDurationMs)
                    lines.add(
                        LyricLine(
                            startMs = startMs.coerceAtLeast(0L),
                            endMs = resolvedEnd,
                            text = text,
                        ),
                    )
                }
                return@runCatching lines.takeIf { it.isNotEmpty() }
            }
            // Plain unsynced description fallback → evenly spaced lines.
            val description = collectDescriptionRunsText(root, StringBuilder())
            if (description.isNullOrBlank()) {
                null
            } else {
                val split = description.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                if (split.isEmpty()) {
                    null
                } else {
                    val dur = if (fallbackDurationMs > 0L) fallbackDurationMs else 180_000L
                    val step = maxOf(2_500L, dur / split.size)
                    split.mapIndexed { idx, text ->
                        LyricLine(
                            startMs = idx * step,
                            endMs = (idx + 1) * step,
                            text = text,
                        )
                    }
                }
            }
        }.getOrNull()
    }

    /**
     * Parses an ANDROID_MUSIC lyrics browse response as a provider document.
     * Timed lyric lines remain line-synced, while the plain description fallback is unsynced.
     */
    fun parseYtmLyricsDocument(rawJson: String, fallbackDurationMs: Long = 0L): ParsedDocument? {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val timed = mutableListOf<Triple<Long, Long, String>>()
            collectTimedLyricLines(root, timed)
            val hasTimings = timed.any { it.first > 0L || it.second > 0L }
            if (timed.isNotEmpty() && hasTimings) {
                val visible = timed.filter { it.third.isNotBlank() }.sortedBy { it.first }
                if (visible.isNotEmpty()) {
                    val lines = visible.mapIndexed { index, (startMs, endMs, text) ->
                        val start = startMs.coerceAtLeast(0L)
                        val nextStart = visible.getOrNull(index + 1)?.first
                        val resolvedEnd = endMs.takeIf { it > start }
                            ?: nextStart?.takeIf { it > start }
                            ?: maxOf(start + 4_000L, fallbackDurationMs)
                        ParsedLine(startMs = start, endMs = resolvedEnd.coerceAtLeast(start + 1L), text = text.trim())
                    }
                    return@runCatching ParsedDocument(lines = lines, provider = "YouTube Music")
                }
            }
            val description = collectDescriptionRunsText(root, StringBuilder())
            if (!description.isNullOrBlank()) {
                val lines = description.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
                    .map { ParsedLine(text = it) }.toList()
                if (lines.isNotEmpty()) return@runCatching ParsedDocument(lines = lines, provider = "YouTube Music")
            }
            null
        }.getOrNull()
    }

    private fun collectTimedLyricLines(element: JsonElement, out: MutableList<Triple<Long, Long, String>>) {
        when (element) {
            is JsonObject -> {
                val text = element["lyricLine"].str()
                val cueRange = element["cueRange"].obj()
                if (text != null && cueRange != null) {
                    val startMs = cueRange["startTimeMilliseconds"].str()?.toLongOrNull() ?: 0L
                    val endMs = cueRange["endTimeMilliseconds"].str()?.toLongOrNull() ?: 0L
                    out.add(Triple(startMs, endMs, text))
                }
                element.values.forEach { collectTimedLyricLines(it, out) }
            }
            is JsonArray -> element.forEach { collectTimedLyricLines(it, out) }
            else -> Unit
        }
    }

    private fun collectDescriptionRunsText(element: JsonElement, out: StringBuilder): String? {
        when (element) {
            is JsonObject -> {
                val runs = element["musicDescriptionShelfRenderer"].obj()?.get("description").obj()?.get("runs").arr()
                if (runs != null && out.isBlank()) {
                    runs.forEach { run ->
                        run.obj()?.get("text").str()?.let { out.append(it) }
                    }
                    if (out.isNotBlank()) return out.toString()
                }
                for (child in element.values) {
                    val found = collectDescriptionRunsText(child, out)
                    if (found != null) return found
                }
            }
            is JsonArray -> {
                for (child in element) {
                    val found = collectDescriptionRunsText(child, out)
                    if (found != null) return found
                }
            }
            else -> Unit
        }
        return null
    }

    // ---------- Search suggestions (Phase B) ----------

    /** Parses `music/get_search_suggestions` responses into query strings. */
    fun parseSearchSuggestions(rawJson: String): List<String> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val contents = root["contents"].arr().orEmpty()
            val queries = mutableListOf<String>()
            for (section in contents) {
                val sectionContents = section.obj()
                    ?.get("searchSuggestionsSectionRenderer").obj()
                    ?.get("contents").arr()
                    ?: continue
                for (content in sectionContents) {
                    val obj = content.obj() ?: continue
                    val query = (
                        obj["searchSuggestionRenderer"].obj()?.get("suggestion")
                            ?: obj["historySuggestionRenderer"].obj()?.get("suggestion")
                        )?.let { runsText(it) }
                        ?.takeIf { it.isNotBlank() }
                        ?: obj["musicResponsiveListItemRenderer"].obj()?.let { row ->
                            flexColumnText(row, 0).takeIf { it.isNotBlank() }
                        }
                    if (!query.isNullOrBlank()) queries.add(query)
                }
            }
            queries.distinct().take(8)
        }.getOrDefault(emptyList())
    }
}
