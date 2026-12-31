/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * TTML parser adapted for Utmusic.
 */
package com.usic.player.data.lyrics

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToLong

private const val TTML_STYLING_NS = "http://www.w3.org/ns/ttml#styling"
private const val MAX_TTML_SECONDS = 360_000.0
private val ttmlWhitespace = Regex("[ \\t\\r\\n]+")
private val asideRoles = setOf("x-bg", "x-translation", "x-roman")
private val rubyAnnotations = setOf("text", "textContainer", "delimiter")

private data class TtmlWord(
    val text: String,
    val startSec: Double,
    val endSec: Double,
    val hasTrailingSpace: Boolean = true,
)

private data class TtmlSongPartInfo(
    val name: String,
    val startSec: Double? = null,
    val endSec: Double? = null,
)

private data class TtmlLine(
    val text: String,
    val startTime: Double,
    val endTime: Double? = null,
    val words: List<TtmlWord>,
    val agent: String?,
    val isBackground: Boolean,
    val key: String? = null,
    val songPart: TtmlSongPartInfo? = null,
    val translation: String? = null,
    val romanization: TtmlLine? = null,
    /** Background vocals sort with the line they belong to, even when another singer starts in between. */
    val sortTime: Double = startTime,
)

private data class TtmlTranslation(
    val text: String,
    val background: String?,
)

private class TtmlContext(
    private val offset: Double,
    val translationLanguage: String,
    val newlinesSeparateWords: Boolean,
) {
    fun time(value: String): Double = (parseTime(value) + offset).coerceAtLeast(0.0)

    fun begin(element: XmlElement): Double? = timingAttr(element, "begin").takeIf { it.isNotEmpty() }?.let(::time)

    fun end(
        element: XmlElement,
        start: Double?,
    ): Double? =
        timingAttr(element, "end").takeIf { it.isNotEmpty() }?.let(::time)
            ?: timingAttr(element, "dur").takeIf { it.isNotEmpty() }?.let { duration ->
                // Count from the written start. A negative offset can move the start to zero, which would lengthen the line.
                val begin = timingAttr(element, "begin").ifEmpty { return start?.plus(parseTime(duration)) }
                (parseTime(begin) + parseTime(duration) + offset).coerceAtLeast(0.0)
            }
}

private fun Double.toMs(): Long = (this * 1000).roundToLong()

private data class AgentEntry(
    val mlxId: String,
    val type: AgentType,
)

