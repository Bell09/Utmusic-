/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.usic.player.data.lyrics


class MlxBuilder {
    private val metaLines = StringBuilder()
    private val songLines = StringBuilder()
    private val agentLines = StringBuilder()
    private val lyricLines = StringBuilder()
    private val romanLyricLines = StringBuilder()
    private val translatedLyricLines = StringBuilder()
    private var hasTranslations = false

    fun meta(
        source: String,
        version: String = "1.0",
        lastFetched: String = "",
        ignoreRetiming: Boolean = false,
        sourceId: String? = null,
        lyricsCurator: String? = null,
        lyricsCuratorId: String? = null,
        provider: String? = null,
        subprovider: String? = null,
    ): MlxBuilder {
        metaLines.clear()
        metaLines.appendLine("mlx_version=$version")
        metaLines.appendLine("lyric_source=$source")
        val effectiveLastFetched = lastFetched.ifBlank { java.time.Instant.now().toString() }
        metaLines.appendLine("last_fetched=$effectiveLastFetched")
        metaLines.appendLine("ignore_retiming=$ignoreRetiming")
        provider?.takeIf { it.isNotBlank() }?.let { metaLines.appendLine("provider=$it") }
        subprovider?.takeIf { it.isNotBlank() }?.let { metaLines.appendLine("subprovider=$it") }
        sourceId?.let { metaLines.appendLine("source_id=$it") }
        lyricsCurator?.let { metaLines.appendLine("lyrics_curator=$it") }
        lyricsCuratorId?.let { metaLines.appendLine("lyrics_curator_id=$it") }
        return this
    }

    fun song(
        title: String? = null,
        artist: String? = null,
        youtubeId: String? = null,
        songwriters: List<String>? = null,
        translationLanguage: String? = null,
    ): MlxBuilder {
        songLines.clear()
        if (title != null) songLines.appendLine("title=$title")
        if (artist != null) songLines.appendLine("artist=$artist")
        if (youtubeId != null) songLines.appendLine("youtube_id=$youtubeId")
        if (translationLanguage != null) songLines.appendLine("translation_language=$translationLanguage")
        if (!songwriters.isNullOrEmpty()) {
            songLines.appendLine("songwriters=${songwriters.joinToString(", ")}")
        }
        return this
    }

    fun songPart(
        name: String,
        startMs: Long? = null,
        endMs: Long? = null,
    ): MlxBuilder {
        if (startMs != null && endMs != null) {
            lyricLines.append("[part:")
            lyricLines.append(formatMs(startMs))
            lyricLines.append('~')
            lyricLines.append(formatMs(endMs))
            lyricLines.append(']')
        } else if (startMs != null) {
            lyricLines.append("[part:")
            lyricLines.append(formatMs(startMs))
            lyricLines.append(']')
        } else {
            lyricLines.append("[part]")
        }
        lyricLines.appendLine(name)
        return this
    }

    fun romanSongPart(
        name: String,
        startMs: Long? = null,
        endMs: Long? = null,
    ): MlxBuilder {
        if (startMs != null && endMs != null) {
            romanLyricLines.append("[part:")
            romanLyricLines.append(formatMs(startMs))
            romanLyricLines.append('~')
            romanLyricLines.append(formatMs(endMs))
            romanLyricLines.append(']')
        } else if (startMs != null) {
            romanLyricLines.append("[part:")
            romanLyricLines.append(formatMs(startMs))
            romanLyricLines.append(']')
        } else {
            romanLyricLines.append("[part]")
        }
        romanLyricLines.appendLine(name)
        return this
    }

    fun agent(
        id: String,
        type: AgentType,
        name: String? = null,
    ): MlxBuilder {
        agentLines.append(id)
        agentLines.append('=')
        agentLines.append(type.name.lowercase())
        if (name != null) {
            agentLines.append(',')
            agentLines.append(name)
        }
        agentLines.append('\n')
        return this
    }

    fun unsyncedLine(text: String): MlxBuilder {
        lyricLines.appendLine(text)
        return this
    }

    fun line(
        startMs: Long,
        text: String,
        agentId: String? = null,
    ): MlxBuilder {
        lyricLines.append(ts(startMs, agentId))
        lyricLines.appendLine(text)
        return this
    }

    fun line(
        startMs: Long,
        endMs: Long,
        text: String,
        agentId: String? = null,
        background: String? = null,
    ): MlxBuilder {
        lyricLines.append(header(startMs, endMs, agentId))
        lyricLines.append(text)
        if (background != null) lyricLines.append(" [bg:$background]")
        lyricLines.append('\n')
        return this
    }

    /** The last word end becomes the trailing timestamp; background words use inline [bg:...] syntax. */
    fun line(
        startMs: Long,
        endMs: Long,
        agentId: String? = null,
        words: List<MlxWord>,
        backgroundWords: List<MlxWord>? = null,
        isBackground: Boolean = false,
    ): MlxBuilder {
        if (words.isEmpty()) return this

        lyricLines.append(header(startMs, endMs, agentId))
        if (isBackground) lyricLines.append("{bg}")
        appendWords(lyricLines, words)

        if (!backgroundWords.isNullOrEmpty()) {
            lyricLines.append(" [bg:")
            appendWords(lyricLines, backgroundWords)
            lyricLines.append(']')
        }

        lyricLines.append('\n')
        return this
    }

