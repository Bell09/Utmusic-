/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Parsed document conversion and shared LRC/Lyricsfile parsers for Utmusic.
 */
package com.usic.player.data.lyrics

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.roundToLong

internal fun MlxDocument.toParsedDocument(): ParsedDocument =
    ParsedDocument(
        lines = lines.map { entry ->
            ParsedLine(
                startMs = entry.time.takeIf { it > 0L || lines.any { l -> l.time > 0L } || entry.endTime != null },
                endMs = entry.endTime,
                text = entry.text,
                words =
                    entry.words.orEmpty().map { word ->
                        ParsedWord(
                            text = word.text,
                            startMs = (word.startTime * 1000.0).roundToLong().coerceAtLeast(0L),
                            endMs = (word.endTime * 1000.0).roundToLong().coerceAtLeast(0L),
                            hasTrailingSpace = word.hasTrailingSpace,
                            isBackground = word.isBackground,
                            isLineTimed = word.isLineTimed,
                        )
                    },
                isBackground = entry.isBackground,
                backgroundText = entry.backgroundText,
                agent = entry.agent,
            )
        },
        provider = meta.provider?.takeIf { it.isNotBlank() } ?: meta.lyricSource?.takeIf { it.isNotBlank() },
        subprovider = meta.subprovider,
        artist = song.artist,
        title = song.title,
        curator = meta.curator?.takeIf { it.isNotBlank() } ?: meta.lyricsCurator?.takeIf { it.isNotBlank() },
        ignoreRetiming = meta.ignoreRetiming,
        sourceId = meta.sourceId,
        songwriters = song.songwriters,
        agents = agents,
    )

internal fun parseMlxDocument(text: String?): ParsedDocument? {
    if (text.isNullOrBlank()) return null
    val document = runCatching { MlxParser.parse(text) }.getOrNull() ?: return null
    val parsed = document.toParsedDocument()
    return parsed.takeIf { it.lines.isNotEmpty() }
}

internal fun parseTtmlDocument(
    ttml: String,
    title: String,
    artist: String,
    source: String,
    ignoreRetiming: Boolean = false,
    sourceId: String? = null,
    curator: String? = null,
): ParsedDocument? {
    val mlx = parseTtmlToMlx(ttml, title, artist, source, ignoreRetiming, sourceId, curator)
    if (mlx.isBlank()) return null
    return parseMlxDocument(mlx)?.copy(provider = source, subprovider = null, sourceId = sourceId, curator = curator)
}

internal fun parseLrcDocument(
    lrc: String,
    title: String,
    artist: String,
    source: String = "LRC",
    sourceId: String? = null,
): ParsedDocument? {
    val mlx = lrcToMlx(lrc, title, artist, source, sourceId) ?: return null
    return parseMlxDocument(mlx)?.copy(provider = source, sourceId = sourceId)
}

internal fun parsePlainDocument(
    plain: String,
    title: String?,
    artist: String?,
    source: String,
    sourceId: String? = null,
    curator: String? = null,
): ParsedDocument? {
    val mlx =
        MlxBuilder()
            .meta(source, sourceId = sourceId, lyricsCurator = curator)
            .song(title = title, artist = artist)
            .apply { plain.lines().forEach { if (it.isNotBlank()) unsyncedLine(it.trim()) } }
            .build()
    return parseMlxDocument(mlx)?.copy(provider = source, sourceId = sourceId, curator = curator)
}