internal fun parseTtmlToMlx(
    ttml: String,
    title: String,
    artist: String,
    source: String,
    ignoreRetiming: Boolean = false,
    sourceId: String? = null,
    lyricsCurator: String? = null,
    lyricsCuratorId: String? = null,
    keepOtherTranslation: Boolean = false,
): String {
    if (!isTtmlWithinLimits(ttml)) return ""
    val lines = mutableListOf<TtmlLine>()
    val agentTypes = mutableMapOf<String, String>()

    try {
        val root = parseXml(ttml)
        if (root.localName != "tt") return ""

        // Read the setting only for documents with translations; parsing must not depend on platform storage otherwise.
        val translationLanguage =
            if (ttml.contains("translation")) {
                val target = lyricsTranslationTargetLanguage()
                val available = if (keepOtherTranslation) translationLanguages(root) else emptyList()
                if (available.none { lyricsTranslationLanguageMatches(it, target) }) available.firstOrNull() ?: target else target
            } else {
                ""
            }

        var globalOffset = 0.0
        val songwriters = mutableListOf<String>()
        findChild(root, "head")?.let { head ->
            findChild(head, "metadata")?.let { meta ->
                findChild(meta, "audio")?.let { globalOffset = it.getAttribute("lyricOffset").toDoubleOrNull() ?: 0.0 }
                for (child in meta.children) {
                    val name = child.localName
                    if (name == "agent") {
                        val id = child.getAttribute("xml:id")
                        if (id.isNotEmpty()) agentTypes[id] = getAttr(child, "type").lowercase()
                    } else if (name == "iTunesMetadata" || name == "itunesmetadata" || name == "songwriters" || name == "sourceMetadata" ||
                        name == "sourcemetadata"
                    ) {
                        extractSongwriters(child, songwriters)
                    }
                }
            }
        }

        val context = TtmlContext(globalOffset, translationLanguage, newlinesSeparateWords(root))
        findChild(root, "body")?.let { walk(it, lines, context) }

        val romanLinesList = parseTransliterations(root, context).take(MAX_TTML_LINES)
        val romanKeyMap = romanLinesList.filter { !it.key.isNullOrBlank() }.associateBy { it.key!! }
        val romanTimeMap = romanLinesList.groupBy { (it.startTime * 4).toLong() }

        val translations = parseTranslations(root, translationLanguage)
        val sortedLines = lines.sortedBy { it.sortTime }

        if (sortedLines.isEmpty()) {
            val plainLines = mutableListOf<String>()

            fun collectPlain(element: XmlElement) {
                if (element.localName == "p") {
                    val text = visibleText(element).trim()
                    if (text.isNotEmpty()) plainLines.add(text)
                    return
                }
                for (child in element.children) {
                    collectPlain(child)
                }
            }
            findChild(root, "body")?.let { collectPlain(it) }
            if (plainLines.isNotEmpty()) {
                val builder =
                    MlxBuilder()
                        .meta(
                            source = source,
                            ignoreRetiming = ignoreRetiming,
                            sourceId = sourceId,
                            lyricsCurator = lyricsCurator,
                            lyricsCuratorId = lyricsCuratorId,
                        ).song(
                            title = title,
                            artist = artist,
                            songwriters = songwriters.takeIf { it.isNotEmpty() },
                            translationLanguage =
                                translationLanguage.takeIf {
                                    translations.isNotEmpty() ||
                                        sortedLines.any { it.translation != null }
                                },
                        )
                plainLines.forEach { builder.unsyncedLine(it) }
                return builder.build()
            }
            return ""
        }

        // Some editors reference singers without declaring them in the head.
        sortedLines.forEach { line ->
            val id = line.agent.orEmpty()
            if (id.isNotEmpty() && id !in agentTypes) {
                agentTypes[id] =
                    when (id) {
                        "v1000" -> "group"
                        "v2000" -> "other"
                        else -> "person"
                    }
            }
        }

        val agentMap = mutableMapOf<String, AgentEntry>()
        var personCount = 0
        var groupCount = 0
        var otherCount = 0
        agentTypes.forEach { (id, type) ->
            val agentType =
                when (type) {
                    "group" -> AgentType.GROUP
                    "other" -> AgentType.OTHER
                    else -> AgentType.PERSON
                }
            val mlxId =
                when (agentType) {
                    AgentType.GROUP -> "v${1000 + ++groupCount}"
                    AgentType.OTHER -> "v${2000 + ++otherCount}"
                    AgentType.PERSON -> "v${++personCount}"
                }
            agentMap[id] = AgentEntry(mlxId, agentType)
        }

        val isMultiAgent = agentMap.size > 1
        val builder =
            MlxBuilder()
                .meta(
                    source = source,
                    ignoreRetiming = ignoreRetiming,
                    sourceId = sourceId,
                    lyricsCurator = lyricsCurator,
                    lyricsCuratorId = lyricsCuratorId,
                ).song(
                    title = title,
                    artist = artist,
                    songwriters = songwriters.takeIf { it.isNotEmpty() },
                    translationLanguage =
                        translationLanguage.takeIf {
                            translations.isNotEmpty() ||
                                sortedLines.any { it.translation != null }
                        },
                )
        if (isMultiAgent) agentMap.forEach { (_, e) -> builder.agent(e.mlxId, e.type) }

        val consumed = mutableSetOf<Int>()
        var mainLineCount = 0
        var lastEmittedPart: TtmlSongPartInfo? = null
        var lastEmittedRomanPart: TtmlSongPartInfo? = null
        var separateBackgroundTranslation: String? = null

        sortedLines.forEachIndexed { idx, line ->
            if (idx in consumed) return@forEachIndexed

            if (line.songPart != null && line.songPart != lastEmittedPart) {
                val part = line.songPart
                val partStartMs = part.startSec?.let { it.toMs() } ?: line.startTime.toMs()
                val partEndMs = part.endSec?.let { it.toMs() }
                builder.songPart(part.name, partStartMs, partEndMs)
                lastEmittedPart = part
            }

            val startMs = line.startTime.toMs()
            val endMs = line.endTime?.let { it.toMs() }
            val agentId = if (isMultiAgent) line.agent?.let { agentMap[it]?.mlxId } else null

            val nextBg = sortedLines.getOrNull(idx + 1)?.takeIf { it.isBackground }
            val bgWords =
                if (nextBg != null && nextBg.words.isNotEmpty() && !line.isBackground && endMs != null) {
                    consumed.add(idx + 1)
                    nextBg.words
                } else {
                    null
                }

            if (line.isBackground && line.words.isEmpty()) {
                if (endMs != null) {
                    builder.line(startMs, endMs, "{bg}${line.text}", agentId)
                } else {
                    builder.line(startMs, "{bg}${line.text}", agentId)
                }
            } else if (line.words.isNotEmpty() && endMs != null) {
                val mainWords =
                    line.words.map {
                        MlxWord(
                            it.text,
                            it.startSec.toMs(),
                            it.endSec.toMs(),
                            it.hasTrailingSpace,
                        )
                    }
                val bg = bgWords?.map { MlxWord(it.text, it.startSec.toMs(), it.endSec.toMs(), it.hasTrailingSpace) }
                builder.line(startMs, endMs, agentId, mainWords, bg, isBackground = line.isBackground)
            } else if (endMs != null) {
                val bgText = bgWords?.joinToString("") { it.text + if (it.hasTrailingSpace) " " else "" }?.trim()
                builder.line(startMs, endMs, line.text, agentId, bgText)
            } else {
                builder.line(startMs, line.text, agentId)
            }

            val translation = translations[line.key]
            builder.translatedLine(
                startMs,
                line.translation ?: translation?.text ?: separateBackgroundTranslation.takeIf { line.isBackground },
                nextBg?.takeIf { bgWords != null }?.let { it.translation ?: translation?.background },
            )
            // Background vocals without word times become a line of their own.
            separateBackgroundTranslation = translation?.background.takeIf { nextBg != null && bgWords == null }

            if (!line.isBackground) {
                val currentIdx = mainLineCount++
                val romanMatch =
                    line.romanization ?: (if (!line.key.isNullOrBlank()) romanKeyMap[line.key] else null)
                        ?: (-1L..1L)
                            .asSequence()
                            .flatMap { romanTimeMap[(line.startTime * 4).toLong() + it].orEmpty().asSequence() }
                            .minByOrNull { kotlin.math.abs(it.startTime - line.startTime) }
                            ?.takeIf { kotlin.math.abs(it.startTime - line.startTime) < 0.25 }
                        ?: romanLinesList.getOrNull(currentIdx)?.takeIf { it.key == null || line.key == null }

                if (romanMatch != null) {
                    if (line.songPart != null && line.songPart != lastEmittedRomanPart) {
                        val part = line.songPart
                        val rStartMs = part.startSec?.let { it.toMs() } ?: line.startTime.toMs()
                        val rEndMs = part.endSec?.let { it.toMs() }
                        builder.romanSongPart(part.name, rStartMs, rEndMs)
                        lastEmittedRomanPart = part
                    }
                    val rEndMs = romanMatch.endTime?.let { it.toMs() } ?: endMs
                    if (romanMatch.words.isNotEmpty() && rEndMs != null) {
                        val rMainWords =
                            romanMatch.words.map {
                                MlxWord(
                                    it.text,
                                    it.startSec.toMs(),
                                    it.endSec.toMs(),
                                    it.hasTrailingSpace,
                                )
                            }
                        builder.romanLine(startMs, rEndMs, agentId, rMainWords, null)
                    } else if (rEndMs != null) {
                        builder.romanLine(startMs, rEndMs, romanMatch.text, agentId, null)
                    } else {
                        builder.romanLine(startMs, romanMatch.text)
                    }
                }
            }
        }

        return builder.build()
    } catch (_: Exception) {
        return ""
    }
}

