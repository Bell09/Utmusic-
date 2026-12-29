package com.usic.player.data.lyrics

import android.content.Context
import android.util.Base64
import com.usic.player.data.AppHttpClient
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import kotlin.math.abs

@Serializable
data class CachedLyrics(
    val lines: List<LyricLine>,
    val provider: String,
    val savedAtMs: Long = System.currentTimeMillis(),
    val wordSynced: Boolean = false,
    val cacheVersion: Int = 1,
)

private data class ParsedLyrics(
    val lines: List<LyricLine>,
    val wordSynced: Boolean,
    val credit: String = "",
)

@Serializable
private data class LyricsDisk(
    val entries: Map<String, CachedLyrics> = emptyMap(),
    val offsets: Map<String, Long> = emptyMap(),
)

data class LyricsFetchResult(
    val lines: List<LyricLine>,
    val provider: String,
    val offsetMs: Long,
)

/**
 * Persistent, multi-provider lyrics repository. Providers are tried in quality order
 * (LRCLIB → KuGou → SimpMusic → YouTube Music → lrc.red → BetterLyrics) and successful
 * results plus per-song offsets are stored in a small JSON file for instant offline reuse.
 */
class LyricsRepository(context: Context) {
    private val cacheFile = File(context.applicationContext.filesDir, "lyrics_cache_v1.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private var loaded = false
    private var disk = LyricsDisk()

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        runCatching {
            if (cacheFile.exists()) {
                disk = json.decodeFromString<LyricsDisk>(cacheFile.readText())
            }
        }
    }

