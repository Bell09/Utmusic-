package com.usic.player.data.lyrics

import com.usic.player.model.LyricWord

/** Joins timed chunks into words, keeping each chunk as a syllable of its word. */
internal fun joinSyllables(chunks: List<Pair<LyricWord, Boolean>>): List<LyricWord> {
    val words = mutableListOf<LyricWord>()
    var group = mutableListOf<LyricWord>()
    chunks.forEachIndexed { i, (chunk, endsWord) ->
        group.add(chunk)
        if (endsWord || i == chunks.lastIndex) {
            words.add(
                LyricWord(
                    text = group.joinToString("") { it.text },
                    startMs = group.first().startMs,
                    endMs = group.maxOf { it.endMs },
                    syllables = if (group.size > 1) group.toList() else emptyList(),
                ),
            )
            group = mutableListOf()
        }
    }
    return words
}

/** Marks where words end by looking for whitespace after each chunk in the full line text. */
internal fun splitByLineText(line: String, chunks: List<LyricWord>): List<LyricWord> {
    var from = 0
    return joinSyllables(
        chunks.map { chunk ->
            val text = chunk.text.trim()
            val at = line.indexOf(text, from)
            if (at >= 0) from = at + text.length
            val endsWord = chunk.text.endsWith(' ') || at < 0 || line.getOrNull(from)?.isWhitespace() != false
            chunk.copy(text = text) to endsWord
        },
    )
}

/** Share of the word's letters already sung, from 0 to 1. */
internal fun sungFraction(word: LyricWord, positionMs: Long): Float {
    val total = word.syllables.sumOf { it.text.length }.coerceAtLeast(1)
    val sung = word.syllables.fold(0f) { acc, s ->
        val part = (positionMs - s.startMs).toFloat() / (s.endMs - s.startMs).coerceAtLeast(1L)
        acc + s.text.length * part.coerceIn(0f, 1f)
    }
    return (sung / total).coerceIn(0f, 1f)
}