private const val MAX_TTML_CHARS = 512 * 1_024
internal const val MAX_TTML_DEPTH = 64
internal const val MAX_TTML_NODES = 10_000
private const val MAX_TTML_LINES = 5_000

internal fun isTtmlWithinLimits(text: String): Boolean {
    if (text.length > MAX_TTML_CHARS) return false
    var index = 0
    var depth = 0
    var nodes = 0
    while (index < text.length) {
        if (text[index] != '<') {
            index++
            continue
        }
        val marker = text.getOrNull(index + 1)
        val sectionEnd =
            when {
                text.startsWith("<!--", index) -> "-->"
                text.startsWith("<![CDATA[", index) -> "]]>"
                marker == '?' -> "?>"
                else -> null
            }
        if (sectionEnd != null) {
            val end = text.indexOf(sectionEnd, index + 2)
            if (end < 0) return false
            index = end + sectionEnd.length
            continue
        }
        var cursor = index + 1
        var quote: Char? = null
        while (cursor < text.length) {
            val char = text[cursor]
            if (quote == null && (char == '\'' || char == '"')) {
                quote = char
            } else if (char == quote) {
                quote = null
            }
            if (char == '>' && quote == null) break
            cursor++
        }
        if (cursor >= text.length) return false
        if (marker == '/') {
            if (--depth < 0) return false
        } else if (marker != '!') {
            nodes++
            if (nodes > MAX_TTML_NODES) return false
            if (text
                    .substring(index, cursor)
                    .trimEnd()
                    .endsWith('/')
                    .not() && ++depth > MAX_TTML_DEPTH
            ) {
                return false
            }
        }
        index = cursor + 1
    }
    return depth == 0
}