internal fun documentToMlx(document: ParsedDocument): String {
    val builder =
        MlxBuilder()
            .meta(
                source = document.provider ?: "LRC",
                sourceId = document.sourceId,
                lyricsCurator = document.curator,
                ignoreRetiming = document.ignoreRetiming,
                provider = document.provider,
                subprovider = document.subprovider,
            )
            .song(
                title = document.title,
                artist = document.artist,
                songwriters = document.songwriters.takeIf { it.isNotEmpty() },
            )
    document.lines.forEach { line ->
        val start = line.startMs
        val end = line.endMs
        val lead = line.words.filter { !it.isBackground }
        val bg = line.words.filter { it.isBackground }
        when {
            lead.isNotEmpty() && start != null && end != null ->
                builder.line(
                    start,
                    end,
                    line.agent,
                    words = lead.map { it.toMlxWord() },
                    backgroundWords = bg.takeIf { it.isNotEmpty() }?.map { it.toMlxWord() },
                    isBackground = line.isBackground,
                )
            start != null && end != null -> builder.line(start, end, line.text, line.agent, line.backgroundText)
            start != null -> builder.line(start, line.text, line.agent)
            else -> builder.unsyncedLine(line.text)
        }
    }
    return builder.build()
}

internal fun ParsedWord.toMlxWord(): MlxWord =
    MlxWord(
        text = text,
        startMs = startMs,
        endMs = endMs,
        hasTrailingSpace = hasTrailingSpace,
    )

internal object LyricsUtils {
    fun parseLyrics(lyrics: String): List<LyricsEntry> {
        if (lyrics.isBlank()) return emptyList()
        return runCatching { MlxParser.parse(lyrics).lines }.getOrDefault(emptyList())
    }

    fun parseMlxDocument(lyrics: String): MlxDocument? {
        if (lyrics.isBlank()) return null
        return runCatching { MlxParser.parse(lyrics) }.getOrNull()
    }

    fun lyricsArtistsMatch(
        requestedArtist: String,
        resultArtist: String,
    ): Boolean = MusicMatching.lyricsArtistsMatch(requestedArtist, resultArtist)
}

private val lrcTimeTag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
private val lrcTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")

internal fun lrcToMlx(
    lrc: String,
    title: String?,
    artist: String?,
    source: String = "LRC",
    sourceId: String? = null,
): String? {
    val builder = MlxBuilder().meta(source, sourceId = sourceId).song(title = title, artist = artist)
    val sourceOffsetMs = lrcOffsetMs(lrc)
    if (sourceOffsetMs != 0L) builder.unsyncedLine("[offset:$sourceOffsetMs]")
    val timed = mutableListOf<Pair<Long, String>>()
    val plain = mutableListOf<String>()
    for (rawLine in lrc.lines()) {
        val line = rawLine.trim()
        var offset = 0
        val times = mutableListOf<Long>()
        while (true) {
            while (offset < line.length && line[offset].isWhitespace() && times.isNotEmpty()) {
                var nonWs = offset
                while (nonWs < line.length && line[nonWs].isWhitespace()) nonWs++
                if (nonWs < line.length && lrcTimestampRegex.matchAt(line, nonWs) != null) {
                    offset = nonWs
                    break
                } else {
                    break
                }
            }
            val match = lrcTimestampRegex.matchAt(line, offset) ?: break
            val minutes = match.groupValues[1].toLong()
            val seconds = match.groupValues[2].toLong()
            val millis = match.groupValues[3].padEnd(3, '0').toLong()
            times += minutes * 60_000L + seconds * 1_000L + millis
            offset = match.range.last + 1
        }
        val text = line.substring(offset).trim()
        if (text.isBlank()) continue
        if (times.isNotEmpty()) {
            times.forEach { timed += it to text }
        } else if (!line.startsWith("[")) {
            plain += line
        }
    }
    timed.sortedBy { it.first }.forEach { (time, text) -> builder.line(time, text) }
    plain.forEach(builder::unsyncedLine)
    return if (timed.isEmpty() && plain.isEmpty()) null else builder.build()
}

