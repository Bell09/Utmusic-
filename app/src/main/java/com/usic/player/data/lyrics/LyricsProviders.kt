/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Lyrics provider clients adapted to Utmusic's OkHttp transport and parsed model.
 */
package com.usic.player.data.lyrics

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.net.URLEncoder
import java.util.Locale
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs

private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

private val providerJson = Json { ignoreUnknownKeys = true; isLenient = true }

// ---------- LRCLIB ----------

@Serializable
data class LrcLibResponse(
    val id: Long = 0,
    val name: String = "",
    val artistName: String = "",
    val albumName: String? = null,
    val duration: Float = 0f,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val hasWordSync: Boolean = false,
    val lyricsfile: String? = null,
)

class LrcLibLyricsProvider(
    private val client: OkHttpClient? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val baseUrl = "https://lrclib.net/api"

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        singleAttempt: Boolean = false,
    ): String? = getLyricsDocument(title, artist, duration, album, singleAttempt)?.let(::documentToMlx)

    suspend fun getLyricsDocument(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        singleAttempt: Boolean = false,
    ): ParsedDocument? {
        val knownDuration = duration?.takeIf { it > 0 }
        val trimmedAlbum = album?.trim()?.takeIf { it.isNotEmpty() }
        searchCandidates(title, artist, knownDuration, trimmedAlbum, singleAttempt)
            .firstNotNullOfOrNull { candidateToDocument(it, title, artist) }
            ?.let { return it }
        if (singleAttempt) return null
        val fallbackTitle = stripFeatAndDecorators(title)
        if (trimmedAlbum == null && fallbackTitle == title) return null
        return searchCandidates(fallbackTitle, artist, knownDuration, album = null, singleAttempt = false)
            .firstNotNullOfOrNull { candidateToDocument(it, title, artist) }
    }

    private fun candidateToDocument(
        candidate: LrcLibResponse,
        title: String,
        artist: String,
    ): ParsedDocument? {
        if (candidate.hasWordSync) {
            candidate.lyricsfile
                ?.let { runCatching { lyricsfileToMlx(it, title, artist, sourceId = candidate.id.toString()) }.getOrNull() }
                ?.takeIf(MlxParser::isMlxFormat)
                ?.let { parseMlxDocument(it)?.copy(provider = "LrcLib", sourceId = candidate.id.toString()) }
                ?.let { return it }
        }
        candidate.syncedLyrics
            ?.takeIf { it.isNotBlank() }
            ?.let { lrcToMlx(it, title, artist, source = "LrcLib", sourceId = candidate.id.toString()) }
            ?.let { parseMlxDocument(it) }
            ?.let { return it.copy(provider = "LrcLib", sourceId = candidate.id.toString()) }
        val plain = candidate.plainLyrics?.takeIf { it.isNotBlank() } ?: return null
        return parsePlainDocument(plain, title, artist, "LrcLib", candidate.id.toString())
    }

    private suspend fun searchCandidates(
        queryTitle: String,
        artist: String,
        knownDuration: Long?,
        album: String?,
        singleAttempt: Boolean,
    ): List<LrcLibResponse> {
        val url = buildString {
            append("$baseUrl/search?track_name=").append(enc(queryTitle))
            if (artist.isNotBlank()) append("&artist_name=").append(enc(artist))
            if (album != null) append("&album_name=").append(enc(album))
            if (knownDuration != null) append("&duration=").append(knownDuration / 1000)
        }
        val responseText =
            try {
                LyricsHttp.get(
                    url,
                    headers = mapOf("Accept" to "application/json"),
                    maxBytes = 1024 * 1024,
                    singleAttempt = singleAttempt,
                    client = client ?: com.usic.player.data.AppHttpClient.client,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                null
            } ?: return emptyList()
        val response = runCatching { json.decodeFromString<List<LrcLibResponse>>(responseText) }.getOrNull() ?: return emptyList()
        val normTitle = MusicMatching.normalizeTitle(queryTitle)
        val coreTitle = MusicMatching.cleanCoreTitle(stripFeatAndDecorators(queryTitle))
        val normArtist = MusicMatching.normalizeName(artist)
        val artistTokens = splitArtistTokens(artist)
        val normAlbum = album?.let(MusicMatching::normalizeTitle).orEmpty()
        return response
            .filter { candidate ->
                !candidate.instrumental &&
                    titleMatchesCandidate(queryTitle, normTitle, coreTitle, candidate.name) &&
                    artistMatchesCandidate(normArtist, artistTokens, candidate.artistName) &&
                    (knownDuration == null || abs(candidate.duration * 1000 - knownDuration) <= 10_000) &&
                    (
                        (candidate.hasWordSync && !candidate.lyricsfile.isNullOrBlank()) ||
                            !candidate.syncedLyrics.isNullOrBlank() ||
                            !candidate.plainLyrics.isNullOrBlank()
                    )
            }.sortedWith(
                compareByDescending<LrcLibResponse> { MusicMatching.normalizeTitle(it.name) == normTitle }
                    .thenByDescending { normArtist.isEmpty() || MusicMatching.normalizeName(it.artistName) == normArtist }
                    .thenByDescending {
                        normAlbum.isNotEmpty() && MusicMatching.normalizeTitle(it.albumName.orEmpty()) == normAlbum
                    }
                    .thenBy { candidate -> knownDuration?.let { abs(candidate.duration * 1000 - it) } ?: 0f }
                    .thenByDescending { it.hasWordSync }
                    .thenByDescending { !it.syncedLyrics.isNullOrBlank() },
            )
    }

    private fun titleMatchesCandidate(
        rawTitle: String,
        normTitle: String,
        coreTitle: String,
        candidateTitle: String,
    ): Boolean {
        val normCandidate = MusicMatching.normalizeTitle(candidateTitle)
        if (normCandidate.isEmpty()) return false
        if (normCandidate == normTitle) return true
        if (MusicMatching.isDisqualifiedVariant(rawTitle, candidateTitle)) return false
        val coreCandidate = MusicMatching.cleanCoreTitle(stripFeatAndDecorators(candidateTitle))
        return coreTitle.isNotEmpty() && coreCandidate == coreTitle
    }

    private fun artistMatchesCandidate(
        normArtist: String,
        artistTokens: List<String>,
        candidateArtist: String,
    ): Boolean {
        if (normArtist.isEmpty()) return true
        val normCandidate = MusicMatching.normalizeName(candidateArtist)
        if (normCandidate == normArtist) return true
        val candidateTokens = splitArtistTokens(candidateArtist)
        if (artistTokens.isEmpty() || candidateTokens.isEmpty()) return false
        return artistTokens.any { target ->
            candidateTokens.any { candidate ->
                target == candidate ||
                    (target.length >= 4 && candidate.length >= 4 && (target.contains(candidate) || candidate.contains(target)))
            }
        }
    }

    private fun splitArtistTokens(raw: String): List<String> =
        raw.split(ARTIST_DELIMITER_REGEX).map(MusicMatching::normalizeName).filter { it.isNotEmpty() }

    private fun stripFeatAndDecorators(raw: String): String =
        raw
            .replace(BRACKETED_FEAT_REGEX, " ")
            .replace(TRAILING_FEAT_REGEX, " ")
            .trim()
            .ifEmpty { raw }

    private companion object {
        val ARTIST_DELIMITER_REGEX = Regex("""(?i)[,&/+]|\b(?:feat\.?|ft\.?|featuring|with|and|x)\b""")
        val BRACKETED_FEAT_REGEX = Regex("""[\(\[](?:feat\.?|ft\.?|featuring|with)\b[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE)
        val TRAILING_FEAT_REGEX = Regex("""\s+\b(?:feat\.?|ft\.?|featuring)\b.*$""", RegexOption.IGNORE_CASE)
    }
}

// ---------- lrc.red ----------

@Serializable
data class LrcredSearchResponse(
    val results: List<LrcredResult> = emptyList(),
    val source: String? = null,
    val total: Int? = null,
)

@Serializable
data class LrcredResult(
    val id: String? = null,
    val isrc: String? = null,
    @SerialName("track_name") val trackName: String? = null,
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("album_name") val albumName: String? = null,
    val duration: Double? = null,
    val lyricsUrl: String? = null,
    @SerialName("timing_type") val timingType: String? = null,
)

class LrcredLyricsProvider(
    private val client: OkHttpClient? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
        isrc: String? = null,
        singleAttempt: Boolean = false,
    ): String? = getLyricsDocument(title, artist, duration, album, videoId, isrc, singleAttempt)?.let(::documentToMlx)

    suspend fun getLyricsDocument(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
        isrc: String? = null,
        singleAttempt: Boolean = false,
    ): ParsedDocument? {
        fetchFromApi(title, artist, duration, album, isrc, singleAttempt)?.let { return it }
        if (singleAttempt) return null
        val cleanTitle = cleanVideoTitle(title)
        if (cleanTitle != title || (duration != null && duration > 0)) {
            return fetchFromApi(cleanTitle, artist, duration = null, album = album, isrc = isrc, singleAttempt = false)
        }
        return null
    }

    private suspend fun fetchFromApi(
        title: String,
        artist: String,
        duration: Long?,
        album: String?,
        isrc: String?,
        singleAttempt: Boolean,
    ): ParsedDocument? {
        val query = "$title $artist".trim()
        if (query.isEmpty()) return null
        val body = LyricsHttp.get(
            "https://lrc.red/api/v1?q=${enc(query)}",
            headers = mapOf("Accept" to "application/json"),
            maxBytes = 1024 * 1024,
            singleAttempt = singleAttempt,
            client = client ?: com.usic.player.data.AppHttpClient.client,
        ) ?: return null
        val data = json.decodeFromString<LrcredSearchResponse>(body)
        if (data.results.isEmpty()) return null
        val match =
            findBestMatch(
                results = data.results,
                title = title,
                artist = artist,
                durationSec = duration?.let { it / 1000L } ?: 0L,
                album = album,
                isrc = isrc,
            ) ?: return null
        val lyricsUrl = match.lyricsUrl?.takeIf { it.isNotBlank() } ?: return null
        val fullLyricsUrl = if (lyricsUrl.startsWith("/")) "https://lrc.red$lyricsUrl" else lyricsUrl
        val ttmlText = LyricsHttp.get(
            fullLyricsUrl,
            maxBytes = 1024 * 1024,
            singleAttempt = singleAttempt,
            client = client ?: com.usic.player.data.AppHttpClient.client,
        )?.takeIf { it.isNotBlank() } ?: return null
        return parseTtmlDocument(
            ttml = ttmlText,
            title = match.trackName?.takeIf { it.isNotBlank() } ?: title,
            artist = match.artistName?.takeIf { it.isNotBlank() } ?: artist,
            source = "lrc.red",
            sourceId = match.isrc?.takeIf { it.isNotBlank() },
        )
    }

    private fun cleanVideoTitle(title: String): String = title.replace(VIDEO_TAG_REMOVAL, "").trim()

    companion object {
        private val NON_ALPHANUMERIC_OR_SPACE = Regex("""[^\p{L}\p{N}\s]""")
        private val BRACKETED_FEAT =
            Regex("""[\(\[](?:feat\.?|ft\.?|with|prod\.?|bonus track|remaster(?:ed)?)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE)
        private val TRAILING_FEAT = Regex("""\b(?:feat\.?|ft\.?|with)\s+.*$""", RegexOption.IGNORE_CASE)
        private val BRACKETED_MEDIA_TAGS =
            Regex(
                """[\(\[](?:official|music video|video|audio|lyrics?|visualizer|album version|explicit)[^\)\]]*[\)\]]""",
                RegexOption.IGNORE_CASE,
            )
        private val ARTIST_DELIMITER = Regex("""[,&/]|(?:\b(?:feat\.?|ft\.?|with|x)\b)""", RegexOption.IGNORE_CASE)
        private val VIDEO_TAG_REMOVAL =
            Regex(
                """\s*[\(\[](?:Official\s*(?:Music\s*)?Video|Music\s*Video|Official\s*Audio|Audio|Lyric\s*Video|Official\s*Lyric\s*Video)[\)\]]""",
                RegexOption.IGNORE_CASE,
            )
        private val MODIFIER_KEYWORDS =
            listOf(
                "slowed", "reverb", "remix", "mixed", "dj mix", "mashup", "cover", "tribute", "karaoke",
                "instrumental", "acoustic", "sped up", "speed up", "live", "edit", "versión", "version",
                "bpm", "guitar", "piano", "lofi", "lo-fi", "nightcore", "club mix", "extended mix", "radio edit",
            )

        fun normalize(str: String?): String {
            if (str.isNullOrBlank()) return ""
            return str.lowercase().replace(NON_ALPHANUMERIC_OR_SPACE, " ").replace(WHITESPACE_REGEX, " ").trim()
        }

        fun cleanBaseTitle(str: String?): String {
            if (str.isNullOrBlank()) return ""
            var s = str.lowercase()
            s = s.replace(BRACKETED_FEAT, "")
            s = s.replace(TRAILING_FEAT, "")
            s = s.replace(BRACKETED_MEDIA_TAGS, "")
            return normalize(s)
        }

        fun extractArtists(str: String?): List<String> {
            if (str.isNullOrBlank()) return emptyList()
            return str.split(ARTIST_DELIMITER).map(::normalize).filter { it.isNotEmpty() }
        }

        fun findBestMatch(
            results: List<LrcredResult>,
            title: String,
            artist: String,
            durationSec: Long,
            album: String?,
            isrc: String?,
        ): LrcredResult? {
            if (results.isEmpty()) return null
            val targetDuration = durationSec.toDouble()
            if (!isrc.isNullOrBlank()) {
                val targetIsrc = isrc.trim().uppercase()
                results.firstOrNull { it.isrc?.trim()?.uppercase() == targetIsrc }?.let { return it }
            }
            val targetFullTitle = normalize(title)
            val targetBaseTitle = cleanBaseTitle(title)
            val targetArtist = normalize(artist)
            val targetAlbum = normalize(album)
            val targetTitleLower = title.lowercase()
            val targetAlbumLower = album?.lowercase().orEmpty()
            val targetModifiers = MODIFIER_KEYWORDS.filter { it in targetTitleLower || it in targetAlbumLower }
            var bestItem: LrcredResult? = null
            var maxScore = Double.NEGATIVE_INFINITY
            for (item in results) {
                val itemDuration = item.duration ?: 0.0
                if (targetDuration > 0 && itemDuration > 0 && abs(itemDuration - targetDuration) > 2.0) continue
                val itemFullTitle = normalize(item.trackName)
                val itemBaseTitle = cleanBaseTitle(item.trackName)
                val itemArtist = normalize(item.artistName)
                val itemAlbum = normalize(item.albumName)
                var score = 0.0
                if (targetFullTitle.isNotEmpty() && itemFullTitle.isNotEmpty() && targetFullTitle == itemFullTitle) {
                    score += 50.0
                } else if (targetBaseTitle.isNotEmpty() && itemBaseTitle.isNotEmpty()) {
                    if (targetBaseTitle == itemBaseTitle) score += 35.0
                    else if (itemBaseTitle.contains(targetBaseTitle) || targetBaseTitle.contains(itemBaseTitle)) score += 15.0
                    else score -= 40.0
                }
                if (targetArtist.isNotEmpty() && itemArtist.isNotEmpty()) {
                    if (targetArtist == itemArtist) score += 30.0
                    else if (itemArtist.contains(targetArtist) || targetArtist.contains(itemArtist)) score += 15.0
                    else {
                        val targetArtists = extractArtists(artist)
                        val itemArtists = extractArtists(item.artistName)
                        val hasOverlap = targetArtists.any { ta -> itemArtists.any { ia -> ia == ta || ia.contains(ta) || ta.contains(ia) } }
                        if (hasOverlap) score += 10.0 else continue
                    }
                }
                if (targetAlbum.isNotEmpty() && itemAlbum.isNotEmpty()) {
                    if (targetAlbum == itemAlbum) score += 35.0
                    else if (itemAlbum.contains(targetAlbum) || targetAlbum.contains(itemAlbum)) score += 20.0
                    val targetIsSingle = targetAlbum.contains("single")
                    val itemIsSingle = itemAlbum.contains("single")
                    if (!targetIsSingle && itemIsSingle) score -= 15.0
                    else if (targetIsSingle && itemIsSingle) score += 10.0
                }
                if (targetDuration > 0 && itemDuration > 0) {
                    val diff = abs(itemDuration - targetDuration)
                    if (diff == 0.0) score += 25.0
                    else if (diff <= 1.0) score += 20.0
                    else if (diff <= 2.0) score += 15.0
                }
                when (item.timingType?.lowercase()) {
                    "word" -> score += 15.0
                    "line" -> score += 8.0
                    else -> score -= 10.0
                }
                val itemTrackLower = item.trackName?.lowercase().orEmpty()
                val itemAlbumLower = item.albumName?.lowercase().orEmpty()
                for (kw in MODIFIER_KEYWORDS) {
                    if ((kw in itemTrackLower || kw in itemAlbumLower) && kw !in targetModifiers) score -= 30.0
                }
                if (score > maxScore) {
                    maxScore = score
                    bestItem = item
                }
            }
            return bestItem?.takeIf { maxScore > 0.0 }
        }
    }
}

// ---------- BetterLyrics ----------

@Serializable
private data class BetterLyricsResponse(val ttml: String = "")

class BetterLyricsLyricsProvider(
    private val client: OkHttpClient? = null,
) {
    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
    ): String? = getLyricsDocument(title, artist, duration, album)?.let(::documentToMlx)

    suspend fun getLyricsDocument(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
    ): ParsedDocument? {
        val trimmedAlbum = album?.trim()?.takeIf { it.isNotEmpty() }
        fetchTtml(title, artist, duration, trimmedAlbum)?.let { ttml ->
            return parseTtmlDocument(ttml, title, artist, "BetterLyrics")
        }
        if (trimmedAlbum != null) {
            fetchTtml(title, artist, duration, album = null)?.let { ttml ->
                return parseTtmlDocument(ttml, title, artist, "BetterLyrics")
            }
        }
        return null
    }

    private suspend fun fetchTtml(
        title: String,
        artist: String,
        duration: Long?,
        album: String?,
    ): String? {
        val url = buildString {
            append("https://lyrics-api.boidu.dev/getLyrics?s=").append(enc(title))
            append("&a=").append(enc(artist))
            if (duration != null && duration > 0) append("&d=").append(duration / 1000)
            if (album != null) append("&al=").append(enc(album))
        }
        val body = LyricsHttp.get(
            url,
            headers = mapOf("Accept" to "application/json"),
            maxBytes = 1024 * 1024,
            client = client ?: com.usic.player.data.AppHttpClient.client,
        ) ?: return null
        return runCatching { providerJson.decodeFromString<BetterLyricsResponse>(body).ttml.takeIf { it.isNotBlank() } }.getOrNull()
    }
}

// ---------- Unison ----------

@Serializable
private data class UnisonResponse(
    val success: Boolean = false,
    val data: UnisonData? = null,
    val submitter: UnisonSubmitter? = null,
    val videoId: String? = null,
)

@Serializable
private data class UnisonData(
    val lyrics: String? = null,
    val format: String? = null,
    val submitter: UnisonSubmitter? = null,
    val videoId: String? = null,
)

@Serializable
private data class UnisonSubmitter(
    val displayName: String? = null,
    val keyId: String? = null,
)

class UnisonLyricsProvider(
    private val client: OkHttpClient? = null,
) {
    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
        isVideoContext: Boolean = false,
    ): String? = getLyricsDocument(title, artist, duration, album, videoId, isVideoContext)?.let(::documentToMlx)

    suspend fun getLyricsDocument(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
        isVideoContext: Boolean = false,
    ): ParsedDocument? {
        if (!videoId.isNullOrBlank()) {
            fetchLyrics(title, artist, ignoreRetiming = isVideoContext, sourceVideoId = videoId) {
                "v=${enc(videoId)}"
            }?.let { return it }
        }
        if (title.isNotBlank()) {
            val query = buildString {
                append("song=").append(enc(title))
                if (artist.isNotBlank()) append("&artist=").append(enc(artist))
                if (!album.isNullOrBlank()) append("&album=").append(enc(album))
                if (duration != null && duration > 0) append("&duration=").append(duration / 1000)
            }
            fetchLyrics(title, artist, ignoreRetiming = false, sourceVideoId = null) { query }?.let { return it }
        }
        return null
    }

    private suspend fun fetchLyrics(
        title: String,
        artist: String,
        ignoreRetiming: Boolean,
        sourceVideoId: String?,
        query: () -> String,
    ): ParsedDocument? {
        val body = LyricsHttp.get(
            "https://unison.boidu.dev/lyrics?${query()}",
            headers = mapOf("Accept" to "application/json"),
            maxBytes = 1024 * 1024,
            client = client ?: com.usic.player.data.AppHttpClient.client,
        ) ?: return null
        val response = providerJson.decodeFromString<UnisonResponse>(body)
        if (!response.success) return null
        val data = response.data ?: return null
        val lyrics = data.lyrics?.takeIf { it.isNotBlank() } ?: return null
        val submitter = data.submitter ?: response.submitter
        val lyricVideoId = data.videoId ?: response.videoId ?: sourceVideoId
        val curator = submitter?.displayName?.takeIf { it.isNotBlank() }
        return when (data.format?.lowercase()) {
            "ttml" -> parseTtmlDocument(lyrics, title, artist, "Unison", ignoreRetiming, lyricVideoId, curator)
            "lrc" -> {
                val mlx = lrcToMlx(lyrics, if (title.isBlank()) null else title, if (artist.isBlank()) null else artist, "Unison", lyricVideoId)
                    ?: return null
                parseMlxDocument(mlx)?.copy(provider = "Unison", sourceId = lyricVideoId, curator = curator, ignoreRetiming = ignoreRetiming)
            }
            else -> parsePlainDocument(lyrics, title, artist, "Unison", lyricVideoId, curator)
                ?.copy(ignoreRetiming = ignoreRetiming)
        }
    }
}