private fun findChild(
    parent: XmlElement,
    name: String,
): XmlElement? = parent.children.firstOrNull { it.localName == name }

private fun getAttr(
    el: XmlElement,
    localName: String,
): String {
    val itunes = el.getAttribute("itunes:$localName")
    if (itunes.isNotEmpty()) return itunes
    val itunesNs = el.getAttributeNS("http://music.apple.com/lyric-ttml-internal", localName)
    if (itunesNs.isNotEmpty()) return itunesNs
    val lrc = el.getAttribute("lrc:$localName")
    if (lrc.isNotEmpty()) return lrc
    val lrcNs = el.getAttributeNS("http://lrc.red/lyric-ttml-internal", localName)
    if (lrcNs.isNotEmpty()) return lrcNs
    val ttm = el.getAttribute("ttm:$localName")
    if (ttm.isNotEmpty()) return ttm
    val direct = el.getAttribute(localName)
    if (direct.isNotEmpty()) return direct
    val metadata = el.getAttributeNS("http://www.w3.org/ns/ttml#metadata", localName)
    if (metadata.isNotEmpty()) return metadata
    // Tools disagree on the iTunes namespace address, so accept the name under any other prefix.
    return el.attributes.entries
        .firstOrNull { (key, _) -> key.substringAfter(':', "") == localName && !key.startsWith("xml") }
        ?.value
        .orEmpty()
}

private fun timingAttr(
    el: XmlElement,
    localName: String,
): String = el.getAttribute(localName).ifEmpty { getAttr(el, localName) }

private fun rubyAttr(el: XmlElement): String = el.getAttribute("tts:ruby").ifEmpty { el.getAttributeNS(TTML_STYLING_NS, "ruby") }

/** Background vocals, translations, romanization and ruby readings are not part of the line text. */
private fun isAside(el: XmlElement): Boolean = getAttr(el, "role") in asideRoles || rubyAttr(el) in rubyAnnotations