    fun romanLine(
        startMs: Long,
        text: String,
    ): MlxBuilder {
        romanLyricLines.append(ts(startMs))
        romanLyricLines.appendLine(text)
        return this
    }

    fun romanLine(
        startMs: Long,
        endMs: Long,
        text: String,
        agentId: String? = null,
        background: String? = null,
    ): MlxBuilder {
        romanLyricLines.append(header(startMs, endMs, agentId))
        romanLyricLines.append(text)
        if (background != null) romanLyricLines.append(" [bg:$background]")
        romanLyricLines.append('\n')
        return this
    }

    fun romanLine(
        startMs: Long,
        endMs: Long,
        agentId: String? = null,
        words: List<MlxWord>,
        backgroundWords: List<MlxWord>? = null,
    ): MlxBuilder {
        if (words.isEmpty()) return this

        romanLyricLines.append(header(startMs, endMs, agentId))
        appendWords(romanLyricLines, words)

        if (!backgroundWords.isNullOrEmpty()) {
            romanLyricLines.append(" [bg:")
            appendWords(romanLyricLines, backgroundWords)
            romanLyricLines.append(']')
        }

        romanLyricLines.append('\n')
        return this
    }

    fun translatedLine(
        startMs: Long,
        text: String?,
        background: String? = null,
    ): MlxBuilder {
        translatedLyricLines.append(ts(startMs))
        translatedLyricLines.append(text.orEmpty())
        if (!background.isNullOrBlank()) translatedLyricLines.append(" [bg:$background]")
        translatedLyricLines.appendLine()
        hasTranslations = hasTranslations || !text.isNullOrBlank() || !background.isNullOrBlank()
        return this
    }

    private fun appendWords(
        target: StringBuilder,
        words: List<MlxWord>,
    ) {
        var lastEmittedMs: Long? = null
        for (w in words) {
            if (lastEmittedMs != w.startMs) {
                target.append(wts(w.startMs))
            }
            target.append(w.text)
            if (w.hasTrailingSpace) target.append(' ')
            target.append(wts(w.endMs))
            lastEmittedMs = w.endMs
        }
    }

    fun build(): String =
        buildString {
            appendLine("[meta]")
            append(metaLines)
            appendLine()
            appendLine("[song]")
            append(songLines)
            appendLine()
            if (agentLines.isNotEmpty()) {
                appendLine("[agents]")
                append(agentLines)
                appendLine()
            }
            appendLine("[lyrics]")
            append(lyricLines)
            if (romanLyricLines.isNotEmpty()) {
                appendLine()
                appendLine("[romanLyrics]")
                append(romanLyricLines)
            }
            if (hasTranslations) {
                appendLine()
                appendLine("[translatedLyrics]")
                append(translatedLyricLines)
            }
        }

    private fun ts(
        ms: Long,
        agentId: String? = null,
    ): String {
        val safeMs = ms.coerceAtLeast(0L)
        val m = safeMs / 60_000L
        val s = (safeMs % 60_000L) / 1_000L
        val mil = safeMs % 1_000L
        return buildString {
            append('[')
            append(m.toString().padStart(2, '0'))
            append(':')
            append(s.toString().padStart(2, '0'))
            append('.')
            append(mil.toString().padStart(3, '0'))
            if (agentId != null) {
                append('|')
                append(agentId)
            }
            append(']')
        }
    }

    private fun wts(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val m = safeMs / 60_000L
        val s = (safeMs % 60_000L) / 1_000L
        val mil = safeMs % 1_000L
        return buildString {
            append('<')
            append(m.toString().padStart(2, '0'))
            append(':')
            append(s.toString().padStart(2, '0'))
            append('.')
            append(mil.toString().padStart(3, '0'))
            append('>')
        }
    }

    private fun header(
        startMs: Long,
        endMs: Long,
        agentId: String?,
    ): String =
        buildString {
            val safeStart = startMs.coerceAtLeast(0L)
            val safeEnd = endMs.coerceAtLeast(safeStart)
            val m1 = safeStart / 60_000L
            val s1 = (safeStart % 60_000L) / 1_000L
            val ms1 = safeStart % 1_000L
            val m2 = safeEnd / 60_000L
            val s2 = (safeEnd % 60_000L) / 1_000L
            val ms2 = safeEnd % 1_000L
            append('[')
            append(m1.toString().padStart(2, '0'))
            append(':')
            append(s1.toString().padStart(2, '0'))
            append('.')
            append(ms1.toString().padStart(3, '0'))
            append('~')
            append(m2.toString().padStart(2, '0'))
            append(':')
            append(s2.toString().padStart(2, '0'))
            append('.')
            append(ms2.toString().padStart(3, '0'))
            if (agentId != null) {
                append('|')
                append(agentId)
            }
            append(']')
        }

    companion object {
        fun formatMs(ms: Long): String {
            val safeMs = ms.coerceAtLeast(0L)
            val m = safeMs / 60_000L
            val s = (safeMs % 60_000L) / 1_000L
            val mil = safeMs % 1_000L
            return "${m.toString().padStart(2,'0')}:${s.toString().padStart(2,'0')}.${mil.toString().padStart(3,'0')}"
        }
    }
}

data class MlxWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val hasTrailingSpace: Boolean = true,
)
