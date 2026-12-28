package com.usic.player.data

import com.usic.player.model.ArtistSummary
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.MoodId
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import com.usic.player.model.pickPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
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
    private const val AUDIUS_BASE = "https://discoveryprovider.audius.co/v1"
    private const val AUDIUS_APP = "UsicMusic"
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

    suspend fun fetchItunesTopSongs(limit: Int = 30, genreId: Int? = null): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val url = if (genreId != null) {
                "https://itunes.apple.com/us/rss/topsongs/limit=$limit/genre=$genreId/json"
            } else {
                "https://itunes.apple.com/us/rss/topsongs/limit=$limit/json"
            }
            val body = getString(url) ?: return@withContext emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            val entries = root["feed"]?.jsonObject?.get("entry")?.jsonArray ?: return@withContext emptyList()
            entries.mapNotNull { entryEl ->
                val entry = entryEl as? JsonObject ?: return@mapNotNull null
                val id = entry["id"]?.jsonObject?.get("attributes")?.jsonObject?.get("im:id").str()
                    ?: return@mapNotNull null
                val linkEl = entry["link"]
                val links = when (linkEl) {
                    is JsonArray -> linkEl.mapNotNull { it as? JsonObject }
                    is JsonObject -> listOf(linkEl)
                    else -> emptyList()
                }
                val enclosure = links.firstOrNull { l ->
                    val attrs = l["attributes"]?.jsonObject
                    attrs?.get("rel").str() == "enclosure" ||
                        attrs?.get("type").str()?.startsWith("audio/") == true
                }
                val audioUrl = enclosure?.get("attributes")?.jsonObject?.get("href").str()
                    ?: return@mapNotNull null

                val images = entry["im:image"]?.jsonArray
                val bestImg = images?.lastOrNull()?.jsonObject?.get("label").str()
                val artworkUrl = bestImg?.replace(Regex("/\\d+x\\d+bb\\.(png|jpg)$", RegexOption.IGNORE_CASE), "/600x600bb.$1")
                val genre = entry["category"]?.jsonObject?.get("attributes")?.jsonObject?.get("term").str()
                    ?: "Pop"
                val title = entry["im:name"]?.jsonObject?.get("label").str()?.trim().orEmpty().ifEmpty { "Untitled" }
                val artist = entry["im:artist"]?.jsonObject?.get("label").str()?.trim().orEmpty().ifEmpty { "Artist" }
                val album = entry["im:collection"]?.jsonObject?.get("im:name")?.jsonObject?.get("label").str()?.trim().orEmpty().ifEmpty { "Single" }
                val releaseStr = entry["im:releaseDate"]?.jsonObject?.get("label").str()
                val year = releaseStr?.take(4)?.toIntOrNull() ?: 2025
                val durationMs =
                    parseDurationMs(entry["im:duration"]?.jsonObject?.get("label").str())
                        ?: 30_000L
                val (c1, c2) = pickPalette(id)

                Track(
                    id = "itn-$id",
                    title = title,
                    artist = artist,
                    album = album,
                    year = year,
                    durationMs = durationMs,
                    moods = inferMoods(genre, "$title $artist"),
                    genre = genre,
                    accent = c1,
                    accentSecondary = c2,
                    artworkUrl = artworkUrl,
                    audioUrl = audioUrl,
                    source = TrackSource.ITUNES,
                    qualityLabel = "Apple Preview · DSP Ready",
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchAudiusTrending(genre: String? = null): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val url = if (!genre.isNullOrBlank()) {
                "$AUDIUS_BASE/tracks/trending?genre=${encode(genre)}&limit=25&app_name=$AUDIUS_APP"
            } else {
                "$AUDIUS_BASE/tracks/trending?limit=30&app_name=$AUDIUS_APP"
            }
            val body = getString(url) ?: return@withContext emptyList()
            parseAudiusList(body)
        }.getOrDefault(emptyList())
    }

    suspend fun searchAudiusTracks(query: String): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$AUDIUS_BASE/tracks/search?query=${encode(query)}&app_name=$AUDIUS_APP"
            val body = getString(url) ?: return@withContext emptyList()
            parseAudiusList(body).take(15)
        }.getOrDefault(emptyList())
    }

    private fun parseAudiusList(body: String): List<Track> {
        val root = json.parseToJsonElement(body).jsonObject
        val data = root["data"]?.jsonArray ?: return emptyList()
        return data.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"].str() ?: return@mapNotNull null
            val streamable = obj["is_streamable"]?.jsonPrimitive?.booleanOrNull ?: true
            val accessStream = obj["access"]?.jsonObject?.get("stream")?.jsonPrimitive?.booleanOrNull ?: true
            val hasConditions = obj["stream_conditions"] != null && obj["stream_conditions"].toString() != "null"
            if (!streamable || !accessStream || hasConditions) return@mapNotNull null

            val durSec = obj["duration"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if (durSec < 25 || durSec > 900) return@mapNotNull null

            val title = obj["title"].str()?.trim().orEmpty().ifEmpty { "Untitled Track" }
            val artist = obj["user"]?.jsonObject?.get("name").str()?.trim().orEmpty().ifEmpty { "Independent Artist" }
            val genre = obj["genre"].str().orEmpty().ifEmpty { "Electronic" }
            val mood = obj["mood"].str().orEmpty()
            val artObj = obj["artwork"]?.jsonObject
            val artworkUrl = artObj?.get("480x480").str()
                ?: artObj?.get("1000x1000").str()
                ?: artObj?.get("150x150").str()
            val year = obj["release_date"].str()?.take(4)?.toIntOrNull() ?: 2025
            val (c1, c2) = pickPalette(id)

            Track(
                id = "aud-$id",
                title = title,
                artist = artist,
                album = genre,
                year = year,
                durationMs = durSec * 1000L,
                moods = inferMoods(genre, "$title $mood"),
                genre = genre,
                accent = c1,
                accentSecondary = c2,
                artworkUrl = artworkUrl,
                audioUrl = "$AUDIUS_BASE/tracks/${encode(id)}/stream?app_name=$AUDIUS_APP",
                source = TrackSource.AUDIUS,
                qualityLabel = "MP3 Stream · DSP Ready",
            )
        }
    }

    suspend fun searchItunesTracks(query: String): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://itunes.apple.com/search?term=${encode(query)}&media=music&entity=song&limit=12"
            val body = getString(url) ?: return@withContext emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            val results = root["results"]?.jsonArray ?: return@withContext emptyList()
            results.mapNotNull { el ->
                val r = el as? JsonObject ?: return@mapNotNull null
                val previewUrl = r["previewUrl"].str() ?: return@mapNotNull null
                val id = r["trackId"].str() ?: return@mapNotNull null
                val title = r["trackName"].str().orEmpty().ifEmpty { "Untitled" }
                val artist = r["artistName"].str().orEmpty().ifEmpty { "Artist" }
                val album = r["collectionName"].str().orEmpty().ifEmpty { "Single" }
                val genre = r["primaryGenreName"].str().orEmpty().ifEmpty { "Music" }
                val art = r["artworkUrl100"].str()?.replace("100x100bb", "600x600bb")
                val year = r["releaseDate"].str()?.take(4)?.toIntOrNull() ?: 2025
                val durationMs =
                    r["trackTimeMillis"].str()?.toLongOrNull()?.takeIf { it > 0L }
                        ?: 30_000L
                val (c1, c2) = pickPalette(id)

                Track(
                    id = "itn-$id",
                    title = title,
                    artist = artist,
                    album = album,
                    year = year,
                    durationMs = durationMs,
                    moods = inferMoods(genre, title),
                    genre = genre,
                    accent = c1,
                    accentSecondary = c2,
                    artworkUrl = art,
                    audioUrl = previewUrl,
                    source = TrackSource.ITUNES,
                    qualityLabel = "AAC 30s Preview · DSP Ready",
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchGuestMusicFeed(): GuestMusicFeed = coroutineScope {
        val topChartsDef = async { fetchItunesTopSongs(30) }
        val popDef = async { fetchItunesTopSongs(15, 14) }
        val hipHopDef = async { fetchItunesTopSongs(15, 18) }
        val electroDef = async { fetchItunesTopSongs(15, 7) }
        val audiusDef = async { fetchAudiusTrending() }

        val topCharts = topChartsDef.await()
        val popHits = popDef.await()
        val hipHopHits = hipHopDef.await()
        val electronicHits = electroDef.await()
        val audius = audiusDef.await()

        val seen = HashSet<String>()
        fun dedupe(list: List<Track>): List<Track> = list.filter { seen.add(it.id) }

        val uniqueCharts = dedupe(topCharts)
        val uniquePop = dedupe(popHits)
        val uniqueHipHop = dedupe(hipHopHits)
        val uniqueElectronic = dedupe(electronicHits)
        val uniqueAudius = dedupe(audius)

        val allTracks = uniqueCharts + uniquePop + uniqueHipHop + uniqueElectronic + uniqueAudius
        val quickPicks = uniqueCharts.take(12) + uniquePop.take(6) + uniqueAudius.take(6)
        val trending = uniqueCharts.drop(12) + uniqueHipHop.take(8) + uniqueAudius.take(10)

        val playlists = mutableListOf<Playlist>()
        val now = System.currentTimeMillis()
        if (uniqueCharts.isNotEmpty()) {
            val subset = uniqueCharts.take(20)
            playlists.add(
                Playlist(
                    id = "guest-top-charts",
                    name = "Today's Top Hits",
                    description = "Live top-charting tracks right now",
                    trackIds = uniqueCharts.map { it.id },
                    tracks = subset,
                    itemCount = subset.size,
                    artworkUrl = uniqueCharts.firstOrNull()?.artworkUrl,
                    accent = "#fa2d48",
                    accentSecondary = "#8f1d4e",
                    createdAt = now,
                    source = "local",
                )
            )
        }
        val popMix = (uniquePop + popHits).distinctBy { it.id }.take(15)
        if (popMix.isNotEmpty()) {
            playlists.add(
                Playlist(
                    id = "guest-pop-mix",
                    name = "Pop Replay",
                    description = "Popular pop hits & rising favorites",
                    trackIds = popMix.map { it.id },
                    tracks = popMix,
                    itemCount = popMix.size,
                    artworkUrl = popMix.firstOrNull()?.artworkUrl,
                    accent = "#38bdf8",
                    accentSecondary = "#312e81",
                    createdAt = now - 1000L,
                    source = "local",
                )
            )
        }
        val hipHopMix = (uniqueHipHop + hipHopHits).distinctBy { it.id }.take(15)
        if (hipHopMix.isNotEmpty()) {
            playlists.add(
                Playlist(
                    id = "guest-hiphop-mix",
                    name = "Hip-Hop & Rap Wave",
                    description = "Trending hip-hop & rap chart selections",
                    trackIds = hipHopMix.map { it.id },
                    tracks = hipHopMix,
                    itemCount = hipHopMix.size,
                    artworkUrl = hipHopMix.firstOrNull()?.artworkUrl,
                    accent = "#f97316",
                    accentSecondary = "#dc2626",
                    createdAt = now - 2000L,
                    source = "local",
                )
            )
        }
        val electroMix = (uniqueElectronic + uniqueAudius).distinctBy { it.id }.take(15)
        if (electroMix.isNotEmpty()) {
            playlists.add(
                Playlist(
                    id = "guest-electronic-mix",
                    name = "Electronic & Full Streams",
                    description = "Full-length Audius streams & electronic hits",
                    trackIds = electroMix.map { it.id },
                    tracks = electroMix,
                    itemCount = electroMix.size,
                    artworkUrl = electroMix.firstOrNull()?.artworkUrl,
                    accent = "#a855f7",
                    accentSecondary = "#4c1d95",
                    createdAt = now - 3000L,
                    source = "local",
                )
            )
        }

        val artistMap = LinkedHashMap<String, ArtistSummary>()
        for (t in allTracks) {
            if (!artistMap.containsKey(t.artist)) {
                artistMap[t.artist] = ArtistSummary(
                    id = "artist-${t.artist.lowercase().replace(Regex("\\s+"), "-")}",
                    name = t.artist,
                    artworkUrl = t.artworkUrl,
                )
            }
            if (artistMap.size >= 16) break
        }

        GuestMusicFeed(
            tracks = allTracks,
            quickPicks = quickPicks.ifEmpty { allTracks },
            trending = trending.ifEmpty { allTracks },
            playlists = playlists,
            artists = artistMap.values.toList(),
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
        val tagRe = Regex("\\[(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?]")
        val wordRe = Regex("<(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?>\\s*([^<]+)")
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