private fun StringBuilder.appendVisibleText(el: XmlElement) {
    for (child in el.childNodes) {
        when (child) {
            is XmlText -> {
                append(child.value)
            }

            is XmlElement -> {
                if (child.localName == "br") {
                    append(' ')
                } else if (!isAside(child)) {
                    appendVisibleText(child)
                }
            }
        }
    }
}

/** Line breaks in the file are formatting, and would end the line in the MLX text built from it. */
private fun visibleText(el: XmlElement): String = buildString { appendVisibleText(el) }.replace(ttmlWhitespace, " ")

private fun isLineBreak(char: Char?) = char == '\n' || char == '\r'

/**
 * Indented files put a line break between all spans, whether they are words or syllables. The breaks only separate words when
 * the container marks no word boundary with a real space.
 */
private fun newlinesSeparateWords(root: XmlElement): Boolean = newlinesSeparateWordsIn(root) ?: false

private fun newlinesSeparateWordsIn(element: XmlElement): Boolean? {
    var hasLineBreaks = false

    fun hasExplicitSpaces(node: XmlElement): Boolean {
        for (child in node.children) {
            if (child.localName == "span" && !isAside(child) && timingAttr(child, "begin").isNotEmpty()) {
                val text = child.textContent
                if (text.startsWith(' ') || text.endsWith(' ')) return true
                val separator = child.nextSibling as? XmlText
                val next = separator?.nextSibling as? XmlElement
                if (separator != null && next != null && !isAside(next)) {
                    if (isLineBreak(separator.value.firstOrNull())) hasLineBreaks = true else return true
                }
            }
            if (hasExplicitSpaces(child)) return true
        }
        return false
    }
    if (hasExplicitSpaces(element)) return false
    return if (hasLineBreaks) true else null
}

private fun isUnspacedScript(char: Char?): Boolean =
    char != null && (char in '\u3000'..'\u30ff' || char in '\u3400'..'\u9fff' || char in '\uff00'..'\uffef' || char in '\u0e00'..'\u0e7f')

private data class WalkItem(
    val element: XmlElement,
    val agent: String?,
    val songPart: TtmlSongPartInfo?,
)

private fun songPartName(el: XmlElement): String? = getAttr(el, "songPart").ifEmpty { getAttr(el, "song-part") }.takeIf { it.isNotBlank() }

private fun walk(
    element: XmlElement,
    lines: MutableList<TtmlLine>,
    context: TtmlContext,
) {
    val pending = ArrayDeque<WalkItem>()
    pending.addLast(WalkItem(element, null, null))
    while (pending.isNotEmpty() && lines.size < MAX_TTML_LINES) {
        val (current, inheritedAgent, inheritedSongPart) = pending.removeLast()
        var currentAgent = inheritedAgent
        var currentSongPart = inheritedSongPart
        when (current.localName) {
            "div" -> {
                getAttr(current, "agent").let { if (it.isNotEmpty()) currentAgent = it }
                songPartName(current)?.let { name ->
                    val begin = context.begin(current)
                    currentSongPart = TtmlSongPartInfo(name = name, startSec = begin, endSec = context.end(current, begin))
                }
            }

            "p" -> {
                parseP(current, lines, currentAgent, currentSongPart, context)
                continue
            }
        }
        val children = current.children
        for (index in children.lastIndex downTo 0) {
            pending.addLast(WalkItem(children[index], currentAgent, currentSongPart))
        }
    }
}

