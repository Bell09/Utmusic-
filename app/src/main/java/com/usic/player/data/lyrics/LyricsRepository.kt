package com.usic.player.data.lyrics

import android.content.Context
import com.usic.player.BuildConfig
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CachedLyrics(
    val lines: List<LyricLine>,
    val provider: String,
    val savedAtMs: Long = System.currentTimeMillis(),
    val wordSynced: Boolean = false,
    val cacheVersion: Int = 1,
    val agents: Map<String, AgentInfo> = emptyMap(),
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
    val wordSynced: Boolean = false,
    val agents: Map<String, AgentInfo> = emptyMap(),
)

/**
 * Persistent, multi-provider lyrics repository. Providers run concurrently with priority tie-breaking:
 * Lyprio, lrc.red, LRCLIB, BetterLyrics, Unison, KuGou, Paxsenix, Limusic,
 * YouTube Subtitles, YouTube Music, SimpMusic.
 *
 * Selection prefers word-synced lyrics wherever they appear; otherwise earlier-priority synced
 * lyrics beat later synced lyrics, and synced lyrics beat unsynced lyrics. The first usable synced
 * result is emitted immediately via [onInterimResult] while faster/higher-quality word-synced
 * candidates finish within a short upgrade window.
 */
class LyricsRepository(context: Context) {
    private val cacheFile = File(context.applicationContext.filesDir, "lyrics_cache_v1.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private var loaded = false
    private var disk = LyricsDisk()

    private val lrcLib = LrcLibLyricsProvider()
    private val lrcred = LrcredLyricsProvider()
    private val betterLyrics = BetterLyricsLyricsProvider()
    private val unison = UnisonLyricsProvider()
    private val kuGou = KuGouLyricsProvider()
    private val paxsenix = PaxsenixLyricsProvider()
    private val limusic = LimusicLyricsProvider()
    private val simpMusic = SimpMusicLyricsProvider()
    private val lyprio = LyprioLyricsProvider.createOrNull(
        baseUrl = BuildConfig.LYPRIO_BASE_URL,
        signingKeyBase64 = BuildConfig.LYPRIO_HMAC_KEY,
    )

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        try {
            if (cacheFile.exists()) {
                disk = json.decodeFromString<LyricsDisk>(cacheFile.readText())
            }
        } catch (_: Throwable) {
        }
    }