private val wordTimestampRegex = Regex("""<(\d{1,2}:\d{2}[.:]\d{2,3})>""")
private val timestampMarkerRegex = Regex("""<\d{1,2}:\d{2}[.:]\d{2,3}>""")
private val wordMarkerRegex = Regex("""<[^:|<>]+:[0-9.]+:[0-9.]+>""")
private val paxsenixLineRegex = Regex("""^\[(\d{1,2}:\d{2}[.:]\d{2,3})](?:(v\d+):\s*)?(.*)$""")
private val paxsenixBgRegex = Regex("""^\[bg:\s*(.*)]$""")
private val paxsenixPackedWordRegex = Regex("""<([^:|<>]+):([0-9.]+):([0-9.]+)>""")

/** Enhanced LRC is converted through a small MLX-safe representation for exact offset and prefix handling. */
internal fun enhancedLrcToMlx(
    elrc: String,
    title: String,
    artist: String,
    source: String,
): String? {
    val lines = elrc.lines().filter { it.isNotBlank() }
    if (lines.isEmpty()) return null
    val builder =
        MlxBuilder()
            .meta(source)
            .song(title = title, artist = artist)
            .agent("v1", AgentType.PERSON)
            .agent("v2", AgentType.PERSON)
    val sourceOffsetMs = lrcOffsetMs(elrc)
    if (sourceOffsetMs != 0L) builder.unsyncedLine("[offset:$sourceOffsetMs]")
    var hasLyrics = false
    var pendingLine: MatchResult? = null
    var pendingBackground: String? = null

    fun appendPendingLine(nextStartMs: Long? = null) {
        val match = pendingLine ?: return
        val start = MlxParser.tsToMs(match.groupValues[1])
        val agent = match.groupValues[2].takeIf { it.isNotBlank() }
        val content = match.groupValues[3]
        val mainWords = parsePaxsenixWords(content, nextStartMs)
        val bgWords = pendingBackground?.let { parsePaxsenixWords(it, nextStartMs) }
        val text = stripWordMarkers(content).trim()
        val end = listOfNotNull(mainWords.lastOrNull()?.endMs, bgWords?.lastOrNull()?.endMs).maxOrNull()
        if (mainWords.isNotEmpty() && end != null) {
            builder.line(start, end, agent, mainWords, bgWords?.takeIf { it.isNotEmpty() })
        } else if (text.isNotBlank()) {
            builder.line(start, text)
        }
        hasLyrics = hasLyrics || text.isNotBlank() || mainWords.isNotEmpty()
        pendingLine = null
        pendingBackground = null
    }

    lines.forEach { raw ->
        val trimmed = raw.trim()
        val bgMatch = paxsenixBgRegex.matchEntire(trimmed)
        if (bgMatch != null) {
            pendingBackground = bgMatch.groupValues[1]
        } else {
            val match = paxsenixLineRegex.matchEntire(trimmed) ?: return@forEach
            appendPendingLine(MlxParser.tsToMs(match.groupValues[1]))
            pendingLine = match
        }
    }
    appendPendingLine()

    return builder.build().takeIf { hasLyrics }
}