private fun parseP(
    p: XmlElement,
    lines: MutableList<TtmlLine>,
    divAgent: String?,
    divSongPart: TtmlSongPartInfo?,
    context: TtmlContext,
) {
    val isPBackground = getAttr(p, "role") == "x-bg"
    val wordSpans = mutableListOf<XmlElement>()
    val backgroundSpans = mutableListOf<XmlElement>()
    for (child in p.children) {
        if (child.localName != "span") continue
        if (getAttr(child, "role") == "x-bg") {
            if (isPBackground) {
                wordSpans.addAll(child.children.filter { it.localName == "span" }.ifEmpty { listOf(child) })
            } else {
                backgroundSpans.add(child)
            }
        } else if (!isAside(child)) {
            wordSpans.add(child)
        }
    }
    val words = parseWords(p, context, wordSpans)

    val startTime =
        context.begin(p)
            ?: words.minOfOrNull { it.startSec }
            ?: wordSpans.mapNotNull(context::begin).minOrNull()
            ?: backgroundSpans.mapNotNull(context::begin).minOrNull()
            ?: return
    val endTime = context.end(p, startTime)?.takeIf { it > startTime } ?: words.maxOfOrNull { it.endSec }

    val agent = getAttr(p, "agent").ifEmpty { divAgent }
    val pKey = getAttr(p, "key").ifEmpty { getAttr(p, "for") }.ifEmpty { getAttr(p, "id") }.takeIf { it.isNotEmpty() }
    val pSongPart = songPartName(p)?.let { TtmlSongPartInfo(name = it, startSec = startTime, endSec = endTime) } ?: divSongPart

    val lineText = if (words.isEmpty()) visibleText(p).trim() else buildLineText(words)
    if (lineText.isNotEmpty()) {
        lines.add(
            TtmlLine(
                lineText,
                startTime,
                endTime,
                words,
                agent,
                isPBackground,
                pKey,
                pSongPart,
                inlineTranslation(p, context.translationLanguage),
                inlineRomanization(p, startTime, context),
            ),
        )
    }
    backgroundSpans.mapNotNullTo(lines) { parseBackgroundSpan(it, startTime, pSongPart, context) }
}

private fun timedDescendants(el: XmlElement): List<XmlElement> =
    el.children.flatMap { child -> if (timingAttr(child, "begin").isNotEmpty()) listOf(child) else timedDescendants(child) }

/** Returns no words when one of them has no end, because the line would then miss that word. */
private fun parseWords(
    container: XmlElement,
    context: TtmlContext,
    spans: List<XmlElement> = container.children.filter { it.localName == "span" && !isAside(it) },
): List<TtmlWord> {
    val containerEnd = context.end(container, context.begin(container))
    val localNewlinesSeparateWords = newlinesSeparateWordsIn(container) ?: context.newlinesSeparateWords
    val words = mutableListOf<TtmlWord>()
    spans.forEach { parseWordSpan(it, context, localNewlinesSeparateWords, words, containerEnd) }
    if (words.any { it.endSec.isNaN() }) return emptyList()
    val normalized = mutableListOf<TtmlWord>()
    for (word in words) {
        if (word.text.isBlank()) {
            if ((word.hasTrailingSpace || word.text.isNotEmpty()) && normalized.isNotEmpty()) {
                normalized[normalized.lastIndex] = normalized.last().copy(hasTrailingSpace = true)
            }
            continue
        }
        if (word.text.first().isWhitespace() && normalized.isNotEmpty()) {
            normalized[normalized.lastIndex] = normalized.last().copy(hasTrailingSpace = true)
        }
        val clean = word.text.trimStart()
        if (clean.isNotEmpty()) {
            normalized.add(word.copy(text = clean))
        }
    }
    return normalized
}

/** A word without an end lasts until the next one starts, or until its line ends. */
private fun inheritedEnd(
    span: XmlElement,
    start: Double,
    context: TtmlContext,
    containerEnd: Double?,
): Double {
    val nextStart =
        generateSequence(span.nextSibling) { it.nextSibling }
            .filterIsInstance<XmlElement>()
            .filterNot(::isAside)
            .firstNotNullOfOrNull(context::begin)
    return (nextStart ?: containerEnd)?.coerceAtLeast(start) ?: Double.NaN
}