    private fun persistLocked() {
        try {
            cacheFile.parentFile?.mkdirs()
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(json.encodeToString(disk))
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(json.encodeToString(disk))
                tmp.delete()
            }
        } catch (_: Throwable) {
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

    private fun documentToResult(
        document: ParsedDocument,
        durationMs: Long,
        offsetMs: Long,
    ): LyricsFetchResult {
        val converted = document.toLyricLines(durationMs)
        val lines = converted.lines.map { it.withSanitizedWords() }
        val wordSynced = converted.wordSynced
        val providerLabel = document.providerLabel().takeIf { it.isNotBlank() }.orEmpty()
        return LyricsFetchResult(
            lines,
            providerLabel,
            offsetMs,
            wordSynced = wordSynced,
            agents = document.agents,
        )
    }

    suspend fun fetch(
        track: Track,
        force: Boolean = false,
        captions: (suspend () -> String?)? = null,
        remoteLyrics: (suspend () -> List<LyricLine>?)? = null,
        subtitleLyricsDocument: (suspend () -> ParsedDocument?)? = null,
        officialLyricsDocument: (suspend () -> ParsedDocument?)? = null,
        onInterimResult: ((LyricsFetchResult) -> Unit)? = null,
    ): LyricsFetchResult = withContext(Dispatchers.IO) {
        val cached = synchronized(lock) {
            ensureLoadedLocked()
            if (force) null else disk.entries[track.id]
        }
        val knownOffset = getOffset(track.id)
        if (cached != null && cached.cacheVersion >= CACHE_VERSION) {
            val resolved = (if (cached.wordSynced) cached.lines else cached.lines.map { LyricTiming.retime(it) })
                .map { it.withSanitizedWords() }
            return@withContext LyricsFetchResult(
                resolved,
                cached.provider,
                knownOffset,
                wordSynced = cached.wordSynced,
                agents = cached.agents,
            )
        }

        val (cleanTitle, cleanArtist) = cleanQuery(track.title, track.artist)
        val durationMs = track.durationMs.coerceAtLeast(1_000L)
        val videoId = track.youtubeVideoId.orEmpty().trim()
        val album = track.album.trim().takeIf { it.isNotEmpty() && !it.equals("Single", ignoreCase = true) }

        val providers: List<Pair<String, suspend () -> ParsedDocument?>> = buildList {
            if (lyprio != null) {
                add("Lyprio" to {
                    lyprio.getLyricsDocument(cleanTitle, cleanArtist, durationMs, album, videoId.ifBlank { null })
                })
            }
            add("lrc.red" to {
                lrcred.getLyricsDocument(
                    title = cleanTitle,
                    artist = cleanArtist,
                    duration = durationMs,
                    album = album,
                    videoId = videoId.ifBlank { null },
                    singleAttempt = true,
                )
            })
            add("LrcLib" to {
                lrcLib.getLyricsDocument(
                    title = cleanTitle,
                    artist = cleanArtist,
                    duration = durationMs,
                    album = album,
                    singleAttempt = true,
                )
            })
            add("BetterLyrics" to {
                betterLyrics.getLyricsDocument(cleanTitle, cleanArtist, durationMs, album)
            })
            add("Unison" to {
                unison.getLyricsDocument(
                    title = cleanTitle,
                    artist = cleanArtist,
                    duration = durationMs,
                    album = album,
                    videoId = videoId.ifBlank { null },
                    isVideoContext = false,
                )
            })
            add("KuGou" to {
                kuGou.getLyricsDocument(cleanTitle, cleanArtist, (durationMs / 1_000L).toInt(), album)
            })
            add("Paxsenix" to {
                paxsenix.getLyricsDocument(cleanTitle, cleanArtist, durationMs, album)
            })
            if (videoId.isNotBlank()) {
                add("Limusic" to {
                    limusic.getLyricsDocument(videoId, cleanTitle, cleanArtist, isVideoContext = false)
                })
            }
            if (videoId.isNotBlank()) {
                add("YouTube Subtitle" to {
                    subtitleLyricsDocument?.invoke() ?: captions?.invoke()?.let { lrc ->
                        parseLrcDocument(lrc, cleanTitle, cleanArtist, "YouTube Subtitle")
                            ?: parsePlainDocument(lrc, cleanTitle, cleanArtist, "YouTube Subtitle")
                    }
                })
            }
            if (videoId.isNotBlank()) {
                add("YouTube Music" to {
                    officialLyricsDocument?.invoke() ?: remoteLyrics?.invoke()?.let { lines ->
                        legacyRemoteDocument(lines, cleanTitle, cleanArtist)
                    }
                })
            }
            if (videoId.isNotBlank()) {
                add("SimpMusic" to {
                    simpMusic.getLyricsDocument(videoId, durationMs)
                })
            }
        }

        val raceResult = raceLyricsProviders(
            providers = providers,
            durationMs = durationMs,
            offsetMs = getOffset(track.id),
            onInterimResult = onInterimResult,
        )

        val finalLines = raceResult.lines
        val finalWordSynced = raceResult.wordSynced
        val providerLabel = raceResult.provider

        if (finalLines.isNotEmpty()) {
            synchronized(lock) {
                ensureLoadedLocked()
                val updated = disk.entries.toMutableMap()
                updated[track.id] = CachedLyrics(
                    lines = finalLines,
                    provider = providerLabel,
                    savedAtMs = System.currentTimeMillis(),
                    wordSynced = finalWordSynced,
                    cacheVersion = CACHE_VERSION,
                    agents = raceResult.agents,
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
        raceResult.copy(offsetMs = getOffset(track.id))
    }

    internal suspend fun raceLyricsProviders(
        providers: List<Pair<String, suspend () -> ParsedDocument?>>,
        durationMs: Long,
        offsetMs: Long,
        providerTimeoutMs: Long = PROVIDER_TIMEOUT_MS,
        lyprioTimeoutMs: Long = LYPRIO_TIMEOUT_MS,
        wordUpgradeWindowMs: Long = WORD_UPGRADE_WINDOW_MS,
        wordGraceWindowMs: Long = WORD_GRACE_WINDOW_MS,
        syncedWaitWindowMs: Long = SYNCED_WAIT_WINDOW_MS,
        onInterimResult: ((LyricsFetchResult) -> Unit)? = null,
    ): LyricsFetchResult = supervisorScope {
        if (providers.isEmpty()) return@supervisorScope LyricsFetchResult(emptyList(), "", offsetMs, false)

        val results = Channel<Pair<Int, ParsedDocument?>>(Channel.UNLIMITED)
        val pending = HashSet<Int>(providers.size)
        providers.forEachIndexed { index, (name, load) ->
            pending.add(index)
            val timeoutMs = if (name == "Lyprio") lyprioTimeoutMs else providerTimeoutMs
            async {
                val doc = try {
                    withTimeoutOrNull(timeoutMs) { load() }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    null
                }
                results.trySend(index to doc)
            }
        }

        var bestDoc: ParsedDocument? = null
        var bestTiming: LyricsTimingKind? = null
        var bestProviderIndex = Int.MAX_VALUE
        var deadlineMs = Long.MAX_VALUE

        try {
            while (pending.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val remainingMs = if (deadlineMs == Long.MAX_VALUE) null else (deadlineMs - now)
                if (remainingMs != null && remainingMs <= 0L) break

                val item = if (remainingMs == null) {
                    results.receive()
                } else {
                    withTimeoutOrNull(remainingMs) { results.receive() } ?: break
                }

                val (index, document) = item
                pending.remove(index)

                if (document != null && usableProviderLyrics(document)) {
                    val timing = document.timingKind()
                    if (isBetterLyricsCandidate(timing, index, bestTiming, bestProviderIndex)) {
                        bestDoc = document
                        bestTiming = timing
                        bestProviderIndex = index

                        val currentTime = System.currentTimeMillis()
                        when (timing) {
                            LyricsTimingKind.WORD_SYNCED -> {
                                // Emit word-synced immediately; only wait briefly for a higher-priority provider.
                                onInterimResult?.invoke(documentToResult(document, durationMs, offsetMs))
                                val hasHigherPriorityPending = pending.any { it < bestProviderIndex }
                                if (!hasHigherPriorityPending) break
                                deadlineMs = minOf(deadlineMs, currentTime + wordGraceWindowMs)
                            }
                            LyricsTimingKind.LINE_SYNCED -> {
                                onInterimResult?.invoke(documentToResult(document, durationMs, offsetMs))
                                deadlineMs = minOf(deadlineMs, currentTime + wordUpgradeWindowMs)
                            }
                            LyricsTimingKind.UNSYNCED -> {
                                if (deadlineMs == Long.MAX_VALUE) {
                                    deadlineMs = currentTime + syncedWaitWindowMs
                                }
                            }
                        }
                    } else if (bestTiming == LyricsTimingKind.WORD_SYNCED && pending.none { it < bestProviderIndex }) {
                        break
                    }
                } else if (bestTiming == LyricsTimingKind.WORD_SYNCED && pending.none { it < bestProviderIndex }) {
                    break
                }
            }
        } finally {
            coroutineContext.cancelChildren()
            results.close()
        }

        val selected = bestDoc ?: return@supervisorScope LyricsFetchResult(emptyList(), "", offsetMs, false)
        documentToResult(selected, durationMs, offsetMs)
    }

    private fun legacyRemoteDocument(
        lines: List<LyricLine>,
        title: String,
        artist: String,
    ): ParsedDocument? {
        val parsedLines =
            lines.sortedBy { it.startMs }.map { line ->
                ParsedLine(
                    startMs = line.startMs.takeIf { it > 0L || lines.any { l -> l.startMs > 0L } || line.endMs > 0L },
                    endMs = line.endMs.takeIf { it > 0L },
                    text = line.text,
                    words = line.words.map { word ->
                        ParsedWord(
                            text = word.text,
                            startMs = word.startMs,
                            endMs = word.endMs,
                            hasTrailingSpace = true,
                        )
                    },
                )
            }
        if (parsedLines.isEmpty()) return null
        return ParsedDocument(
            lines = parsedLines,
            provider = "YouTube Music",
            title = title,
            artist = artist,
        )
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

    private companion object {
        const val MAX_CACHE_ENTRIES = 200
        const val CACHE_VERSION = 7
        const val PROVIDER_TIMEOUT_MS = 6_000L
        const val LYPRIO_TIMEOUT_MS = 10_000L
        const val WORD_UPGRADE_WINDOW_MS = 2_200L
        const val WORD_GRACE_WINDOW_MS = 700L
        const val SYNCED_WAIT_WINDOW_MS = 5_000L
    }
}
