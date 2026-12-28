package com.usic.player.data.lyrics

import android.content.Context
import android.util.Base64
import com.usic.player.data.AppHttpClient
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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
        remoteLyrics: (suspend () -> List<LyricLine>?)? = null,
    ): LyricsFetchResult = withContext(Dispatchers.IO) {
        val cached = synchronized(lock) {
            ensureLoadedLocked()
            if (force) null else disk.entries[track.id]
        }
        if (cached != null) {
            return@withContext LyricsFetchResult(cached.lines, cached.provider, getOffset(track.id))
        }

        val (cleanTitle, cleanArtist) = cleanQuery(track.title, track.artist)
        val durationMs = track.durationMs.coerceAtLeast(1_000L)
        val providers: List<Pair<String, suspend () -> List<LyricLine>?>> = buildList {
            add("LRCLIB" to { fetchLrclib(cleanTitle, cleanArtist, durationMs) })
            add("KuGou" to { fetchKugou(cleanTitle, cleanArtist, track.album, durationMs) })
            if (!track.youtubeVideoId.isNullOrBlank()) {
                add("SimpMusic" to { fetchSimpMusic(track.youtubeVideoId.orEmpty(), durationMs) })
            }
            if (remoteLyrics != null) {
                add("YouTube Music" to { runCatching { remoteLyrics.invoke() }.getOrNull()?.takeIf { it.isNotEmpty() } })
            }
            add("lrc.red" to { fetchLrcred(cleanTitle, cleanArtist, durationMs) })
            add("BetterLyrics" to { fetchBetterLyrics(cleanTitle, cleanArtist, track.album, durationMs) })
        }

        var foundLines: List<LyricLine> = emptyList()
        var foundProvider = ""
        for ((name, fn) in providers) {
            val lines = runCatching { fn() }.getOrNull()
            if (!lines.isNullOrEmpty()) {
                foundLines = lines
                foundProvider = name
                break
            }
        }

        if (foundLines.isNotEmpty()) {
            synchronized(lock) {
                ensureLoadedLocked()
                val updated = disk.entries.toMutableMap()
                updated[track.id] = CachedLyrics(foundLines, foundProvider, System.currentTimeMillis())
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
        LyricsFetchResult(foundLines, foundProvider, getOffset(track.id))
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

    // ---------- LRCLIB ----------

    private fun fetchLrclib(title: String, artist: String, durationMs: Long): List<LyricLine>? {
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

    private fun parseLrclibRecord(rec: JsonObject, durationMs: Long): List<LyricLine>? {
        val synced = rec["syncedLyrics"]?.jsonPrimitive?.contentOrNull
        val plain = rec["plainLyrics"]?.jsonPrimitive?.contentOrNull
        return when {
            !synced.isNullOrBlank() -> parseLrc(synced, durationMs)
            !plain.isNullOrBlank() -> parsePlain(plain, durationMs)
            else -> null
        }
    }

    // ---------- KuGou ----------

    private fun fetchKugou(title: String, artist: String, album: String, durationMs: Long): List<LyricLine>? {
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

    private fun fetchSimpMusic(videoId: String, durationMs: Long): List<LyricLine>? {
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
        val raw = best["richSyncLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: best["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val cleaned = raw.lineSequence()
            .filterNot { line ->
                line.trim().replace(Regex("^(?:\\[\\d{1,2}:\\d{2}\\.\\d{2,3}])+"), "").trim()
                    .equals("Synced by Noob.exe", ignoreCase = true)
            }
            .joinToString("\n")
        return parseLrc(cleaned, durationMs)
    }

    // ---------- lrc.red / BetterLyrics (TTML) ----------

    private fun fetchLrcred(title: String, artist: String, durationMs: Long): List<LyricLine>? {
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

    private fun fetchBetterLyrics(title: String, artist: String, album: String, durationMs: Long): List<LyricLine>? {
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

    private fun parseTtml(ttml: String, fallbackDurationMs: Long): List<LyricLine>? {
        if (ttml.isBlank()) return null
        val pRegex = Regex("<p\\b([^>]*)>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val raw = mutableListOf<Triple<Long, Long, String>>()
        for (m in pRegex.findAll(ttml)) {
            val attrs = m.groupValues[1]
            val begin = Regex("begin=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1) ?: continue
            val end = Regex("end=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1)
            val startMs = parseTtmlTime(begin) ?: continue
            val endMs = end?.let { parseTtmlTime(it) }
            val body = m.groupValues[2]
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace(Regex("[ \\t]+"), " ")
                .trim()
            if (body.isEmpty()) continue
            raw.add(Triple(startMs, endMs ?: -1L, body))
        }
        if (raw.isEmpty()) {
            // Some endpoints return plain LRC inside the ttml field.
            if (ttml.contains(Regex("\\[\\d{1,3}:\\d{2}"))) return parseLrc(ttml, fallbackDurationMs)
            return null
        }
        raw.sortBy { it.first }
        val lines = mutableListOf<LyricLine>()
        raw.forEachIndexed { idx, (startMs, explicitEnd, text) ->
            val nextStart = raw.getOrNull(idx + 1)?.first
            val fallbackEnd = nextStart ?: maxOf(startMs + 3_000L, fallbackDurationMs)
            val endMs = explicitEnd.takeIf { it > startMs } ?: fallbackEnd
            lines.add(LyricLine(startMs, maxOf(startMs + 200L, endMs), text))
        }
        return addWordTimings(lines, fallbackDurationMs)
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

    private fun parseLrc(lrc: String, fallbackDurationMs: Long): List<LyricLine> {
        val offsetMs = Regex("\\[offset:([+-]?\\d+)]").find(lrc)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val tagRe = Regex("\\[(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?]")
        val wordRe = Regex("<(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?>\\s*([^<]+)")
        val lines = mutableListOf<LyricLine>()
        for (raw in lrc.lineSequence()) {
            val matches = tagRe.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val timestamps = matches.map {
                (parseLrcTimestamp(it.groupValues[1], it.groupValues[2], it.groupValues[3]) - offsetMs).coerceAtLeast(0L)
            }
            val rawBody = raw.replace(tagRe, "").trim()
            if (rawBody.isEmpty()) continue
            val wordRegexMatches = if (timestamps.size == 1) wordRe.findAll(rawBody).toList() else emptyList()
            val enhancedWords = wordRegexMatches.mapNotNull { wm ->
                val ws = (parseLrcTimestamp(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3]) - offsetMs).coerceAtLeast(0L)
                val wt = wm.groupValues[4].trim()
                if (wt.isNotEmpty()) LyricWord(wt, ws, ws + 350L) else null
            }
            val cleanText = rawBody.replace(Regex("<\\d{1,3}:\\d{2}(?:\\.\\d{1,3})?>"), "")
                .replace(Regex("\\s+"), " ").trim()
            if (cleanText.isEmpty()) continue
            for (startMs in timestamps) {
                lines.add(LyricLine(startMs, startMs + 4000L, cleanText, enhancedWords))
            }
        }
        val sorted = lines.sortedBy { it.startMs }
        val withEnds = sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.startMs
            val endMs = maxOf(line.startMs + 400L, nextStart ?: maxOf(line.startMs + 4000L, fallbackDurationMs))
            line.copy(endMs = endMs)
        }
        return addWordTimings(withEnds, fallbackDurationMs)
    }

    private fun parsePlain(plain: String, durationMs: Long): List<LyricLine>? {
        val split = plain.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (split.isEmpty()) return null
        val step = maxOf(2500L, (if (durationMs > 0) durationMs else 180_000L) / split.size)
        val lines = split.mapIndexed { idx, text ->
            LyricLine(startMs = idx * step, endMs = (idx + 1) * step, text = text)
        }
        return addWordTimings(lines, durationMs)
    }

    private fun addWordTimings(lines: List<LyricLine>, durationMs: Long): List<LyricLine> =
        lines.mapIndexed { idx, line ->
            val endMs = if (line.endMs > line.startMs) line.endMs else {
                lines.getOrNull(idx + 1)?.startMs ?: maxOf(line.startMs + 3000L, durationMs)
            }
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
                    LyricWord(w, line.startMs + (wi * perWord).toLong(), line.startMs + ((wi + 1) * perWord).toLong())
                }
            }
            line.copy(endMs = endMs, words = words)
        }

    private companion object {
        const val MAX_CACHE_ENTRIES = 200
    }
}
