/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Portions adapted for Utmusic.
 */
package com.usic.player.data.lyrics

import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import kotlin.math.max

data class ParsedWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val hasTrailingSpace: Boolean = true,
    val isBackground: Boolean = false,
    val isLineTimed: Boolean = false,
)

data class ParsedLine(
    val startMs: Long? = null,
    val endMs: Long? = null,
    val text: String = "",
    val words: List<ParsedWord> = emptyList(),
    val isBackground: Boolean = false,
    val backgroundText: String? = null,
    val agent: String? = null,
)

data class ParsedDocument(
    val lines: List<ParsedLine> = emptyList(),
    val provider: String? = null,
    val subprovider: String? = null,
    val artist: String? = null,
    val title: String? = null,
    val curator: String? = null,
    val ignoreRetiming: Boolean = false,
    val sourceId: String? = null,
    val songwriters: List<String> = emptyList(),
    // Singer/agent metadata keyed by the agent ids referenced from ParsedLine.agent.
    val agents: Map<String, AgentInfo> = emptyMap(),
)

enum class LyricsTimingKind {
    UNSYNCED,
    LINE_SYNCED,
    WORD_SYNCED,
}

internal fun ParsedDocument.timingKind(): LyricsTimingKind = lyricsTimingKind(lines)

/**
 * Provider-order preference used by the sequential repository loop: a higher timing kind always
 * wins; ties keep the earlier provider. A word-synced result ends the search.
 */
internal fun isBetterLyricsCandidate(
    timing: LyricsTimingKind,
    providerIndex: Int,
    bestTiming: LyricsTimingKind?,
    bestProviderIndex: Int,
): Boolean {
    if (bestTiming == null) return true
    if (timing != bestTiming) return timing > bestTiming
    return providerIndex < bestProviderIndex
}

internal fun lyricsTimingKind(lines: List<ParsedLine>): LyricsTimingKind {
    if (lines.any { line -> line.words.any { !it.isLineTimed && it.endMs > it.startMs } }) {
        return LyricsTimingKind.WORD_SYNCED
    }
    val visible = lines.filter { it.text.isNotBlank() || !it.backgroundText.isNullOrBlank() || it.words.isNotEmpty() }
    if (visible.isEmpty()) return LyricsTimingKind.UNSYNCED
    val hasLineTiming =
        if (visible.size == 1) {
            val line = visible.single()
            (line.startMs ?: 0L) > 0L || (line.endMs ?: 0L) > 0L
        } else {
            val first = visible.first().startMs ?: 0L
            visible.any { (it.startMs ?: 0L) != first }
        }
    return if (hasLineTiming) LyricsTimingKind.LINE_SYNCED else LyricsTimingKind.UNSYNCED
}

private val PLACEHOLDER_LYRIC = Regex("(?:test|sample|placeholder) (?:line|lyrics?)(?: \\d+)?[.!]?", RegexOption.IGNORE_CASE)

internal fun usableProviderLyrics(document: ParsedDocument): Boolean {
    val text =
        document.lines
            .filterNot { it.isBackground }
            .map { line ->
                line.text.trim().ifBlank {
                    line.words.filterNot { it.isBackground }.joinToString(" ") { it.text.trim() }.trim()
                }
            }
            .filter { it.isNotBlank() }
    return text.isNotEmpty() && !text.all { PLACEHOLDER_LYRIC.matches(it) }
}

internal fun playlistTimingKind(entries: List<LyricLine>): LyricsTimingKind {
    if (entries.any { line -> line.words.any { it.endMs > it.startMs } }) return LyricsTimingKind.WORD_SYNCED
    if (entries.isEmpty()) return LyricsTimingKind.UNSYNCED
    return LyricsTimingKind.LINE_SYNCED
}

internal fun ParsedWord.withoutTrailingSpace(): ParsedWord =
    if (text.endsWith(' ') || text.endsWith('\t')) copy(text = text.trimEnd()) else this

/**
 * Converts a parsed provider document to the flat list rendered by Utmusic.
 * Meta/background rows are intentionally not displayed as lyric lines, while background words that
 * belong to a foreground row are preserved in the parsed model and filtered out here.
 */
internal data class ConvertedLyrics(
    val lines: List<LyricLine>,
    val wordSynced: Boolean,
)