private fun parseWordSpan(
    span: XmlElement,
    context: TtmlContext,
    newlinesSeparateWords: Boolean,
    out: MutableList<TtmlWord>,
    containerEnd: Double?,
) {
    var start = context.begin(span)
    var end = context.end(span, start)
    val isRuby = rubyAttr(span) == "container"
    if (isRuby && (start == null || end == null)) {
        // Ruby puts the timing on the reading instead of the word.
        val readings = timedDescendants(span)
        start = readings.mapNotNull(context::begin).minOrNull()
        end = readings.mapNotNull { context.end(it, context.begin(it)) }.maxOrNull()
    }
    if (start != null && end == null && timedDescendants(span).isEmpty()) end = inheritedEnd(span, start, context, containerEnd)
    if (start == null || end == null) {
        val firstNew = out.size
        for (child in span.children) {
            if (child.localName == "span" && !isAside(child)) {
                parseWordSpan(child, context, newlinesSeparateWords, out, containerEnd)
            }
        }
        if (out.size > firstNew &&
            separatorAfter(span, newlinesSeparateWords).startsWith(' ')
        ) {
            out[out.lastIndex] = out.last().copy(hasTrailingSpace = true)
        }
        return
    }
    val text = visibleText(span).let { if (isRuby) it.trim() else it }
    val fullText = (text + separatorAfter(span, newlinesSeparateWords)).replace(ttmlWhitespace, " ")
    out.add(TtmlWord(fullText.removeSuffix(" "), start, end, hasTrailingSpace = fullText.endsWith(' ')))
}

private fun separatorAfter(
    span: XmlElement,
    newlinesSeparateWords: Boolean,
): String {
    val separator = span.nextSibling as? XmlText ?: return ""
    if (separator.value.isNotBlank() || !isLineBreak(separator.value.first())) return separator.value.replace(ttmlWhitespace, " ")
    if (!newlinesSeparateWords) return ""
    val next = separator.nextSibling as? XmlElement ?: return ""
    val touchesUnspacedScript =
        isUnspacedScript(visibleText(span).trim().lastOrNull()) || isUnspacedScript(visibleText(next).trim().firstOrNull())
    return if (touchesUnspacedScript) "" else " "
}

private fun parseBackgroundSpan(
    span: XmlElement,
    parentStart: Double,
    songPart: TtmlSongPartInfo?,
    context: TtmlContext,
): TtmlLine? {
    val words = parseWords(span, context)
    val text = if (words.isEmpty()) visibleText(span).trim() else buildLineText(words)
    if (text.isEmpty()) return null
    val start = context.begin(span) ?: words.minOfOrNull { it.startSec } ?: parentStart
    return TtmlLine(
        text,
        start,
        context.end(span, start)?.takeIf { it > start } ?: words.maxOfOrNull { it.endSec },
        words,
        null,
        true,
        songPart = songPart,
        translation = inlineTranslation(span, context.translationLanguage),
        sortTime = parentStart,
    )
}

private fun inlineRomanization(
    element: XmlElement,
    startTime: Double,
    context: TtmlContext,
): TtmlLine? {
    val roman = element.children.firstOrNull { getAttr(it, "role") == "x-roman" } ?: return null
    val words = parseWords(roman, context)
    val text = if (words.isEmpty()) visibleText(roman).trim() else buildLineText(words)
    return if (text.isEmpty()) null else TtmlLine(text, startTime, null, words, null, false)
}

private fun extractSongwriters(
    element: XmlElement,
    out: MutableList<String>,
) {
    for (child in element.children) {
        val name = child.localName
        if (name == "songwriters" || name == "songWriters" || name == "iTunesMetadata" || name == "itunesmetadata" ||
            name == "sourceMetadata" ||
            name == "sourcemetadata"
        ) {
            extractSongwriters(child, out)
        } else if (name == "songwriter" || name == "songWriter") {
            val writer = child.textContent.trim()
            if (writer.isNotEmpty() && writer !in out) {
                out.add(writer)
            }
        }
    }
}

private fun buildLineText(words: List<TtmlWord>) =
    buildString {
        words.forEachIndexed { i, w ->
            append(w.text)
            if (w.hasTrailingSpace && !w.text.endsWith('-') && i < words.lastIndex) append(" ")
        }
    }.trim()

