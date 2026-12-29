package com.usic.player.data

import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import com.usic.player.model.pickPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Resolves shared music links (YouTube / YouTube Music, Spotify, Apple Music) into
 * playable tracks or in-app searches. Adapted from Metrolist's link handling (GPL-3.0).
 */
object MusicLinkResolver {
    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val PLAYLIST_ID_REGEX = Regex("^[A-Za-z0-9_-]{10,}$")
    private val json = Json { ignoreUnknownKeys = true }

    /** Extracts the 11-character video id from a YouTube/YouTube Music link. */
    fun youtubeVideoId(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val url = extractUrl(text) ?: return null
        val host = hostOf(url)
        if (!isYouTubeHost(host)) return null
        val withoutScheme = url.substringAfter("://", url)
        val pathAndQuery = withoutScheme.substringAfter('/', "")
        val path = pathAndQuery.substringBefore('?').substringBefore('#')
        val query = pathAndQuery.substringAfter('?', "").substringBefore('#')

        val candidates = mutableListOf<String>()
        parseQuery(query)["v"]?.let { candidates.add(it) }
        val segments = path.split('/').filter { it.isNotBlank() }
        if (host == "youtu.be" || host.endsWith(".youtu.be")) {
            segments.firstOrNull()?.let { candidates.add(it) }
        }
        val markerIdx = segments.indexOfFirst { it in setOf("shorts", "embed", "live", "v") }
        if (markerIdx >= 0) segments.getOrNull(markerIdx + 1)?.let { candidates.add(it) }
        return candidates.firstOrNull { VIDEO_ID_REGEX.matches(it) }
    }

    /** Extracts a YouTube playlist id from `list=` links. */
    fun youtubePlaylistId(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val url = extractUrl(text) ?: return null
        if (!isYouTubeHost(hostOf(url))) return null
        val query = url.substringAfter('?', "").substringBefore('#')
        val list = parseQuery(query)["list"] ?: return null
        return list.takeIf { it != "WL" && PLAYLIST_ID_REGEX.matches(it) }
    }

    /** True when [raw] looks like a link this resolver understands. */
    fun isSupportedLink(raw: String): Boolean {
        val url = extractUrl(raw.trim()) ?: return false
        val host = hostOf(url)
        return isYouTubeHost(host) ||
            host.contains("spotify.com", true) ||
            host == "spotify.link" ||
            host.contains("music.apple.com", true)
    }

    fun searchQueryFrom(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val url = extractUrl(text) ?: return null
        return when {
            url.contains("open.spotify.com", true) || url.startsWith("spotify:", true) ->
                parseSpotify(url)
            url.contains("music.apple.com", true) -> parseApple(url)
            isYouTubeHost(hostOf(url)) -> parseYouTube(url)
            else -> null
        }
    }

    /**
     * Resolves a shared link into a search query. Spotify track links with opaque ids
     * are resolved through Spotify's public oEmbed endpoint (no credentials needed).
     */
    suspend fun resolveQuery(raw: String): String? {
        val url = extractUrl(raw.trim()) ?: return searchQueryFrom(raw)
        if (isYouTubeHost(hostOf(url))) {
            val id = youtubeVideoId(url)
            val query = parseYouTube(url)
            if (query != null) return query
            if (id != null) {
                val tr = fetchYouTubeTrack(id)
                if (tr != null) return "${tr.artist} ${tr.title}".trim()
            }
        }
        val direct = searchQueryFrom(raw)
        if (!direct.isNullOrBlank() && !looksLikeOpaqueId(direct)) return direct
        if (url.contains("open.spotify.com", true)) {
            val oembed = spotifyOEmbed(url)
            if (!oembed.isNullOrBlank()) return oembed
        }
        return direct
    }