internal fun ParsedDocument.toLyricLines(durationMs: Long): ConvertedLyrics {
    val timing = timingKind()
    val source =
        lines.filter { line ->
            !line.isBackground &&
                (
                    line.text.isNotBlank() ||
                        line.words.any { word -> !word.isBackground && word.text.isNotBlank() }
                )
        }
    if (source.isEmpty()) return ConvertedLyrics(emptyList(), false)
    val sorted = source.sortedBy { it.startMs ?: Long.MAX_VALUE }

    return when (timing) {
        LyricsTimingKind.WORD_SYNCED -> {
            val result = mutableListOf<LyricLine>()
            sorted.forEachIndexed { index, line ->
                val leadWords = line.words.filter { !it.isBackground }
                val realWords = leadWords.filter { !it.isLineTimed && it.endMs > it.startMs && it.text.isNotBlank() }
                if (realWords.isNotEmpty()) {
                    val start = line.startMs ?: realWords.minOf { it.startMs }
                    val nextStart = sorted.getOrNull(index + 1)?.startMs
                    val end = line.endMs?.takeIf { it > start }
                        ?: leadWords.maxOfOrNull { it.endMs }?.takeIf { it > start }
                        ?: nextStart?.takeIf { it > start }
                        ?: (start + 4_000L)
                    val words = buildUiWords(leadWords, line.text)
                    val text = line.text.ifBlank { words.joinToString(" ") { it.text } }
                    result += LyricLine(start.coerceAtLeast(0L), max(start + 1L, end), text, words, agent = line.agent)
                } else {
                    val start = line.startMs ?: 0L
                    val nextStart = sorted.getOrNull(index + 1)?.startMs
                    val end = line.endMs?.takeIf { it > start }
                        ?: nextStart?.takeIf { it > start }
                        ?: (start + 4_000L)
                    val text = line.text.ifBlank { leadWords.joinToString(" ") { it.text } }
                    result += LyricTiming.retime(
                        LyricLine(start.coerceAtLeast(0L), max(start + 1L, end), text, agent = line.agent),
                        forceEstimated = true,
                    )
                }
            }
            ConvertedLyrics(result, true)
        }

        LyricsTimingKind.LINE_SYNCED -> {
            val result = sorted.mapIndexed { index, line ->
                val start = (line.startMs ?: 0L).coerceAtLeast(0L)
                val nextStart = sorted.getOrNull(index + 1)?.startMs
                val end = line.endMs?.takeIf { it > start }
                    ?: nextStart?.takeIf { it > start }
                    ?: (start + 4_000L)
                val text = line.text.ifBlank { line.words.filter { !it.isBackground }.joinToString(" ") { it.text } }
                LyricTiming.retime(
                    LyricLine(start, max(start + 1L, end), text, agent = line.agent),
                    forceEstimated = true,
                )
            }
            ConvertedLyrics(result, false)
        }

        LyricsTimingKind.UNSYNCED -> {
            val duration = durationMs.takeIf { it > 0L } ?: 180_000L
            val step = max(2_500L, duration / source.size)
            val result = sorted.mapIndexed { index, line ->
                val start = index * step
                val end = start + step
                val text = line.text.ifBlank { line.words.filter { !it.isBackground }.joinToString(" ") { it.text } }
                LyricTiming.retime(
                    LyricLine(start, end, text, agent = line.agent),
                    forceEstimated = true,
                )
            }
            ConvertedLyrics(result, false)
        }
    }
}

internal fun buildUiWords(
    words: List<ParsedWord>,
    lineText: String = "",
): List<LyricWord> {
    if (words.isEmpty()) return emptyList()
    val result = mutableListOf<LyricWord>()
    var group = mutableListOf<LyricWord>()

    fun emit() {
        if (group.isEmpty()) return
        val chunks = group.mapNotNull { w ->
            val cleanText = w.text.trim()
            if (cleanText.isEmpty()) null else w.copy(text = cleanText)
        }
        group = mutableListOf()
        if (chunks.isEmpty()) return
        val text = chunks.joinToString("") { it.text }.trim()
        if (text.isEmpty()) return
        val start = chunks.minOf { it.startMs }
        val end = chunks.maxOf { it.endMs }.coerceAtLeast(start + 1L)
        result += LyricWord(
            text = text,
            startMs = start,
            endMs = end,
            syllables = if (chunks.size > 1) chunks else emptyList(),
        )
    }

    val hasLineSpaces = lineText.any { it.isWhitespace() }
    var cursor = 0

    for (rawWord in words) {
        val rawText = rawWord.text
        val trimmed = rawText.trim()
        // A whitespace-only token acts as an explicit boundary between surrounding words.
        if (trimmed.isEmpty()) {
            if (rawWord.hasTrailingSpace || rawText.any { it.isWhitespace() }) {
                emit()
            }
            continue
        }

        // If this token starts with whitespace, flush whatever preceded it before starting a new word.
        if (rawText.first().isWhitespace() && group.isNotEmpty()) {
            emit()
        }

        var alignedTrailingSpace = false
        if (hasLineSpaces) {
            val matchIdx = lineText.indexOf(trimmed, cursor)
            if (matchIdx >= 0 && matchIdx - cursor <= 24) {
                val gap = lineText.substring(cursor, matchIdx)
                if (gap.all { it.isWhitespace() || !it.isLetterOrDigit() }) {
                    if (gap.any { it.isWhitespace() } && group.isNotEmpty()) {
                        emit()
                    }
                    cursor = matchIdx + trimmed.length
                    alignedTrailingSpace = lineText.getOrNull(cursor)?.isWhitespace() == true
                }
            }
        }

        val start = rawWord.startMs.coerceAtLeast(0L)
        val end = rawWord.endMs.coerceAtLeast(start)
        group += LyricWord(text = trimmed, startMs = start, endMs = end)

        val explicitTrailingSpace = rawWord.hasTrailingSpace || rawText.last().isWhitespace()
        if (explicitTrailingSpace || alignedTrailingSpace) {
            emit()
        }
    }
    emit()
    return result
}