private fun inlineTranslation(
    element: XmlElement,
    targetLanguage: String,
): String? =
    element.children
        .firstOrNull {
            getAttr(it, "role") == "x-translation" && lyricsTranslationLanguageMatches(it.getAttribute("xml:lang"), targetLanguage)
        }?.let(::visibleText)
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

private fun translationLanguages(element: XmlElement): List<String> =
    element.children.flatMap { child ->
        val language = child.getAttribute("xml:lang")
        val isTranslation = child.localName == "translation" || getAttr(child, "role") == "x-translation"
        if (isTranslation && language.isNotBlank()) listOf(language) else translationLanguages(child)
    }

private fun parseTranslations(
    root: XmlElement,
    targetLanguage: String,
): Map<String, TtmlTranslation> {
    val translations = mutableMapOf<String, TtmlTranslation>()

    fun collect(element: XmlElement) {
        if (element.localName == "translation" && lyricsTranslationLanguageMatches(element.getAttribute("xml:lang"), targetLanguage)) {
            element.children.filter { it.localName == "text" }.forEach { text ->
                val key = getAttr(text, "for")
                val value = visibleText(text).trim()
                val background =
                    text.children
                        .firstOrNull { getAttr(it, "role") == "x-bg" }
                        ?.let(::visibleText)
                        ?.trim()
                if (key.isNotBlank() && (value.isNotEmpty() || !background.isNullOrEmpty())) {
                    translations[key] = TtmlTranslation(value, background)
                }
            }
        } else {
            element.children.forEach(::collect)
        }
    }
    findChild(root, "head")?.let(::collect)
    return translations
}

private fun parseTransliterations(
    root: XmlElement,
    context: TtmlContext,
): List<TtmlLine> {
    val result = mutableListOf<TtmlLine>()

    fun walkForTransliteration(node: XmlElement) {
        for (child in node.children) {
            val name = child.localName
            if (name == "transliteration" || name == "transliterations") {
                parseTransliterationElement(child, context, result)
            } else {
                walkForTransliteration(child)
            }
        }
    }
    walkForTransliteration(root)
    return result
}

private fun parseTransliterationElement(
    container: XmlElement,
    context: TtmlContext,
    out: MutableList<TtmlLine>,
) {
    for (child in container.children) {
        val name = child.localName
        if (name == "transliteration") {
            parseTransliterationElement(child, context, out)
        } else if (name == "text" || name == "p") {
            val lineKey =
                getAttr(
                    child,
                    "for",
                ).ifEmpty { getAttr(child, "key") }.ifEmpty { getAttr(child, "id") }.takeIf { it.isNotEmpty() }
            val words = parseWords(child, context)
            val lineText = if (words.isEmpty()) visibleText(child).trim() else buildLineText(words)
            if (lineText.isNotEmpty()) {
                out.add(TtmlLine(lineText, words.firstOrNull()?.startSec ?: 0.0, words.lastOrNull()?.endSec, words, null, false, lineKey))
            }
        }
    }
}

/** Fails on times it cannot read. Treating them as zero would stack those lines at the start of the song. */
private fun parseTime(time: String): Double {
    val value = time.trim().replace(',', '.')
    val seconds =
        if (':' in value) {
            val parts = value.split(':')
            if (parts.size >
                3
            ) {
                null
            } else {
                parts.fold(0.0 as Double?) { total, part -> part.toDoubleOrNull()?.let { total?.times(60)?.plus(it) } }
            }
        } else {
            val number = value.trimEnd { it.isLetter() }
            val scale =
                when (value.removePrefix(number)) {
                    "", "s" -> 1.0
                    "ms" -> 0.001
                    "m" -> 60.0
                    "h" -> 3600.0
                    else -> null
                }
            scale?.let { number.toDoubleOrNull()?.times(it) }
        }
    require(seconds != null && seconds in 0.0..MAX_TTML_SECONDS) { "Unsupported TTML time" }
    return seconds
}

