package com.usic.player.data

import com.usic.player.data.ytm.YtmExploreData
import com.usic.player.data.ytm.YtmHomeData
import com.usic.player.model.ArtistSummary
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.MoodId
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import com.usic.player.model.pickPalette
import com.usic.player.nativebridge.RustCoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder
import kotlin.math.abs

data class GuestMusicFeed(
    val tracks: List<Track>,
    val quickPicks: List<Track>,
    val trending: List<Track>,
    val playlists: List<Playlist>,
    val artists: List<ArtistSummary>,
)

object MusicApi {
    private const val MAX_LYRICS_CACHE = 25

    private val client get() = AppHttpClient.client

    private val json = Json { ignoreUnknownKeys = true }

    private val lyricsCache = LinkedHashMap<String, List<LyricLine>>(16, 0.75f, true)

    fun getLyricsCacheCount(): Int = synchronized(lyricsCache) { lyricsCache.size }

    fun clearLyricsCache(): Int = synchronized(lyricsCache) {
        val count = lyricsCache.size
        lyricsCache.clear()
        count
    }

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")

    internal fun parseDurationMs(raw: String?): Long? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        if (':' in clean) {
            val parts = clean.split(':').mapNotNull { it.toLongOrNull() }
            if (parts.size == 2) return (parts[0] * 60L + parts[1]).takeIf { it > 0L }?.times(1_000L)
            if (parts.size == 3) return (parts[0] * 3600L + parts[1] * 60L + parts[2]).takeIf { it > 0L }?.times(1_000L)
            return null
        }
        return clean.toLongOrNull()?.takeIf { it > 0L }
    }

    private fun getString(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "UsicAndroid/1.0")
            .build()
        return client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use null
            res.body?.string()
        }
    }

    private fun inferMoods(genre: String, title: String): List<MoodId> {
        val text = "$genre $title".lowercase()
        val moods = mutableListOf(MoodId.AUTOPLAY)
        if (Regex("workout|gym|bass|dubstep|trap|hard|run|drum|phonk").containsMatchIn(text)) {
            moods.add(MoodId.WORKOUT)
        }
        if (Regex("house|trance|edm|electronic|dance|electro|techno|pop|remix").containsMatchIn(text)) {
            moods.add(MoodId.ENERGIZE)
        }
        if (Regex("indie|funk|disco|soul|happy|feel|sun|pop|r&b").containsMatchIn(text)) {
            moods.add(MoodId.FEEL_GOOD)
        }
        if (Regex("ambient|chill|lo-?fi|acoustic|piano|sleep|jazz|calm|relax").containsMatchIn(text)) {
            moods.add(MoodId.RELAX)
        }
        if (moods.size == 1) moods.add(MoodId.FEEL_GOOD)
        return moods
    }

    private fun JsonElement?.str(): String? = runCatching { this?.jsonPrimitive?.contentOrNull }.getOrNull()

    /**
     * Builds the anonymous guest home feed from live YouTube Music Home + Explore data.
     */
    fun buildGuestMusicFeed(home: YtmHomeData, explore: YtmExploreData): GuestMusicFeed {
        val homeTracks = (home.quickPicks + home.trending + home.shelves.flatMap { it.tracks })
            .distinctBy { it.youtubeVideoId ?: it.id }
        val exploreTracks = (explore.tracks + explore.shelves.flatMap { it.tracks })
            .distinctBy { it.youtubeVideoId ?: it.id }
        val seen = HashSet<String>()
        val allTracks = (homeTracks + exploreTracks).filter { seen.add(it.id) }
        val quickPicks = (home.quickPicks + homeTracks).distinctBy { it.id }.take(24).ifEmpty { allTracks.take(24) }
        val quickIds = quickPicks.map { it.id }.toSet()
        val trending = (home.trending + exploreTracks + homeTracks)
            .distinctBy { it.id }
            .filterNot { it.id in quickIds }
            .ifEmpty { allTracks.drop(quickIds.size) }
            .take(30)

        val playlists = (home.playlists + explore.playlists + explore.shelves.flatMap { it.playlists })
            .distinctBy { it.id }
            .take(20)

        val artists = linkedMapOf<String, ArtistSummary>()
        for (a in explore.artists) {
            val key = a.browseId.ifBlank { a.name.lowercase() }
            if (!artists.containsKey(key)) {
                artists[key] = ArtistSummary(
                    id = a.browseId.ifBlank { "artist-${a.name.lowercase().replace(Regex("\\s+"), "-")}" },
                    name = a.name,
                    artworkUrl = a.artworkUrl,
                )
            }
        }
        for (t in allTracks) {
            val key = t.artist.lowercase()
            if (key.isNotBlank() && !artists.containsKey(key)) {
                artists[key] = ArtistSummary(
                    id = "artist-${key.replace(Regex("\\s+"), "-")}",
                    name = t.artist,
                    artworkUrl = t.artworkUrl,
                )
            }
            if (artists.size >= 16) break
        }

        return GuestMusicFeed(
            tracks = allTracks,
            quickPicks = quickPicks,
            trending = trending,
            playlists = playlists,
            artists = artists.values.toList(),
        )
    }

    // ---------- Synced Lyrics via LRCLIB (lrclib.net) ----------

    private fun cleanLyricsQuery(rawTitle: String, rawArtist: String): Pair<String, String> {
        var title = rawTitle
            .replace(Regex("\\s*[(\\[](?:official\\s*(?:music\\s*)?(?:video|audio|lyric\\s*video|visualizer)|lyrics?|audio|hd|4k|hq|explicit|remastered(?:\\s*\\d+)?|live|mv)[)\\]]\\s*", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s*(?:ft\\.?|feat\\.?)\\s+[^(\\[\\-|]+", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        var artist = rawArtist
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("VEVO$"), "")
            .replace(Regex("\\s*(?:Official|Music)$", RegexOption.IGNORE_CASE), "")
            .trim()

        val dashSplit = Regex("^(.+?)\\s+[-–—]\\s+(.+)$").find(title)
        if (dashSplit != null) {
            val a = dashSplit.groupValues[1].trim()
            val t = dashSplit.groupValues[2].trim()
            if (a.length >= 2 && t.length >= 2) {
                artist = a
                title = t
            }
        }
        return title to artist
    }

    private fun parseLrcTimestamp(minStr: String, secStr: String, fracStr: String): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val frac = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return min * 60_000L + sec * 1_000L + frac
    }

    private fun parseLrc(lrc: String, fallbackDurationMs: Long): List<LyricLine> {
        val wordRe = Regex("<(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?>\\s*([^<]+)")
        val hasEnhancedWordTags = wordRe.containsMatchIn(lrc)

        if (!hasEnhancedWordTags) {
            val nativeParsed = RustCoreBridge.parseLrcLyrics(lrc)
            return nativeParsed.lines.mapIndexed { idx, line ->
                val endMs = if (idx + 1 < nativeParsed.lines.size) {
                    maxOf(line.timeMs + 400L, line.endTimeMs)
                } else {
                    maxOf(line.timeMs + 4000L, maxOf(line.endTimeMs, fallbackDurationMs))
                }
                val split = line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
                val span = maxOf(400L, endMs - line.timeMs)
                val perWord = span.toFloat() / split.size.coerceAtLeast(1)
                val words = split.mapIndexed { wi, w ->
                    LyricWord(
                        text = w,
                        startMs = line.timeMs + (wi * perWord).toLong(),
                        endMs = line.timeMs + ((wi + 1) * perWord).toLong(),
                    )
                }
                LyricLine(
                    startMs = line.timeMs,
                    endMs = endMs,
                    text = line.text,
                    words = words,
                )
            }
        }

        val tagRe = Regex("\\[(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?]")
        val lines = mutableListOf<LyricLine>()

        for (raw in lrc.lineSequence()) {
            val matches = tagRe.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val timestamps = matches.map { parseLrcTimestamp(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
            val rawBody = raw.replace(tagRe, "").trim()
            if (rawBody.isEmpty()) continue

            val enhancedWords = if (timestamps.size == 1) {
                wordRe.findAll(rawBody).mapNotNull { wm ->
                    val ws = parseLrcTimestamp(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3])
                    val wt = wm.groupValues[4].trim()
                    if (wt.isNotEmpty()) LyricWord(wt, ws, ws + 350L) else null
                }.toList()
            } else {
                emptyList()
            }

            val cleanText = rawBody.replace(Regex("<\\d{1,3}:\\d{2}(?:\\.\\d{1,3})?>"), "")
                .replace(Regex("\\s+"), " ").trim()
            if (cleanText.isEmpty()) continue

            for (startMs in timestamps) {
                lines.add(LyricLine(startMs, startMs + 4000L, cleanText, enhancedWords))
            }
        }

        val sorted = lines.sortedBy { it.startMs }
        return sorted.mapIndexed { idx, line ->
            val nextStart = if (idx + 1 < sorted.size) sorted[idx + 1].startMs else maxOf(line.startMs + 4000L, fallbackDurationMs)
            val endMs = maxOf(line.startMs + 400L, nextStart)
            val words = if (line.words.isNotEmpty()) {
                line.words.mapIndexed { wi, w ->
                    val wEnd = if (wi + 1 < line.words.size) line.words[wi + 1].startMs else endMs
                    w.copy(endMs = maxOf(w.startMs + 60L, wEnd))
                }
            } else {
                val split = line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
                val span = maxOf(400L, endMs - line.startMs)
                val perWord = span.toFloat() / split.size.coerceAtLeast(1)
                split.mapIndexed { wi, w ->
                    LyricWord(
                        text = w,
                        startMs = line.startMs + (wi * perWord).toLong(),
                        endMs = line.startMs + ((wi + 1) * perWord).toLong(),
                    )
                }
            }
            line.copy(endMs = endMs, words = words)
        }
    }

    private fun buildPlainLyrics(plain: String, durationMs: Long): List<LyricLine> {
        val split = plain.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (split.isEmpty()) return emptyList()
        val step = maxOf(2500L, (if (durationMs > 0) durationMs else 180_000L) / split.size)
        return split.mapIndexed { idx, text ->
            val startMs = idx * step
            val endMs = (idx + 1) * step
            val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
            val perWord = (endMs - startMs).toFloat() / words.size.coerceAtLeast(1)
            LyricLine(
                startMs = startMs,
                endMs = endMs,
                text = text,
                words = words.mapIndexed { wi, w ->
                    LyricWord(w, startMs + (wi * perWord).toLong(), startMs + ((wi + 1) * perWord).toLong())
                },
            )
        }
    }

    suspend fun fetchSyncedLyrics(title: String, artist: String, durationMs: Long): List<LyricLine> =
        withContext(Dispatchers.IO) {
            val (cleanTitle, cleanArtist) = cleanLyricsQuery(title, artist)
            val cacheKey = "$cleanArtist::$cleanTitle".lowercase()
            synchronized(lyricsCache) {
                lyricsCache[cacheKey]?.let { return@withContext it }
            }

            val targetSec = ((if (durationMs > 0) durationMs else 180_000L) / 1000L).toInt()
            var parsed: List<LyricLine> = emptyList()

            runCatching {
                if (cleanArtist.isNotEmpty() && cleanTitle.isNotEmpty()) {
                    val durParam = if (targetSec in 11..1199) "&duration=$targetSec" else ""
                    val url = "https://lrclib.net/api/get?track_name=${encode(cleanTitle)}&artist_name=${encode(cleanArtist)}$durParam"
                    getString(url)?.let { body ->
                        val rec = json.parseToJsonElement(body).jsonObject
                        val synced = rec["syncedLyrics"].str()
                        val plain = rec["plainLyrics"].str()
                        parsed = when {
                            !synced.isNullOrBlank() -> parseLrc(synced, durationMs)
                            !plain.isNullOrBlank() -> buildPlainLyrics(plain, durationMs)
                            else -> emptyList()
                        }
                    }
                }

                if (parsed.isEmpty()) {
                    val queries = buildList {
                        if (cleanArtist.isNotEmpty() && cleanTitle.isNotEmpty()) {
                            add("track_name=${encode(cleanTitle)}&artist_name=${encode(cleanArtist)}")
                        }
                        add("q=${encode("$cleanArtist $cleanTitle".trim())}")
                        if (cleanTitle != title) add("q=${encode(cleanTitle)}")
                    }
                    var bestList: List<JsonObject> = emptyList()
                    for (q in queries) {
                        val body = getString("https://lrclib.net/api/search?$q") ?: continue
                        val list = json.parseToJsonElement(body).jsonArray.mapNotNull { it as? JsonObject }
                        if (list.isNotEmpty()) {
                            bestList = list
                            if (list.any { !it["syncedLyrics"].str().isNullOrBlank() }) break
                        }
                    }
                    val syncedCandidates = bestList.filter { !it["syncedLyrics"].str().isNullOrBlank() }
                    if (syncedCandidates.isNotEmpty()) {
                        val best = syncedCandidates.minByOrNull { r ->
                            val d = r["duration"]?.jsonPrimitive?.doubleOrNull?.toInt() ?: return@minByOrNull 9999
                            abs(d - targetSec)
                        }
                        parsed = parseLrc(best?.get("syncedLyrics").str().orEmpty(), durationMs)
                    } else {
                        val plain = bestList.firstOrNull { !it["plainLyrics"].str().isNullOrBlank() }?.get("plainLyrics").str()
                        if (!plain.isNullOrBlank()) {
                            parsed = buildPlainLyrics(plain, durationMs)
                        }
                    }
                }
            }

            synchronized(lyricsCache) {
                if (lyricsCache.size >= MAX_LYRICS_CACHE) {
                    val eldest = lyricsCache.keys.firstOrNull()
                    if (eldest != null) lyricsCache.remove(eldest)
                }
                lyricsCache[cacheKey] = parsed
            }
            parsed
        }
}