private fun parsePaxsenixWords(
    content: String,
    nextStartMs: Long?,
): List<MlxWord> {
    val timestampMatches = wordTimestampRegex.findAll(content).toList()
    if (timestampMatches.isNotEmpty()) {
        val out = mutableListOf<MlxWord>()
        timestampMatches.forEachIndexed { index, match ->
            val start = MlxParser.tsToMs(match.groupValues[1])
            val segmentStart = match.range.last + 1
            val segmentEnd = timestampMatches.getOrNull(index + 1)?.range?.first ?: content.length
            val raw = content.substring(segmentStart, segmentEnd)
            if (raw.isEmpty()) return@forEachIndexed
            if (raw.first().isWhitespace() && out.isNotEmpty()) {
                out[out.lastIndex] = out.last().copy(hasTrailingSpace = true)
            }
            val text = raw.trim()
            if (text.isEmpty()) return@forEachIndexed
            val hasSpace = raw.last().isWhitespace()
            val end =
                timestampMatches
                    .getOrNull(index + 1)
                    ?.groupValues
                    ?.get(1)
                    ?.let { MlxParser.tsToMs(it) } ?: nextStartMs?.takeIf { it > start } ?: (start + 500L)
            out += MlxWord(text, start, end, hasSpace)
        }
        return out
    }
    val packedMatches = paxsenixPackedWordRegex.findAll(content).toList()
    val out = mutableListOf<MlxWord>()
    packedMatches.forEach { match ->
        val raw = match.groupValues[1]
        val start = (match.groupValues[2].toDoubleOrNull()?.times(1000))?.toLong() ?: return@forEach
        val end = (match.groupValues[3].toDoubleOrNull()?.times(1000))?.toLong() ?: return@forEach
        if (raw.isBlank()) {
            if (raw.isNotEmpty() && out.isNotEmpty()) {
                out[out.lastIndex] = out.last().copy(hasTrailingSpace = true)
            }
            return@forEach
        }
        if (raw.first().isWhitespace() && out.isNotEmpty()) {
            out[out.lastIndex] = out.last().copy(hasTrailingSpace = true)
        }
        val text = raw.trim()
        out += MlxWord(text, start, end, raw.last().isWhitespace())
    }
    return out
}

private fun stripWordMarkers(content: String): String =
    content
        .replace(timestampMarkerRegex, "")
        .replace(wordMarkerRegex, "")

internal fun enhancedLrcDocument(
    elrc: String,
    title: String,
    artist: String,
    source: String,
): ParsedDocument? {
    val mlx = enhancedLrcToMlx(elrc, title, artist, source) ?: return null
    return parseMlxDocument(mlx)?.copy(provider = source)
}

// ---------- Lyricsfile YAML subset ----------

private data class YamlLine(
    val indent: Int,
    val text: String,
)

private data class YLine(
    var text: String? = null,
    var startMs: Long? = null,
    var endMs: Long? = null,
    val words: MutableList<YWord> = mutableListOf(),
)

private data class YWord(
    var text: String? = null,
    var startMs: Long? = null,
    var endMs: Long? = null,
)

private fun parseYamlScalar(raw: String): String {
    val value = raw.trim()
    if (value.length >= 2 && value.startsWith("'") && value.endsWith("'")) {
        return value.substring(1, value.length - 1).replace("''", "'")
    }
    if (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
        return value.substring(1, value.length - 1)
            .replace("\\n", "\n")
            .replace("\\t", "\t")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }
    if (value == "null" || value == "~") return ""
    return value
}