// ---------- KuGou ----------

private val artistBrackets = listOf("\\(.*\\)", "（.*）").map(::Regex)
private val titleBrackets = artistBrackets + listOf("「.*」", "『.*』", "<.*>", "《.*》", "〈.*〉", "＜.*＞").map(::Regex)
private val creditLineRegex =
    Regex(
        "^(?:作词|作曲|词|曲|编曲|制作人|词曲|填词|混音|录音|监制|Lyrics|Composer|Composed by|Written by|Arranger|Producer)\\s*[:：]",
        RegexOption.IGNORE_CASE,
    )

private fun String.without(patterns: List<Regex>) = patterns.fold(this) { text, pattern -> text.replace(pattern, "") }

class KuGouLyricsProvider(
    private val client: OkHttpClient? = null,
) {
    data class Keyword(val title: String, val artist: String, val album: String? = null)

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ): String? = getLyricsDocument(title, artist, duration, album)?.let(::documentToMlx)

    suspend fun getLyricsDocument(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ): ParsedDocument? {
        val keyword = generateKeyword(title, artist, album)
        val searchResult =
            searchSongs(keyword, duration)
                ?: keyword.album?.takeIf { it.isNotBlank() }?.let { searchSongs(keyword.copy(album = null), duration) }
                ?: return null
        val lrc = downloadLyrics(searchResult.first, searchResult.second) ?: return null
        val normalized = lrc.normalize()
        return lrcToMlx(normalized, title, artist, "KuGou")?.let(::parseMlxDocument)
            ?.copy(provider = "KuGou")
    }

    private suspend fun searchSongs(keyword: Keyword, duration: Int): Pair<Long, String>? {
        val query = buildString {
            append(keyword.title)
            if (keyword.artist.isNotBlank()) append(" - ").append(keyword.artist)
            if (!keyword.album.isNullOrBlank()) append(' ').append(keyword.album)
        }.trim()
        if (query.isEmpty()) return null
        val url = buildString {
            append("https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=").append(enc(query))
            if (duration > 0) append("&duration=").append(duration * 1_000L)
        }
        val response = LyricsHttp.get(url, maxBytes = 1024 * 1024, client = client ?: com.usic.player.data.AppHttpClient.client) ?: return null
        val root = runCatching { providerJson.parseToJsonElement(response).jsonObject }.getOrNull() ?: return null
        val candidates = root["candidates"]?.jsonArray ?: return null
        val parsedCandidates = candidates.mapNotNull { el ->
            val obj = el.jsonObject
            Triple(
                obj["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return@mapNotNull null,
                obj["accesskey"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                obj["duration"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return@mapNotNull null,
            )
        }
        if (duration <= 0) return parsedCandidates.firstOrNull()?.let { Pair(it.first, it.second) }
        val best = parsedCandidates.minByOrNull { (_, _, d) -> durationDiffSeconds(d, duration) } ?: return null
        if (durationDiffSeconds(best.third, duration) > DURATION_TOLERANCE) return null
        return Pair(best.first, best.second)
    }

    private fun durationDiffSeconds(candidateDuration: Long, targetSeconds: Int): Double {
        val secDiff = abs(candidateDuration - targetSeconds).toDouble()
        val msDiff = abs(candidateDuration - targetSeconds * 1_000L) / 1_000.0
        return minOf(secDiff, msDiff)
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun downloadLyrics(id: Long, accessKey: String): String? {
        val url = "https://lyrics.kugou.com/download?fmt=lrc&charset=utf8&client=pc&ver=1&id=${enc(id.toString())}&accesskey=${enc(accessKey)}"
        val response = LyricsHttp.get(url, maxBytes = 1024 * 1024, client = client ?: com.usic.player.data.AppHttpClient.client) ?: return null
        val root = runCatching { providerJson.parseToJsonElement(response).jsonObject }.getOrNull() ?: return null
        val content = root["content"]?.jsonPrimitive?.contentOrNull ?: return null
        return runCatching { String(Base64.decode(content), Charsets.UTF_8) }.getOrNull()
    }

    private fun generateKeyword(title: String, artist: String, album: String?): Keyword =
        Keyword(normalizeTitle(title), normalizeArtist(artist), album)

    private fun normalizeTitle(title: String): String = title.without(titleBrackets).trim()

    private fun normalizeArtist(artist: String): String =
        artist.replace(", ", "、").replace(" & ", "、").replace(".", "").replace("和", "、").without(artistBrackets).trim()

    private fun String.normalize(): String =
        lineSequence()
            .filter { it.contains(lrcTimestampRegex) }
            .filterNot { creditLineRegex.containsMatchIn(it.replace(lrcTimestampRegex, "").trim()) }
            .joinToString("\n")

    companion object {
        private const val DURATION_TOLERANCE = 8
        private val lrcTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?\]""")
    }
}

// ---------- SimpMusic ----------

class SimpMusicLyricsProvider(
    private val client: OkHttpClient? = null,
) {
    private val baseUrl = "https://api-lyrics.simpmusic.org/v1"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getLyrics(videoId: String, duration: Long? = null): String? =
        getLyricsDocument(videoId, duration)?.let(::documentToMlx)

    suspend fun getLyricsDocument(videoId: String, duration: Long? = null): ParsedDocument? {
        val responseText = LyricsHttp.get(
            "$baseUrl/$videoId",
            headers = mapOf("User-Agent" to "SimpMusicLyrics/1.0", "Accept" to "application/json"),
            maxBytes = 1024 * 1024,
            client = client ?: com.usic.player.data.AppHttpClient.client,
        ) ?: return null
        if (responseText.isBlank()) return null
        val root = runCatching { json.parseToJsonElement(responseText).jsonObject }.getOrNull() ?: return null
        if (root["type"]?.jsonPrimitive?.contentOrNull != "success") return null
        val data = root["data"]?.jsonArray ?: return null
        if (data.isEmpty()) return null
        val dSec = (duration ?: 0L) / 1000
        val tracks =
            if (duration != null && duration > 0) {
                val filtered = data.filter { abs((it.jsonObject["durationSeconds"]?.jsonPrimitive?.intOrNull ?: 0) - dSec.toInt()) <= 10 }
                filtered.ifEmpty { data.toList() }
            } else data.toList()
        val best =
            if (duration != null) {
                tracks.minByOrNull { abs((it.jsonObject["durationSeconds"]?.jsonPrimitive?.intOrNull ?: 0) - dSec.toInt()) }
            } else tracks.firstOrNull()
        val obj = best?.jsonObject ?: return null
        val rawLyrics =
            obj["richSyncLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
        val cleaned = rawLyrics.removeNoobSyncCredit()
        return lrcToMlx(cleaned, null, null, "SimpMusic")?.let(::parseMlxDocument)?.copy(provider = "SimpMusic")
    }

    private fun String.removeNoobSyncCredit(): String =
        lines()
            .filterNot { line ->
                line.trim().replace(Regex("""^(?:\[\d{1,2}:\d{2}\.\d{2,3}])+"""), "").trim()
                    .equals("Synced by Noob.exe", ignoreCase = true)
            }.joinToString("\n").trim()
}

// ---------- Limusic ----------

class LimusicLyricsProvider(
    private val client: OkHttpClient? = null,
) {
    suspend fun getLyrics(videoId: String, title: String, artist: String, isVideoContext: Boolean): String? =
        getLyricsDocument(videoId, title, artist, isVideoContext)?.let(::documentToMlx)

    suspend fun getLyricsDocument(
        videoId: String,
        title: String,
        artist: String,
        isVideoContext: Boolean,
    ): ParsedDocument? {
        if (!Regex("[A-Za-z0-9_-]{11}").matches(videoId)) return null
        val body = LyricsHttp.get(
            "https://lyrics.limusic.app/v1/lyrics/$videoId",
            headers = mapOf("User-Agent" to "Metrolist (https://github.com/MetrolistGroup/Metrolist)"),
            maxBytes = 1024 * 1024,
            client = client ?: com.usic.player.data.AppHttpClient.client,
        ) ?: return null
        return limusicToMlx(body, videoId, title, artist, isVideoContext)?.let(::parseMlxDocument)
            ?.copy(provider = "Limusic", sourceId = videoId)
    }
}

@Serializable
private data class LimusicLyrics(
    @SerialName("video_id") val videoId: String = "",
    val authors: List<String> = emptyList(),
    val singers: Map<String, String> = emptyMap(),
    val instrumental: Boolean = false,
    val lines: List<LimusicLine> = emptyList(),
)

@Serializable
private data class LimusicLine(
    val text: String = "",
    @SerialName("time_ms") val start: Long? = null,
    @SerialName("end_time_ms") val end: Long? = null,
    val words: List<LimusicWord>? = null,
    val agent: String? = null,
    val romanized: String? = null,
    @SerialName("romanized_words") val romanizedWords: List<LimusicWord>? = null,
)

@Serializable
private data class LimusicWord(
    val text: String,
    @SerialName("start_ms") val start: Long,
    @SerialName("end_ms") val end: Long,
    val bg: Boolean = false,
)

private fun List<LimusicWord>.toMlxWords(lineText: String): List<MlxWord> {
    if (isEmpty()) return emptyList()
    val hasLineSpaces = lineText.any { it.isWhitespace() }
    var cursor = 0
    return mapIndexedNotNull { index, word ->
        val raw = word.text
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return@mapIndexedNotNull null
        var alignedSpace = false
        if (hasLineSpaces) {
            val matchIdx = lineText.indexOf(trimmed, cursor)
            if (matchIdx >= 0 && matchIdx - cursor <= 24) {
                cursor = matchIdx + trimmed.length
                alignedSpace = lineText.getOrNull(cursor)?.isWhitespace() == true
            }
        }
        val nextStartsWithSpace = getOrNull(index + 1)?.text?.firstOrNull()?.isWhitespace() == true
        val hasTrailingSpace = raw.last().isWhitespace() || nextStartsWithSpace || alignedSpace
        MlxWord(trimmed, word.start, word.end, hasTrailingSpace = hasTrailingSpace)
    }
}

internal fun limusicToMlx(
    body: String,
    videoId: String,
    title: String,
    artist: String,
    isVideoContext: Boolean,
): String? {
    val result = providerJson.decodeFromString<LimusicLyrics>(body)
    if (result.videoId != videoId || result.instrumental || result.lines.isEmpty()) return null
    val authors = result.authors.filter(String::isNotBlank).joinToString(", ").ifBlank { null }
    val builder =
        MlxBuilder()
            .meta("Limusic", sourceId = videoId, ignoreRetiming = isVideoContext, lyricsCurator = authors)
            .song(title, artist, videoId)
    for ((id, name) in result.singers) {
        builder.agent(id, if (id == "v1000") AgentType.GROUP else AgentType.PERSON, name)
    }
    val skippedReadings = mutableMapOf<Long, Int>()
    for (line in result.lines) {
        val words = line.words.orEmpty()
        val start = line.start ?: words.minOfOrNull { it.start }
        val end = line.end ?: words.maxOfOrNull { it.end }
        if (start == null && line.text.isBlank()) continue
        if (start != null && (start < 0 || (end != null && end < start))) return null
        if (!words.all { it.start >= 0 && it.end >= it.start }) return null
        when {
            start == null -> builder.unsyncedLine(line.text)
            end == null -> builder.line(start, line.text, line.agent)
            words.isEmpty() -> builder.line(start, end, line.text, line.agent)
            else -> {
                val (backing, lead) = words.partition { it.bg }
                val leadWords = lead.ifEmpty { backing }.toMlxWords(line.text)
                val bgWords = backing.takeIf { lead.isNotEmpty() }?.toMlxWords(line.text)
                builder.line(
                    start, end, line.agent,
                    words = leadWords,
                    backgroundWords = bgWords,
                    isBackground = lead.isEmpty(),
                )
            }
        }
        val time = start ?: 0L
        val romanWords = line.romanizedWords.orEmpty()
        if (!romanWords.all { it.start >= 0 && it.end >= it.start }) return null
        if (line.romanized.isNullOrBlank() && romanWords.isEmpty()) {
            skippedReadings[time] = (skippedReadings[time] ?: 0) + 1
        } else {
            repeat(skippedReadings.remove(time) ?: 0) { builder.romanLine(time, "") }
            if (start != null && end != null && romanWords.isNotEmpty()) {
                val romanSource = line.romanized.orEmpty()
                val (backing, lead) = romanWords.partition { it.bg }
                builder.romanLine(
                    start, end, line.agent,
                    words = lead.ifEmpty { backing }.toMlxWords(romanSource),
                    backgroundWords = backing.takeIf { lead.isNotEmpty() }?.toMlxWords(romanSource),
                )
            } else {
                builder.romanLine(time, line.romanized?.takeIf(String::isNotBlank) ?: romanWords.joinToString(" ") { it.text.trim() })
            }
        }
    }
    return builder.build()
}

// ---------- Paxsenix ----------

private val paxWordTimestampRegex = Regex("""<(\d{1,2}:\d{2}[.:]\d{2,3})>""")
private val paxTimestampMarkerRegex = Regex("""<\d{1,2}:\d{2}[.:]\d{2,3}>""")
private val paxWordMarkerRegex = Regex("""<[^:|<>]+:[0-9.]+:[0-9.]+>""")

class PaxsenixLyricsProvider(
    private val client: OkHttpClient? = null,
) {
    private val tokenManager = AppleTokenManager(client ?: com.usic.player.data.AppHttpClient.client)

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
    ): String? = getLyricsDocument(title, artist, duration, album)?.let(::documentToMlx)

    suspend fun getLyricsDocument(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
    ): ParsedDocument? {
        val durationMs = duration ?: 0L
        val queries = buildList {
            val cleanTitle = cleanTitle(title)
            val cleanArtist = cleanArtist(artist)
            add("$cleanTitle $cleanArtist")
            add(cleanTitle)
            if (!album.isNullOrBlank()) add("$cleanTitle $cleanArtist $album")
        }
        val resultsById = LinkedHashMap<String, Pair<PaxsenixSearchResult, Double>>()
        for (query in queries) {
            if (query.isBlank()) continue
            val scored =
                try {
                    scoreAndFilterResults(search(query), title, artist, durationMs, album)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    emptyList()
                }
            for ((result, score) in scored) {
                val existing = resultsById[result.id]
                if (existing == null || score > existing.second) resultsById[result.id] = result to score
            }
        }
        val scoredResults = resultsById.values.sortedByDescending { it.second }
        var bestDoc: ParsedDocument? = null
        var bestQuality = 0
        var bestScore = Double.NEGATIVE_INFINITY
        val topScore = scoredResults.firstOrNull()?.second ?: 0.0
        for ((result, score) in scoredResults.take(10)) {
            if (topScore - score > 15.0 || (bestDoc != null && score < bestScore)) break
            val lyrics =
                try {
                    fetchLyricsForTrack(result.id, title, artist)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    null
                } ?: continue
            val doc = parseMlxDocument(lyrics) ?: continue
            val quality = when (doc.timingKind()) {
                LyricsTimingKind.WORD_SYNCED -> 3
                LyricsTimingKind.LINE_SYNCED -> 2
                else -> 1
            }
            if (bestDoc == null || score > bestScore || (score == bestScore && quality > bestQuality)) {
                bestQuality = quality
                bestScore = score
                bestDoc = doc
            }
            if (bestQuality == 3 && bestScore == topScore) break
        }
        return bestDoc?.copy(provider = "Paxsenix")
    }

    private suspend fun search(query: String): List<PaxsenixSearchResult> =
        try {
            searchWithToken(tokenManager.getToken(), query, allowUnauthorized = true)
        } catch (e: LyricsHttpStatusException) {
            if (e.statusCode == 401) {
                tokenManager.clearToken()
                searchWithToken(tokenManager.getToken(), query, allowUnauthorized = false)
            } else {
                throw e
            }
        }

    private suspend fun searchWithToken(
        token: String,
        query: String,
        allowUnauthorized: Boolean,
    ): List<PaxsenixSearchResult> {
        val locale = Locale.getDefault()
        val storefront = locale.country.takeIf { it.isNotBlank() }?.lowercase(Locale.US) ?: "us"
        val languageTag = locale.toLanguageTag().takeIf { it.isNotBlank() && it != "und" } ?: "en-US"
        val url =
            "https://amp-api.music.apple.com/v1/catalog/$storefront/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", query)
                .addQueryParameter("types", "songs")
                .addQueryParameter("limit", "25")
                .addQueryParameter("l", languageTag)
                .addQueryParameter("platform", "web")
                .addQueryParameter("format[resources]", "map")
                .addQueryParameter("include[songs]", "artists")
                .addQueryParameter("extend", "artistUrl")
                .build().toString()
        val responseText =
            try {
                LyricsHttp.get(
                    url,
                    headers = mapOf(
                        "Authorization" to "Bearer $token",
                        "Origin" to "https://music.apple.com",
                        "Referer" to "https://music.apple.com/",
                        "User-Agent" to APPLE_USER_AGENT,
                        "Accept" to "application/json",
                        "x-apple-renewal" to "true",
                    ),
                    maxBytes = 1024 * 1024,
                    client = client ?: com.usic.player.data.AppHttpClient.client,
                )
            } catch (e: LyricsHttpStatusException) {
                if (allowUnauthorized && e.statusCode == 401) throw e
                throw e
            } ?: return emptyList()
        val body = providerJson.decodeFromString<AppleMusicSearchResponse>(responseText)
        val songs = body.results.songs?.data ?: return emptyList()
        return songs.mapNotNull { songData ->
            val detail = body.resources?.songs?.get(songData.id) ?: return@mapNotNull null
            val attr = detail.attributes
            PaxsenixSearchResult(songData.id, attr.name, attr.artistName, attr.albumName, attr.durationInMillis)
        }
    }

    private suspend fun fetchLyricsForTrack(id: String, title: String, artist: String): String? {
        val responseJson = LyricsHttp.get(
            "https://lyrics.paxsenix.org/apple-music/lyrics?id=${enc(id)}",
            headers = mapOf("User-Agent" to "Metrolist"),
            maxBytes = 1024 * 1024,
            client = client ?: com.usic.player.data.AppHttpClient.client,
        ) ?: return null
        return paxsenixLyricsJsonToMlx(responseJson, title, artist)
    }

    private fun scoreAndFilterResults(
        results: List<PaxsenixSearchResult>,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
    ): List<Pair<PaxsenixSearchResult, Double>> {
        val targetTitle = normalizeForMatch(stripVariantTags(title))
        val targetVariantTags = extractVariantTags(title)
        val targetArtists = splitArtistTokens(artist)
        val targetAlbum = album?.takeIf { it.isNotBlank() }?.let { normalizeForMatch(it) }
        val targetIsMixed = mixedRegex.containsMatchIn(title.lowercase())
        val targetIsRemix = remixRegex.containsMatchIn(title.lowercase())
        return results.map { result ->
            var score = 0.0
            if (durationMs > 0 && result.durationMs != null) {
                val delta = abs(result.durationMs - durationMs)
                score += when {
                    delta <= 2_000 -> 30.0
                    delta <= 5_000 -> 20.0
                    delta <= 10_000 -> 5.0
                    else -> -30.0
                }
            }
            val resultTitle = normalizeForMatch(stripVariantTags(result.trackName))
            val titleSim = similarity(targetTitle, resultTitle)
            score += when {
                resultTitle == targetTitle -> 90.0
                resultTitle.contains(targetTitle) || targetTitle.contains(resultTitle) -> 60.0 + titleSim * 20.0
                titleSim >= 0.75 -> titleSim * 70.0
                else -> titleSim * 30.0
            }
            val resultVariantTags = extractVariantTags(result.trackName)
            score += when {
                targetVariantTags.isEmpty() && resultVariantTags.isEmpty() -> 0.0
                targetVariantTags.isNotEmpty() && resultVariantTags.isNotEmpty() -> {
                    val overlap = targetVariantTags.any { t -> resultVariantTags.any { r -> tokensMatch(t, r) } }
                    if (overlap) 25.0 else -70.0
                }
                targetVariantTags.isNotEmpty() -> -50.0
                else -> -35.0
            }
            val resultTitleLower = result.trackName.lowercase()
            if (mixedRegex.containsMatchIn(resultTitleLower) && !targetIsMixed) score -= 60.0
            if (remixRegex.containsMatchIn(resultTitleLower) && !targetIsRemix) score -= 40.0
            val resultArtists = splitArtistTokens(result.artistName)
            val artistOverlap = artistMatchScore(targetArtists, resultArtists)
            score += artistOverlap * 60.0
            if (artistOverlap == 0.0) score -= 40.0
            if (targetAlbum != null && !result.albumName.isNullOrBlank()) {
                if (similarity(targetAlbum, normalizeForMatch(result.albumName)) >= 0.8) score += 15.0
            }
            result to score
        }.filter { it.second >= 40.0 }.sortedByDescending { it.second }.take(10)
    }

    private fun extractVariantTags(raw: String): Set<String> =
        variantTagRegex.findAll(raw).map { normalizeForMatch(it.value.trim('(', ')', '[', ']')) }.filter { it.isNotEmpty() }.toSet()

    private fun stripVariantTags(raw: String): String = raw.replace(variantTagRegex, " ")

    private fun normalizeForMatch(input: String): String {
        var text = input.take(1024).lowercase()
        text = text.replace(bracketRegex, " ")
        text = text.replace(featuredRegex, " ")
        text = text.replace(nonAlphanumericRegex, " ")
        return text.trim().replace(WHITESPACE_REGEX, " ")
    }

    private fun splitArtistTokens(artist: String): List<String> =
        artist.split(artistSplitRegex).map { normalizeForMatch(it) }.filter { it.isNotEmpty() }

    private fun tokensMatch(a: String, b: String): Boolean = a == b || a.contains(b) || b.contains(a) || similarity(a, b) >= 0.82

    private fun artistMatchScore(target: List<String>, result: List<String>): Double {
        if (target.isEmpty() || result.isEmpty()) return 0.0
        val matchedTarget = target.count { t -> result.any { r -> tokensMatch(t, r) } }
        val matchedResult = result.count { r -> target.any { t -> tokensMatch(t, r) } }
        return maxOf(matchedTarget.toDouble() / target.size, matchedResult.toDouble() / result.size)
    }

    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        return 1.0 - MusicMatching.levenshteinDistance(a, b).toDouble() / maxOf(a.length, b.length)
    }

    private fun cleanTitle(title: String): String {
        var cleaned = title.trim()
        for (pattern in titleCleanupPatterns) cleaned = cleaned.replace(pattern, "")
        return cleaned.trim()
    }

    private fun cleanArtist(artist: String): String {
        var cleaned = artist.trim()
        for (separator in artistSeparators) {
            if (cleaned.contains(separator, ignoreCase = true)) {
                cleaned = cleaned.split(separator, ignoreCase = true, limit = 2)[0]
                break
            }
        }
        return cleaned.trim()
    }

    private inner class AppleTokenManager(private val client: OkHttpClient) {
        private var cachedToken: String? = null
        private val mutex = Mutex()

        suspend fun getToken(): String =
            mutex.withLock {
                cachedToken?.let { return it }
                val mainPage = LyricsHttp.get(
                    "https://beta.music.apple.com",
                    maxBytes = 1024 * 1024,
                    client = client,
                ) ?: error("Apple Music page unavailable")
                val indexJs = Regex("""/assets/index~[^/]+\.js""").find(mainPage)?.value
                    ?: error("Could not find Apple Music index JS")
                val js = LyricsHttp.get(
                    "https://beta.music.apple.com$indexJs",
                    maxBytes = 8 * 1024 * 1024,
                    client = client,
                ) ?: error("Apple Music script unavailable")
                val token = Regex("""eyJ[A-Za-z0-9\-_=]+\.[A-Za-z0-9\-_=]+\.[A-Za-z0-9\-_=]+""").find(js)?.value
                    ?: error("Could not find Apple Music token")
                cachedToken = token
                token
            }

        fun clearToken() {
            cachedToken = null
        }
    }

    private companion object {
        val mixedRegex = Regex("""\bmixed\b""")
        val remixRegex = Regex("""\bremix\b""")
        val bracketRegex = Regex("""\(.*?\)|\[.*?]|【.*?】""")
        val featuredRegex = Regex("""\bfeat\.?.*$|\bft\.?.*$""")
        val nonAlphanumericRegex = Regex("""[^a-z0-9]+""")
        val artistSplitRegex = Regex("""(?i),|&|\+|/|\bx\b|\bvs\.?\b|\band\b|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b""")
        const val APPLE_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:95.0) Gecko/20100101 Firefox/95.0"
        val titleCleanupPatterns =
            listOf(
                Regex("""\s*\(.*?(official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?\)""", RegexOption.IGNORE_CASE),
                Regex("""\s*\[.*?(official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?]""", RegexOption.IGNORE_CASE),
                Regex("""\s*【.*?】"""),
                Regex("""\s*\|.*$"""),
                Regex("""\s*-\s*(official|video|audio|lyrics|lyric|visualizer).*$""", RegexOption.IGNORE_CASE),
                Regex("""\s*\(feat\..*?\)""", RegexOption.IGNORE_CASE),
                Regex("""\s*\(ft\..*?\)""", RegexOption.IGNORE_CASE),
                Regex("""\s*feat\..*$""", RegexOption.IGNORE_CASE),
                Regex("""\s*ft\..*$""", RegexOption.IGNORE_CASE),
                Regex("""\s*\([^)]*\d{4}[^)]*\)""", RegexOption.IGNORE_CASE),
            )
        val artistSeparators = listOf(" & ", " and ", ", ", " x ", " X ", " feat. ", " feat ", " ft. ", " ft ", " featuring ", " with ")
        val variantTagRegex =
            Regex(
                """\((?:[^()]*\b(?:ver\.?|version|remix|acoustic|live|instrumental|extended|radio\s*edit|remaster(?:ed)?|clean|explicit|english|japanese|korean|chinese|mandarin|cantonese|spanish|thai|vietnamese|german|french|italian|portuguese|russian|hindi|indonesian|malay|arabic|filipino|tagalog)\b[^()]*)\)""" +
                    """|\[(?:[^\[\]]*\b(?:ver\.?|version|remix|acoustic|live|instrumental|extended|radio\s*edit|remaster(?:ed)?|clean|explicit|english|japanese|korean|chinese|mandarin|cantonese|spanish|thai|vietnamese|german|french|italian|portuguese|russian|hindi|indonesian|malay|arabic|filipino|tagalog)\b[^\[\]]*)]""",
                RegexOption.IGNORE_CASE,
            )
    }
}

@Serializable
private data class PaxsenixSearchResult(
    val id: String,
    val trackName: String = "",
    val artistName: String = "",
    val albumName: String? = null,
    val durationMs: Long? = null,
)

@Serializable
private data class PaxsenixLyricsResponse(
    val type: String? = null,
    val content: List<PaxsenixLyricsContent> = emptyList(),
    val elrc: String? = null,
    val elrcMultiPerson: String? = null,
    val ttmlContent: String? = null,
    val plain: String? = null,
)

@Serializable
private data class PaxsenixLyricsContent(
    val timestamp: Long = 0,
    val endtime: Long = 0,
    val duration: Long = 0,
    val structure: String? = null,
    val text: List<PaxsenixLyricText> = emptyList(),
    val background: Boolean = false,
    val backgroundText: List<PaxsenixLyricText> = emptyList(),
    val oppositeTurn: Boolean = false,
)

@Serializable
private data class PaxsenixLyricText(
    val text: String,
    val timestamp: Long,
    val endtime: Long,
    val duration: Long = 0,
    val part: Boolean = false,
)

@Serializable
private data class AppleMusicSearchResponse(
    val results: AppleMusicResults,
    val resources: AppleMusicResources? = null,
)

@Serializable
private data class AppleMusicResults(val songs: AppleMusicSongsResult? = null)

@Serializable
private data class AppleMusicSongsResult(val data: List<AppleMusicSongData> = emptyList())

@Serializable
private data class AppleMusicSongData(val id: String)

@Serializable
private data class AppleMusicResources(val songs: Map<String, AppleMusicSongDetail>? = null)

@Serializable
private data class AppleMusicSongDetail(val attributes: AppleMusicSongAttributes)

@Serializable
private data class AppleMusicSongAttributes(
    val name: String,
    val artistName: String,
    val albumName: String? = null,
    val durationInMillis: Long? = null,
)

internal fun paxsenixLyricsJsonToMlx(
    jsonText: String,
    title: String,
    artist: String,
): String? {
    val response = providerJson.decodeFromString<PaxsenixLyricsResponse>(jsonText)
    if (response.type.equals("None", ignoreCase = true)) {
        response.plain?.takeIf { it.isNotBlank() }?.let { return plainToMlx(it, title, artist) }
    }
    response.ttmlContent?.takeIf { it.isNotBlank() }?.let { ttml ->
        parseTtmlToMlx(ttml, title, artist, "Paxsenix").takeIf { it.isNotBlank() }?.let { return it }
    }
    response.elrcMultiPerson?.takeIf { it.isNotBlank() }?.let { elrc ->
        enhancedLrcToMlx(elrc, title, artist, "Paxsenix")?.let { return it }
    }
    response.elrc?.takeIf { it.isNotBlank() }?.let { elrc ->
        lrcToMlx(elrc, title, artist)?.let { return it }
    }
    response.plain?.takeIf { it.isNotBlank() }?.let { plain ->
        return plainToMlx(plain, title, artist)
    }
    return contentToMlx(response.content, title, artist)
}

private fun plainToMlx(plain: String, title: String?, artist: String?): String =
    MlxBuilder()
        .meta("Paxsenix")
        .song(title = title, artist = artist)
        .apply { plain.lines().forEach { line -> if (line.isNotBlank()) unsyncedLine(line.trim()) } }
        .build()

private fun contentToMlx(content: List<PaxsenixLyricsContent>, title: String, artist: String): String? {
    if (content.isEmpty()) return null
    val builder =
        MlxBuilder()
            .meta("Paxsenix")
            .song(title = title, artist = artist)
            .agent("v1", AgentType.PERSON)
            .agent("v2", AgentType.PERSON)
    var hasLyrics = false
    var index = 0
    while (index < content.size) {
        val line = content[index]
        val next = content.getOrNull(index + 1)
        val words = line.text.toMlxWords()
        val lineEnd = line.endtime.takeIf { it > line.timestamp }
            ?: (line.timestamp + line.duration).takeIf { it > line.timestamp }
            ?: line.timestamp
        val nextWords = next?.text?.toMlxWords().orEmpty()
        val nextEnd = next?.let {
            it.endtime.takeIf { end -> end > it.timestamp }
                ?: (it.timestamp + it.duration).takeIf { end -> end > it.timestamp }
                ?: it.timestamp
        } ?: 0L
        val nextIsInlineBackground =
            next != null && !line.background && line.backgroundText.isEmpty() && words.isNotEmpty() && nextWords.isNotEmpty() &&
                (
                    next.background ||
                        (
                            next.backgroundText.isEmpty() && line.structure == next.structure &&
                                line.oppositeTurn == next.oppositeTurn && next.timestamp < lineEnd && nextEnd > lineEnd
                            )
                    )
        val bgWords = if (nextIsInlineBackground) nextWords else line.backgroundText.toMlxWords()
        val text = words.toPlainText()
        val start = line.timestamp
        val end = maxOf(lineEnd, bgWords.maxOfOrNull { it.endMs } ?: lineEnd)
        val agent = if (line.oppositeTurn) "v2" else "v1"
        when {
            words.isNotEmpty() && end > start -> builder.line(start, end, agent, words, bgWords.takeIf { it.isNotEmpty() })
            text.isNotBlank() && end > start -> builder.line(start, end, text, agent)
            text.isNotBlank() -> builder.line(start, text)
        }
        hasLyrics = hasLyrics || text.isNotBlank() || words.isNotEmpty()
        index += if (nextIsInlineBackground) 2 else 1
    }
    return builder.build().takeIf { hasLyrics }
}

private fun List<PaxsenixLyricText>.toMlxWords(): List<MlxWord> {
    val nonBlank = filter { it.text.isNotBlank() }
    val anyExplicitSpace = nonBlank.any { it.text.first().isWhitespace() || it.text.last().isWhitespace() }
    return nonBlank.mapIndexed { index, word ->
        val rawText = word.text
        val nextStartsWithSpace = nonBlank.getOrNull(index + 1)?.text?.firstOrNull()?.isWhitespace() == true
        val hasSpace =
            rawText.last().isWhitespace() ||
                nextStartsWithSpace ||
                (!anyExplicitSpace && !word.part && index < nonBlank.lastIndex)
        MlxWord(rawText.trim(), word.timestamp, word.endtime, hasSpace)
    }
}

private fun List<MlxWord>.toPlainText(): String =
    joinToString("") { word -> word.text + if (word.hasTrailingSpace) " " else "" }.trim()
