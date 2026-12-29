package com.usic.player.data.lyrics

import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import kotlin.math.abs

/** Word timing estimates for lyrics that only carry line timestamps. */
internal object LyricTiming {

    /**
     * Words are weighted by length and packed into the time a line is likely sung,
     * not the whole gap up to the next line (which may include an instrumental).
     * The last word stays lit until the line ends.
     */
    fun estimate(text: String, startMs: Long, endMs: Long): List<LyricWord> {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val span = (endMs - startMs).coerceAtLeast(300L)
        val typical = words.sumOf { it.length } * 90L + words.size * 110L
        val sung = minOf(typical, span * 92 / 100).coerceAtLeast(300L)
        val weights = words.map { it.length + 2 }
        val total = weights.sum()
        var before = 0
        return words.mapIndexed { i, word ->
            val from = startMs + sung * before / total
            before += weights[i]
            val to = if (i == words.lastIndex) startMs + span else startMs + sung * before / total
            LyricWord(word, from, to)
        }
    }

    /** True for the old evenly split guesses still stored in the lyrics cache. */
    private fun isEvenSplit(words: List<LyricWord>): Boolean {
        if (words.size < 3) return false
        val first = words[1].startMs - words[0].startMs
        return words.zipWithNext().all { (a, b) -> abs((b.startMs - a.startMs) - first) <= 1L }
    }

    fun retime(line: LyricLine): LyricLine =
        if (line.words.isEmpty() || isEvenSplit(line.words)) {
            line.copy(words = estimate(line.text, line.startMs, line.endMs))
        } else {
            line
        }
}