    /**
     * Fetches minimal metadata for a YouTube video id through YouTube's public oEmbed
     * endpoint, returning a directly playable [Track] even if metadata lookup fails.
     */
    suspend fun fetchYouTubeTrack(videoId: String): Track? = withContext(Dispatchers.IO) {
        val id = videoId.trim()
        if (!VIDEO_ID_REGEX.matches(id)) return@withContext null
        var title = "YouTube Music"
        var artist = "YouTube"
        var artworkUrl: String? = null
        runCatching {
            val watch = URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8")
            val url = "https://www.youtube.com/oembed?url=$watch&format=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "UtmusicAndroid/1.0")
                .build()
            AppHttpClient.client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val body = res.body?.string() ?: return@use
                    val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                    obj?.get("title")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { title = it }
                    obj?.get("author_name")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { artist = it }
                    obj?.get("thumbnail_url")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { artworkUrl = it }
                }
            }
        }
        val (c1, c2) = pickPalette("$id$title")
        Track(
            id = "ytm-$id",
            title = title,
            artist = artist,
            album = "YouTube Music",
            accent = c1,
            accentSecondary = c2,
            artworkUrl = artworkUrl,
            youtubeVideoId = id,
            source = TrackSource.YOUTUBE,
            qualityLabel = "YouTube Music",
        )
    }

    private suspend fun spotifyOEmbed(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(url, "UTF-8")
            val req = Request.Builder()
                .url("https://open.spotify.com/oembed?url=$encoded")
                .header("User-Agent", "UtmusicAndroid/1.0")
                .build()
            AppHttpClient.client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                val body = res.body?.string() ?: return@runCatching null
                val obj = json.parseToJsonElement(body) as? JsonObject
                obj?.get("title")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    private fun extractUrl(text: String): String? {
        val regex = Regex("https?://[^\\s<>\"']+")
        val found = regex.find(text)?.value
        if (found != null) return found.trimEnd('.', ',', ')', ']', '}')
        if (text.startsWith("spotify:", ignoreCase = true)) return text
        if (text.startsWith("music.apple.com", ignoreCase = true)) return "https://$text"
        return null
    }

    private fun hostOf(url: String): String =
        url.substringAfter("://", url)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .lowercase()

    private fun isYouTubeHost(host: String): Boolean =
        host == "youtu.be" || host.endsWith(".youtu.be") ||
            host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com")

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (part in query.split('&')) {
            val idx = part.indexOf('=')
            if (idx <= 0) continue
            val key = part.substring(0, idx)
            val value = runCatching { URLDecoder.decode(part.substring(idx + 1), "UTF-8") }.getOrDefault(part.substring(idx + 1))
            map[key] = value
        }
        return map
    }

    private fun parseSpotify(url: String): String? {
        val text = if (url.startsWith("spotify:", true)) {
            url.substringAfter(':')
        } else {
            url.substringAfter("open.spotify.com/", "")
        }
        val clean = text.substringBefore('?').substringBefore('#')
        val parts = clean.split('/').filter { it.isNotBlank() }
        val idx = parts.indexOfFirst { it in setOf("track", "album", "playlist", "artist", "episode", "show") }
        if (idx < 0) return null
        val kind = parts[idx]
        val id = parts.getOrNull(idx + 1) ?: return null
        val slug = parts.getOrNull(idx + 2)?.replace('-', ' ')?.trim()?.takeIf { it.isNotBlank() }
        if (slug != null) return "$slug $kind".trim()
        // No readable slug: let resolveQuery use oEmbed for the opaque id.
        if (kind == "track" || kind == "album" || kind == "playlist" || kind == "artist") {
            return "https://open.spotify.com/$kind/$id"
        }
        return null
    }

    private fun looksLikeOpaqueId(query: String): Boolean =
        query.startsWith("https://open.spotify.com/", true)

    private fun parseApple(url: String): String? {
        val decoded = runCatching { URLDecoder.decode(url, "UTF-8") }.getOrDefault(url)
        val path = decoded.substringBefore('?').substringAfter("music.apple.com/", "")
        val parts = path.split('/').filter { it.isNotBlank() }
        val albumIdx = parts.indexOfFirst { it == "album" || it == "song" }
        val query = when {
            albumIdx >= 0 && parts.size > albumIdx + 2 ->
                parts[albumIdx + 2].replace('-', ' ') + " " + parts[albumIdx + 1].replace('-', ' ')
            albumIdx >= 0 && parts.size > albumIdx + 1 ->
                parts[albumIdx + 1].replace('-', ' ')
            else -> null
        }
        return query?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun parseYouTube(url: String): String? {
        val query = url.substringAfter('?', "").substringBefore('#')
        val params = parseQuery(query)
        val q = params["q"]
        if (!q.isNullOrBlank()) return q.trim()
        return null
    }
}