private fun parseLyricsfileYaml(text: String): Triple<String?, Boolean, List<YLine>> {
    var version: String? = null
    var instrumental = false
    val lines = mutableListOf<YLine>()
    var currentLine: YLine? = null
    var currentWord: YWord? = null
    var inLines = false
    var inWords = false
    var inMetadata = false
    var lineListIndent: Int? = null

    for (raw in text.lines()) {
        if (raw.isBlank() || raw.trimStart().startsWith("#")) continue
        val indent = raw.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val trimmed = raw.trim()
        val isList = trimmed.startsWith("- ")
        if (indent == 0 && !isList) {
            inLines = trimmed == "lines:"
            inMetadata = trimmed == "metadata:"
            inWords = false
            currentLine = null
            currentWord = null
            when {
                trimmed.startsWith("version:") -> version = parseYamlScalar(trimmed.substringAfter(':'))
            }
            continue
        }
        if (inMetadata) {
            if (trimmed.startsWith("instrumental:")) {
                instrumental = parseYamlScalar(trimmed.substringAfter(':')).equals("true", ignoreCase = true)
            }
            continue
        }
        if (!inLines) continue
        if (isList) {
            val rest = trimmed.substring(2)
            // Word items sit deeper than the line list under the `words:` key.
            val listIndent = lineListIndent
            val wordItem = inWords && listIndent != null && indent > listIndent
            if (wordItem) {
                val word = YWord()
                currentWord = word
                currentLine?.words?.add(word)
                parseYamlKeyValue(rest, { key, value ->
                    when (key) {
                        "text" -> word.text = parseYamlScalar(value)
                        "start_ms" -> word.startMs = value.trim().toLongOrNull()
                        "end_ms" -> word.endMs = value.trim().toLongOrNull()
                    }
                })
            } else {
                val line = YLine()
                currentLine = line
                currentWord = null
                inWords = false
                lineListIndent = indent
                lines.add(line)
                parseYamlKeyValue(rest, { key, value ->
                    when (key) {
                        "text" -> line.text = parseYamlScalar(value)
                        "start_ms" -> line.startMs = value.trim().toLongOrNull()
                        "end_ms" -> line.endMs = value.trim().toLongOrNull()
                    }
                })
            }
        } else {
            val key = trimmed.substringBefore(':').trim()
            val value = trimmed.substringAfter(':', "")
            if (key == "words") {
                inWords = true
                currentWord = null
                continue
            }
            val word = currentWord
            val line = currentLine
            if (word != null && indent >= 4) {
                when (key) {
                    "text" -> word.text = parseYamlScalar(value)
                    "start_ms" -> word.startMs = value.trim().toLongOrNull()
                    "end_ms" -> word.endMs = value.trim().toLongOrNull()
                }
            } else if (line != null) {
                when (key) {
                    "text" -> line.text = parseYamlScalar(value)
                    "start_ms" -> line.startMs = value.trim().toLongOrNull()
                    "end_ms" -> line.endMs = value.trim().toLongOrNull()
                }
            }
        }
    }
    return Triple(version, instrumental, lines)
}

private inline fun parseYamlKeyValue(
    text: String,
    block: (String, String) -> Unit,
) {
    val idx = text.indexOf(':')
    if (idx <= 0) return
    block(text.substring(0, idx).trim(), text.substring(idx + 1))
}

internal fun lyricsfileToMlx(
    lyricsfile: String,
    title: String?,
    artist: String?,
    sourceId: String? = null,
): String? {
    val (version, instrumental, parsedLines) = parseLyricsfileYaml(lyricsfile)
    if (version != "1.0" || instrumental) return null
    val lines = parsedLines.filter { it.startMs != null }.sortedBy { it.startMs }
    val builder = MlxBuilder().meta("LrcLib", sourceId = sourceId).song(title = title, artist = artist)
    var hasLyrics = false
    lines.forEach { line ->
        val start = line.startMs ?: return@forEach
        val lineEnd = line.endMs?.takeIf { it >= start }
        val timedWords = line.words.filter { !it.text.isNullOrEmpty() && it.startMs != null }
        val words = mutableListOf<MlxWord>()
        timedWords.forEachIndexed { wordIndex, word ->
            val raw = word.text!!
            if (raw.first().isWhitespace() && words.isNotEmpty()) words[words.lastIndex] = words.last().copy(hasTrailingSpace = true)
            if (raw.isBlank()) return@forEachIndexed
            val wordStart = word.startMs!!
            val end =
                word.endMs?.takeIf { it >= wordStart }
                    ?: timedWords.getOrNull(wordIndex + 1)?.startMs?.takeIf { it > wordStart }
                    ?: lineEnd?.takeIf { it > wordStart }
                    ?: (wordStart + 500L)
            words += MlxWord(raw.trim(), wordStart, end, hasTrailingSpace = raw.last().isWhitespace())
        }
        val text = line.text?.trim().orEmpty()
        when {
            words.isNotEmpty() -> {
                builder.line(
                    minOf(start, words.minOf { it.startMs }),
                    maxOf(lineEnd ?: 0L, words.maxOf { it.endMs }),
                    words = words,
                )
            }
            text.isEmpty() -> return@forEach
            lineEnd != null -> builder.line(start, lineEnd, text)
            else -> builder.line(start, text)
        }
        hasLyrics = true
    }
    return if (hasLyrics) builder.build() else null
}