    private fun persistLocked() {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(json.encodeToString(disk))
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(json.encodeToString(disk))
                tmp.delete()
            }
        }
    }

    fun count(): Int = synchronized(lock) {
        ensureLoadedLocked()
        disk.entries.size
    }

    fun clear(): Int = synchronized(lock) {
        ensureLoadedLocked()
        val old = disk.entries.size
        disk = disk.copy(entries = emptyMap())
        persistLocked()
        old
    }

    fun getOffset(trackId: String): Long = synchronized(lock) {
        ensureLoadedLocked()
        disk.offsets[trackId] ?: 0L
    }

    fun setOffset(trackId: String, offsetMs: Long) {
        synchronized(lock) {
            ensureLoadedLocked()
            val clamped = offsetMs.coerceIn(-30_000L, 30_000L)
            disk = disk.copy(offsets = disk.offsets + (trackId to clamped))
            persistLocked()
        }
    }

    fun clearOffset(trackId: String) {
        synchronized(lock) {
            ensureLoadedLocked()
            if (trackId in disk.offsets) {
                disk = disk.copy(offsets = disk.offsets - trackId)
                persistLocked()
            }
        }
    }

    suspend fun fetch(
        track: Track,
        force: Boolean = false,
        captions: (suspend () -> String?)? = null,
        remoteLyrics: (suspend () -> List<LyricLine>?)? = null,
    ): LyricsFetchResult = withContext(Dispatchers.IO) {
        val cached = synchronized(lock) {
            ensureLoadedLocked()
            if (force) null else disk.entries[track.id]
        }
        if (cached != null && cached.cacheVersion >= CACHE_VERSION) {
            val resolved = if (cached.wordSynced) cached.lines else cached.lines.map { LyricTiming.retime(it) }
            return@withContext LyricsFetchResult(resolved, cached.provider, getOffset(track.id))
        }

        val (cleanTitle, cleanArtist) = cleanQuery(track.title, track.artist)
        val durationMs = track.durationMs.coerceAtLeast(1_000L)
        val videoId = track.youtubeVideoId.orEmpty()
        // In priority order: among equally detailed results, the earlier one wins.
        val providers: List<Pair<String, suspend () -> ParsedLyrics?>> = buildList {
            add("Unison" to { fetchUnison(videoId, cleanTitle, cleanArtist, durationMs) })
            if (videoId.isNotBlank()) add("Limusic" to { fetchLimusic(videoId, durationMs) })
            add("Paxsenix" to { fetchPaxsenix(cleanTitle, cleanArtist, durationMs) })
            add("BetterLyrics" to { fetchBetterLyrics(cleanTitle, cleanArtist, track.album, durationMs) })
            add("lrc.red" to { fetchLrcred(cleanTitle, cleanArtist, durationMs) })
            if (videoId.isNotBlank()) add("SimpMusic" to { fetchSimpMusic(videoId, durationMs) })
            add("KuGou" to { fetchKugou(cleanTitle, cleanArtist, track.album, durationMs) })
            add("LRCLIB" to { fetchLrclib(cleanTitle, cleanArtist, durationMs) })
            if (remoteLyrics != null) {
                add("YouTube Music" to {
                    remoteLyrics.invoke()?.takeIf { it.isNotEmpty() }?.let { lines ->
                        val hasRealWords = lines.any { it.words.size >= 2 }
                        ParsedLyrics(
                            lines = if (hasRealWords) lines else addWordTimings(lines, durationMs).lines,
                            wordSynced = hasRealWords,
                        )
                    }
                })
            }
            if (captions != null) {
                add("YouTube captions" to { captions.invoke()?.let { parseLrc(it, durationMs) } })
            }
        }

        // Ask every source at once, then keep the most detailed answer.
        var found: ParsedLyrics? = null
        var foundProvider = ""
        var bestQuality = -1
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val jobs = providers.map { (name, load) ->
                name to scope.async { runCatching { load() }.getOrNull() }
            }
            for ((name, job) in jobs) {
                val parsed = withTimeoutOrNull(12_000L) { job.await() } ?: continue
                if (parsed.lines.isEmpty()) continue
                val quality = when {
                    parsed.lines.any { line -> line.words.any { it.syllables.isNotEmpty() } } -> 2
                    parsed.wordSynced -> 1
                    else -> 0
                }
                if (quality > bestQuality) {
                    bestQuality = quality
                    found = parsed
                    foundProvider = if (parsed.credit.isBlank()) name else "$name · ${parsed.credit}"
                }
                if (quality == 2) break
            }
        } finally {
            scope.cancel()
        }

        val finalLines = found?.lines.orEmpty()
        val finalWordSynced = found?.wordSynced == true
        if (finalLines.isNotEmpty()) {
            synchronized(lock) {
                ensureLoadedLocked()
                val updated = disk.entries.toMutableMap()
                updated[track.id] = CachedLyrics(
                    lines = finalLines,
                    provider = foundProvider,
                    savedAtMs = System.currentTimeMillis(),
                    wordSynced = finalWordSynced,
                    cacheVersion = CACHE_VERSION,
                )
                if (updated.size > MAX_CACHE_ENTRIES) {
                    updated.entries
                        .sortedBy { it.value.savedAtMs }
                        .take(updated.size - MAX_CACHE_ENTRIES)
                        .forEach { updated.remove(it.key) }
                }
                disk = disk.copy(entries = updated)
                persistLocked()
            }
        }
        LyricsFetchResult(finalLines, foundProvider, getOffset(track.id))
    }

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun get(url: String, headers: Map<String, String> = emptyMap()): String? {
        val builder = Request.Builder().url(url).header("User-Agent", "UsicAndroid/1.0")
        headers.forEach { (k, v) -> builder.header(k, v) }
        return AppHttpClient.client.newCall(builder.build()).execute().use { res ->
            if (!res.isSuccessful) return@use null
            res.body?.string()
        }
    }

    private fun cleanQuery(rawTitle: String, rawArtist: String): Pair<String, String> {
        var title = rawTitle
            .replace(
                Regex(
                    "\\s*[(\\[](?:official\\s*(?:music\\s*)?(?:video|audio|lyric\\s*video|visualizer)|lyrics?|audio|hd|4k|hq|explicit|remastered(?:\\s*\\d+)?|live|mv)[)\\]]\\s*",
                    RegexOption.IGNORE_CASE,
                ),
                " ",
            )
            .replace(Regex("\\s*(?:ft\\.?|feat\\.?)\\s+[^(\\[\\-|]+", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        var artist = rawArtist
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("VEVO$"), "")
            .replace(Regex("\\s*(?:Official|Music)$", RegexOption.IGNORE_CASE), "")
            .trim()
        val dash = Regex("^(.+?)\\s+[-–—]\\s+(.+)$").find(title)
        if (dash != null) {
            val a = dash.groupValues[1].trim()
            val t = dash.groupValues[2].trim()
            if (a.length >= 2 && t.length >= 2) {
                artist = a
                title = t
            }
        }
        return title to artist
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.number(key: String): Long? = text(key)?.toDoubleOrNull()?.toLong()
    private fun JsonObject.objects(key: String): List<JsonObject> =
        (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

    private fun getJson(url: String): JsonObject? =
        get(url)?.let { runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull() }

    private fun timedResult(lines: List<LyricLine>, durationMs: Long): ParsedLyrics? {
        if (lines.isEmpty()) return null
        val sorted = lines.sortedBy { it.startMs }
        return if (sorted.any { it.words.size >= 2 }) {
            ParsedLyrics(
                sorted.map { if (it.words.isEmpty()) LyricTiming.retime(it) else it },
                wordSynced = true,
            )
        } else {
            addWordTimings(sorted, durationMs)
        }
    }

    // ---------- Unison (community lyrics, credit is required) ----------

    private fun fetchUnison(videoId: String, title: String, artist: String, durationMs: Long): ParsedLyrics? {
        val base = "https://unison.betterlyrics.org/lyrics"
        val root = videoId.takeIf { it.isNotBlank() }?.let { getJson("$base?v=${encode(it)}") }
            ?: getJson("$base?song=${encode(title)}&artist=${encode(artist)}&duration=${durationMs / 1000}")
            ?: return null
        val data = root["data"] as? JsonObject ?: return null
        val body = data.text("lyrics") ?: return null
        val parsed = when (data.text("format")) {
            "ttml" -> parseTtml(body, durationMs)
            "lrc" -> parseLrc(body, durationMs)
            else -> parsePlain(body, durationMs)
        }
        val by = (data["submitter"] as? JsonObject)?.text("displayName")
        return parsed?.copy(credit = by.orEmpty())
    }

    // ---------- Limusic ----------

    private fun fetchLimusic(videoId: String, durationMs: Long): ParsedLyrics? {
        val root = getJson("https://lyrics.limusic.app/v1/lyrics/${encode(videoId)}") ?: return null
        if (root.text("video_id") != videoId) return null
        val lines = root.objects("lines").mapNotNull { line ->
            val text = line.text("text").orEmpty().trim()
            val all = line.objects("words")
            val chunks = all.filter { it.text("bg") != "true" }.ifEmpty { all }.mapNotNull { w ->
                LyricWord(
                    text = w.text("text") ?: return@mapNotNull null,
                    startMs = w.number("start_ms") ?: return@mapNotNull null,
                    endMs = w.number("end_ms") ?: return@mapNotNull null,
                )
            }
            val start = line.number("time_ms") ?: chunks.firstOrNull()?.startMs ?: return@mapNotNull null
            if (text.isBlank()) return@mapNotNull null
            val end = line.number("end_time_ms") ?: chunks.lastOrNull()?.endMs ?: (start + 4_000L)
            LyricLine(start, end, text, splitByLineText(text, chunks))
        }
        return timedResult(lines, durationMs)
    }

    // ---------- Paxsenix (the public iTunes search gives the Apple Music song id) ----------

    private fun fetchPaxsenix(title: String, artist: String, durationMs: Long): ParsedLyrics? {
        if (title.isBlank() || artist.isBlank()) return null
        val search = getJson(
            "https://itunes.apple.com/search?entity=song&limit=10&term=${encode("$artist $title")}",
        ) ?: return null
        val match = search.objects("results")
            .filter { it.text("artistName").orEmpty().contains(artist.substringBefore(',').substringBefore('&').trim(), true) }
            .filter { it.text("trackName").orEmpty().contains(title, true) }
            .minByOrNull { abs((it.number("trackTimeMillis") ?: 0L) - durationMs) } ?: return null
        // A different length means a different recording, whose timings would not fit.
        if (durationMs > 10_000L && abs((match.number("trackTimeMillis") ?: 0L) - durationMs) > 4_000L) return null
        val id = match.text("trackId") ?: return null
        val root = getJson("https://lyrics.paxsenix.org/apple-music/lyrics?id=$id") ?: return null
        root.text("ttmlContent")?.let { ttml -> parseTtml(ttml, durationMs)?.let { return it } }
        val lines = root.objects("content").mapNotNull { line ->
            val chunks = line.objects("text").mapNotNull { w ->
                val text = w.text("text")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val from = w.number("timestamp") ?: return@mapNotNull null
                val to = w.number("endtime") ?: return@mapNotNull null
                LyricWord(text.trim(), from, to) to (w.text("part") != "true" || text.endsWith(' '))
            }
            val words = joinSyllables(chunks)
            val start = line.number("timestamp") ?: return@mapNotNull null
            if (words.isEmpty()) return@mapNotNull null
            val end = line.number("endtime")?.takeIf { it > start } ?: words.last().endMs
            LyricLine(start, end, words.joinToString(" ") { it.text }, words)
        }
        return timedResult(lines, durationMs) ?: root.text("elrc")?.let { parseLrc(it, durationMs) }
    }

    // ---------- LRCLIB ----------

    private fun fetchLrclib(title: String, artist: String, durationMs: Long): ParsedLyrics? {
        if (title.isBlank() || artist.isBlank()) return null
        val targetSec = (durationMs / 1000L).toInt()
        val durParam = if (targetSec in 11..1199) "&duration=$targetSec" else ""
        val exact = get("https://lrclib.net/api/get?track_name=${encode(title)}&artist_name=${encode(artist)}$durParam")
        if (!exact.isNullOrBlank()) {
            parseLrclibRecord(json.parseToJsonElement(exact).jsonObject, durationMs)?.let { return it }
        }
        val queries = listOf(
            "track_name=${encode(title)}&artist_name=${encode(artist)}",
            "q=${encode("$artist $title".trim())}",
            "q=${encode(title)}",
        )
        for (q in queries) {
            val body = get("https://lrclib.net/api/search?$q") ?: continue
            val list = runCatching {
                json.parseToJsonElement(body).jsonArray.mapNotNull { it as? JsonObject }
            }.getOrNull().orEmpty()
            if (list.isEmpty()) continue
            val best = list.filter { !it["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
                .minByOrNull { rec ->
                    val d = rec["duration"]?.jsonPrimitive?.doubleOrNull?.toInt() ?: 9999
                    abs(d - targetSec)
                } ?: list.firstOrNull { !it["plainLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
            best?.let { parseLrclibRecord(it, durationMs) }?.let { return it }
        }
        return null
    }

    private fun parseLrclibRecord(rec: JsonObject, durationMs: Long): ParsedLyrics? {
        val synced = rec["syncedLyrics"]?.jsonPrimitive?.contentOrNull
        val plain = rec["plainLyrics"]?.jsonPrimitive?.contentOrNull
        return when {
            !synced.isNullOrBlank() -> parseLrc(synced, durationMs)
            !plain.isNullOrBlank() -> parsePlain(plain, durationMs)
            else -> null
        }
    }

    // ---------- KuGou ----------

    private fun fetchKugou(title: String, artist: String, album: String, durationMs: Long): ParsedLyrics? {
        if (title.isBlank()) return null
        val keyword = buildString {
            append(title)
            if (artist.isNotBlank()) append(" - ").append(artist)
            if (album.isNotBlank() && !album.equals("Single", ignoreCase = true)) append(' ').append(album)
        }.trim()
        val targetSec = (durationMs / 1000L).toInt()
        val searchUrl = "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=${encode(keyword)}" +
            if (targetSec > 0) "&duration=${durationMs}" else ""
        val search = get(searchUrl) ?: return null
        val candidates = runCatching {
            json.parseToJsonElement(search).jsonObject["candidates"]?.jsonArray.orEmpty()
        }.getOrNull().orEmpty()
        if (candidates.isEmpty()) return null
        val parsedCandidates = candidates.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val key = o["accesskey"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val dur = o["duration"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L
            Triple(id, key, dur)
        }
        if (parsedCandidates.isEmpty()) return null
        val best = parsedCandidates.minByOrNull { (_, _, d) ->
            val secDiff = abs(d - targetSec).toDouble()
            val msDiff = abs(d - targetSec * 1000L) / 1000.0
            minOf(secDiff, msDiff)
        } ?: return null
        if (targetSec > 0) {
            val secDiff = abs(best.third - targetSec).toDouble()
            val msDiff = abs(best.third - targetSec * 1000L) / 1000.0
            if (minOf(secDiff, msDiff) > 10.0) return null
        }
        val download = get(
            "https://lyrics.kugou.com/download?fmt=lrc&charset=utf8&client=pc&ver=1" +
                "&id=${encode(best.first)}&accesskey=${encode(best.second)}",
        ) ?: return null
        val content = runCatching {
            json.parseToJsonElement(download).jsonObject["content"]?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: return null
        val lrc = runCatching {
            String(Base64.decode(content, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrNull() ?: return null
        return parseLrc(lrc, durationMs)
    }

    // ---------- SimpMusic ----------

    private fun fetchSimpMusic(videoId: String, durationMs: Long): ParsedLyrics? {
        if (videoId.isBlank()) return null
        val body = get(
            "https://api-lyrics.simpmusic.org/v1/${encode(videoId)}",
            mapOf("User-Agent" to "SimpMusicLyrics/1.0", "Accept" to "application/json"),
        ) ?: return null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        if (root["type"]?.jsonPrimitive?.contentOrNull != "success") return null
        val data = root["data"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        if (data.isEmpty()) return null
        val targetSec = (durationMs / 1000L).toInt()
        val best = data.minByOrNull { o ->
            abs((o["durationSeconds"]?.jsonPrimitive?.intOrNull ?: targetSec) - targetSec)
        } ?: return null
        val rich = best["richSyncLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val synced = best["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val raw = rich ?: synced ?: return null
        val cleaned = raw.lineSequence()
            .filterNot { line ->
                line.trim().replace(Regex("^(?:\\[\\d{1,2}:\\d{2}\\.\\d{2,3}])+"), "").trim()
                    .equals("Synced by Noob.exe", ignoreCase = true)
            }
            .joinToString("\n")
        val parsed = parseLrc(cleaned, durationMs)
        if (!parsed.wordSynced && rich != null && synced != null) {
            val fallback = parseLrc(synced, durationMs)
            if (fallback.lines.isNotEmpty()) return fallback
        }
        return parsed
    }

    // ---------- lrc.red / BetterLyrics (TTML) ----------

    private fun fetchLrcred(title: String, artist: String, durationMs: Long): ParsedLyrics? {
        val query = "$title $artist".trim()
        if (query.isBlank()) return null
        val body = get("https://lrc.red/api/v1?q=${encode(query)}") ?: return null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val results = root["results"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        if (results.isEmpty()) return null
        val targetSec = durationMs / 1000L
        val best = results
            .filter { !it["lyricsUrl"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
            .minByOrNull { o ->
                val d = o["duration"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: targetSec
                abs(d - targetSec)
            } ?: return null
        val rawUrl = best["lyricsUrl"]?.jsonPrimitive?.contentOrNull ?: return null
        val url = if (rawUrl.startsWith("/")) "https://lrc.red$rawUrl" else rawUrl
        val ttml = get(url) ?: return null
        return parseTtml(ttml, durationMs)
    }

    private fun fetchBetterLyrics(title: String, artist: String, album: String, durationMs: Long): ParsedLyrics? {
        if (title.isBlank() || artist.isBlank()) return null
        val sec = (durationMs / 1000L).coerceAtLeast(1L)
        val url = buildString {
            append("https://lyrics-api.boidu.dev/getLyrics?s=").append(encode(title))
            append("&a=").append(encode(artist))
            append("&d=").append(sec)
            if (album.isNotBlank() && !album.equals("Single", ignoreCase = true)) {
                append("&al=").append(encode(album))
            }
        }
        val body = get(url) ?: return null
        val ttml = runCatching {
            json.parseToJsonElement(body).jsonObject["ttml"]?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: return null
        return parseTtml(ttml, durationMs)
    }

    private fun decodeXmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&apos;", "'")

    /**
     * Parses TTML <p> lines AND preserves real word/syllable <span begin="..." end="..."> timestamps.
     * Adjacent syllable spans with no whitespace between them are merged into a single LyricWord
     * spanning [firstSyllable.startMs, lastSyllable.endMs] so words never split with false spaces.
     */
    private fun parseTtml(ttml: String, fallbackDurationMs: Long): ParsedLyrics? {
        if (ttml.isBlank()) return null
        val pRegex = Regex("<p\\b([^>]*)>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val spanRegex = Regex("<span\\b([^>]*)>(.*?)</span>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val beginRegex = Regex("\\bbegin=\"([^\"]+)\"")
        val endRegex = Regex("\\bend=\"([^\"]+)\"")
        val bgRoleRegex = Regex("ttm:role=\"x-bg\"", RegexOption.IGNORE_CASE)

        val raw = mutableListOf<LyricLine>()
        var anyRealWordSync = false

        for (m in pRegex.findAll(ttml)) {
            val attrs = m.groupValues[1]
            val pBegin = beginRegex.find(attrs)?.groupValues?.get(1)?.let(::parseTtmlTime) ?: continue
            val pEnd = endRegex.find(attrs)?.groupValues?.get(1)?.let(::parseTtmlTime)
            val innerHtml = m.groupValues[2]
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")
                .replace(
                    Regex("<span\\b[^>]*ttm:role=\"x-bg\"[^>]*>(?:\\s*<span\\b[^>]*>[^<]*</span>)+\\s*</span>"),
                    "",
                )

            // Extract real timed <span> chunks, ignoring background echo blocks.
            val timedWords = mutableListOf<LyricWord>()
            val spanMatches = spanRegex.findAll(innerHtml).toList()
            var lastMatchEnd = 0
            for (sm in spanMatches) {
                val sAttrs = sm.groupValues[1]
                if (bgRoleRegex.containsMatchIn(sAttrs)) {
                    lastMatchEnd = sm.range.last + 1
                    continue
                }
                val sBegin = beginRegex.find(sAttrs)?.groupValues?.get(1)?.let(::parseTtmlTime)
                val sEnd = endRegex.find(sAttrs)?.groupValues?.get(1)?.let(::parseTtmlTime)
                val sText = decodeXmlEntities(sm.groupValues[2].replace(Regex("<[^>]+>"), ""))
                val gapText = decodeXmlEntities(innerHtml.substring(lastMatchEnd, sm.range.first).replace(Regex("<[^>]+>"), ""))
                lastMatchEnd = sm.range.last + 1

                if (sBegin == null || sText.isBlank()) continue
                val cleanChunk = sText.replace(Regex("[ \\t\\r\\n]+"), " ").trim()
                if (cleanChunk.isEmpty()) continue
                val effectiveEnd = sEnd?.takeIf { it > sBegin } ?: (sBegin + 280L)
                val hasSpaceBefore = gapText.any { it.isWhitespace() } || sText.first().isWhitespace()

                if (timedWords.isNotEmpty() && !hasSpaceBefore) {
                    val prev = timedWords.removeAt(timedWords.lastIndex)
                    val head = prev.syllables.ifEmpty { listOf(prev) }
                    timedWords.add(
                        prev.copy(
                            text = prev.text + cleanChunk,
                            endMs = maxOf(prev.endMs, effectiveEnd),
                            syllables = head + LyricWord(cleanChunk, sBegin, effectiveEnd),
                        ),
                    )
                } else {
                    // Handle rare multi-word spans by keeping them cleanly spaced.
                    val subParts = cleanChunk.split(' ').filter { it.isNotBlank() }
                    if (subParts.size == 1) {
                        timedWords.add(LyricWord(subParts[0], sBegin, effectiveEnd))
                    } else {
                        val subDur = (effectiveEnd - sBegin).coerceAtLeast(100L)
                        val totalLen = subParts.sumOf { it.length }.coerceAtLeast(1)
                        var acc = 0
                        subParts.forEachIndexed { si, part ->
                            val ws = sBegin + subDur * acc / totalLen
                            acc += part.length
                            val we = if (si == subParts.lastIndex) effectiveEnd else sBegin + subDur * acc / totalLen
                            timedWords.add(LyricWord(part, ws, maxOf(ws + 40L, we)))
                        }
                    }
                }
            }

            val strippedText = decodeXmlEntities(
                innerHtml.replace(Regex("<span\\b[^>]*ttm:role=\"x-bg\"[^>]*>.*?</span>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
                    .replace(Regex("<[^>]+>"), ""),
            ).replace(Regex("[ \\t\\r\\n]+"), " ").trim()
            if (strippedText.isEmpty()) continue

            val useTimedWords = timedWords.size >= 2
            if (useTimedWords) anyRealWordSync = true
            val lineStart = if (useTimedWords) timedWords.first().startMs else pBegin
            val lineEnd = when {
                pEnd != null && pEnd > lineStart -> pEnd
                useTimedWords && timedWords.last().endMs > lineStart -> timedWords.last().endMs
                else -> -1L
            }
            raw.add(
                LyricLine(
                    startMs = lineStart,
                    endMs = lineEnd,
                    text = if (useTimedWords) timedWords.joinToString(" ") { it.text } else strippedText,
                    words = if (useTimedWords) timedWords else emptyList(),
                ),
            )
        }
        if (raw.isEmpty()) {
            // Some endpoints return plain LRC inside the ttml field.
            if (ttml.contains(Regex("\\[\\d{1,3}:\\d{2}"))) return parseLrc(ttml, fallbackDurationMs)
            return null
        }
        val sorted = raw.sortedBy { it.startMs }
        val lines = sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.startMs
            val fallbackEnd = nextStart ?: maxOf(line.startMs + 3_000L, fallbackDurationMs)
            val endMs = line.endMs.takeIf { it > line.startMs } ?: fallbackEnd
            line.copy(endMs = maxOf(line.startMs + 200L, endMs))
        }
        return if (anyRealWordSync) {
            ParsedLyrics(
                lines = lines.map { line ->
                    if (line.words.isNotEmpty()) {
                        val cleaned = line.words.mapIndexed { wi, w ->
                            val nextWStart = line.words.getOrNull(wi + 1)?.startMs
                            val wEnd = when {
                                w.endMs > w.startMs -> if (nextWStart != null) minOf(w.endMs, nextWStart) else w.endMs
                                nextWStart != null -> nextWStart
                                else -> line.endMs
                            }
                            w.copy(endMs = maxOf(w.startMs + 40L, wEnd))
                        }
                        line.copy(words = cleaned)
                    } else {
                        LyricTiming.retime(line, forceEstimated = true)
                    }
                },
                wordSynced = true,
            )
        } else {
            addWordTimings(lines, fallbackDurationMs)
        }
    }

    private fun parseTtmlTime(raw: String): Long? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        Regex("^(\\d+(?:\\.\\d+)?)s$").find(t)?.let { m ->
            return ((m.groupValues[1].toDoubleOrNull() ?: return null) * 1000.0).toLong()
        }
        val parts = t.split(':')
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toDoubleOrNull() ?: return null
                h * 3_600_000L + m * 60_000L + (s * 1000.0).toLong()
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toDoubleOrNull() ?: return null
                m * 60_000L + (s * 1000.0).toLong()
            }
            else -> null
        }
    }

    // ---------- LRC / plain parsing ----------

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

    private fun parseLrc(lrc: String, fallbackDurationMs: Long): ParsedLyrics {
        val offsetMs = Regex("\\[offset:([+-]?\\d+)]").find(lrc)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val tagRe = Regex("\\[(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?]")
        val wordRe = Regex("<(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?>([^<]*)")
        val lines = mutableListOf<LyricLine>()
        var anyRealWordSync = false

        for (raw in lrc.lineSequence()) {
            val matches = tagRe.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val timestamps = matches.map {
                (parseLrcTimestamp(it.groupValues[1], it.groupValues[2], it.groupValues[3]) - offsetMs).coerceAtLeast(0L)
            }
            val rawBody = raw.replace(tagRe, "").trim()
            if (rawBody.isEmpty()) continue

            val wordMatches = if (timestamps.size == 1) wordRe.findAll(rawBody).toList() else emptyList()
            val enhancedWords = mutableListOf<LyricWord>()
            var explicitLineEndMs: Long? = null

            for (i in wordMatches.indices) {
                val wm = wordMatches[i]
                val ws = (parseLrcTimestamp(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3]) - offsetMs).coerceAtLeast(0L)
                val chunkRaw = wm.groupValues[4]
                if (chunkRaw.isBlank()) {
                    // Trailing <mm:ss.xx> timestamp marks the true end of the preceding word/syllable.
                    if (enhancedWords.isNotEmpty()) {
                        explicitLineEndMs = maxOf(ws, enhancedWords.last().startMs + 40L)
                    }
                    continue
                }
                val nextStart = wordMatches.getOrNull(i + 1)?.let { nm ->
                    (parseLrcTimestamp(nm.groupValues[1], nm.groupValues[2], nm.groupValues[3]) - offsetMs).coerceAtLeast(ws + 40L)
                }
                val cleanChunk = chunkRaw.trim()
                val endsWithSpace = chunkRaw.last().isWhitespace()
                val startsWithSpace = chunkRaw.first().isWhitespace()
                val prevChunkEndedWithSpace = i == 0 || wordMatches[i - 1].groupValues[4].let { it.isNotEmpty() && it.last().isWhitespace() }

                val shouldMergeWithPrev = enhancedWords.isNotEmpty() && !startsWithSpace && !prevChunkEndedWithSpace
                if (shouldMergeWithPrev) {
                    val prev = enhancedWords.removeAt(enhancedWords.lastIndex)
                    val syllableEnd = nextStart ?: (ws + 350L)
                    val head = prev.syllables.ifEmpty { listOf(prev.copy(endMs = ws)) }
                    enhancedWords.add(
                        prev.copy(
                            text = prev.text + cleanChunk,
                            endMs = syllableEnd,
                            syllables = head + LyricWord(cleanChunk, ws, syllableEnd),
                        ),
                    )
                } else {
                    enhancedWords.add(LyricWord(cleanChunk, ws, nextStart ?: (ws + 350L)))
                }
                if (endsWithSpace && nextStart != null && enhancedWords.isNotEmpty()) {
                    val last = enhancedWords.removeAt(enhancedWords.lastIndex)
                    enhancedWords.add(last.copy(endMs = maxOf(last.startMs + 40L, nextStart)))
                }
            }

            if (enhancedWords.size >= 2) anyRealWordSync = true
            val cleanText = rawBody.replace(Regex("<\\d{1,3}:\\d{2}(?:\\.\\d{1,3})?>"), "")
                .replace(Regex("\\s+"), " ").trim()
            if (cleanText.isEmpty()) continue
            for (startMs in timestamps) {
                val endEstimate = explicitLineEndMs ?: (startMs + 4000L)
                lines.add(LyricLine(startMs, maxOf(startMs + 200L, endEstimate), cleanText, enhancedWords))
            }
        }
        val sorted = lines.sortedBy { it.startMs }
        val withEnds = sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.startMs
            val wordEnd = line.words.lastOrNull()?.endMs
            val endMs = when {
                wordEnd != null && wordEnd > line.startMs && (nextStart == null || wordEnd <= nextStart) -> wordEnd
                nextStart != null -> maxOf(line.startMs + 250L, nextStart)
                else -> maxOf(line.startMs + 4000L, fallbackDurationMs)
            }
            line.copy(endMs = endMs)
        }
        return if (anyRealWordSync) {
            ParsedLyrics(
                lines = withEnds.map { line ->
                    if (line.words.size >= 2) {
                        val refined = line.words.mapIndexed { wi, w ->
                            val nextWStart = line.words.getOrNull(wi + 1)?.startMs
                            val wEnd = nextWStart ?: minOf(line.endMs, w.startMs + 1800L)
                            w.copy(endMs = maxOf(w.startMs + 40L, wEnd))
                        }
                        line.copy(words = refined)
                    } else {
                        LyricTiming.retime(line, forceEstimated = true)
                    }
                },
                wordSynced = true,
            )
        } else {
            addWordTimings(withEnds, fallbackDurationMs)
        }
    }

    private fun parsePlain(plain: String, durationMs: Long): ParsedLyrics? {
        val split = plain.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (split.isEmpty()) return null
        val step = maxOf(2500L, (if (durationMs > 0) durationMs else 180_000L) / split.size)
        val lines = split.mapIndexed { idx, text ->
            LyricLine(startMs = idx * step, endMs = (idx + 1) * step, text = text)
        }
        return addWordTimings(lines, durationMs)
    }

    private fun addWordTimings(lines: List<LyricLine>, durationMs: Long): ParsedLyrics =
        ParsedLyrics(
            lines = lines.mapIndexed { idx, line ->
                val endMs = if (line.endMs > line.startMs) line.endMs else {
                    lines.getOrNull(idx + 1)?.startMs ?: maxOf(line.startMs + 3000L, durationMs)
                }
                LyricTiming.retime(line.copy(endMs = endMs), forceEstimated = line.words.size < 2)
            },
            wordSynced = false,
        )

    private companion object {
        const val MAX_CACHE_ENTRIES = 200
        const val CACHE_VERSION = 3
    }
}