internal fun LyricLine.withSanitizedWords(): LyricLine {
    if (words.isEmpty()) return this
    val cleanedText = text.trim()
    val hasTextSpaces = cleanedText.any { it.isWhitespace() }
    if (words.size == 1 && hasTextSpaces) {
        val single = words.single()
        val splitSyllables =
            if (single.syllables.size > 1) {
                splitByLineText(cleanedText, single.syllables)
            } else {
                emptyList()
            }
        if (splitSyllables.size > 1 &&
            splitSyllables.joinToString("") { it.text }.replace(WHITESPACE_REGEX, "") ==
            cleanedText.replace(WHITESPACE_REGEX, "")
        ) {
            return copy(words = splitSyllables)
        }
        return copy(words = LyricTiming.estimate(cleanedText, startMs, endMs))
    }
    return copy(words = words.mapNotNull { w -> w.text.trim().takeIf { it.isNotEmpty() }?.let { w.copy(text = it) } })
}

internal fun ParsedDocument.withProvider(
    provider: String,
    subprovider: String? = this.subprovider,
    sourceId: String? = this.sourceId,
    curator: String? = this.curator,
): ParsedDocument = copy(
    provider = provider,
    subprovider = subprovider,
    sourceId = sourceId,
    curator = curator,
)

internal fun ParsedDocument.providerLabel(): String {
    val base =
        if (provider.equals("Lyprio", ignoreCase = true)) {
            subprovider?.takeIf { it.isNotBlank() }?.let { "Lyprio/$it" } ?: "Lyprio"
        } else {
            provider.orEmpty()
        }
    val credit = curator?.takeIf { it.isNotBlank() }
    return if (credit != null) "$base · $credit" else base
}

internal fun removeMatchingIntroHeader(
    document: ParsedDocument,
    title: String,
    artist: String,
): ParsedDocument {
    fun normalize(text: String) = text.trim().split(Regex("\\s+")).joinToString(" ").lowercase()
    val normalizedTitle = normalize(title)
    val normalizedArtist = normalize(artist)
    if (normalizedTitle.isEmpty() || normalizedArtist.isEmpty()) return document
    val index = document.lines.indexOfFirst { it.text.isNotBlank() }
    val header = document.lines.getOrNull(index) ?: return document
    if (header.words.isNotEmpty() || header.isBackground || !header.backgroundText.isNullOrBlank()) return document
    val text = normalize(header.text)
    val matches =
        listOf(" - ", " – ", " — ").any { separator ->
            text == "$normalizedTitle$separator$normalizedArtist" || text == "$normalizedArtist$separator$normalizedTitle"
        }
    if (!matches || document.lines.drop(index + 1).none { it.text.isNotBlank() }) return document
    return document.copy(lines = document.lines.filterIndexed { i, _ -> i != index })
}

internal fun plainDocument(
    text: String,
    title: String?,
    artist: String?,
    provider: String?,
    sourceId: String? = null,
    curator: String? = null,
): ParsedDocument? {
    val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { ParsedLine(text = it) }.toList()
    if (lines.isEmpty()) return null
    return ParsedDocument(
        lines = lines,
        provider = provider,
        title = title,
        artist = artist,
        sourceId = sourceId,
        curator = curator,
    )
}
