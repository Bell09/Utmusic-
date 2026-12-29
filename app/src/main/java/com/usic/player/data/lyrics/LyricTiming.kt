package com.usic.player.data.lyrics

import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import kotlin.math.abs

/** Word timing estimates for lyrics that only carry line timestamps. */
internal object LyricTiming {

    /**
     * Words are weighted by estimated syllable count, letter length, and trailing punctuation pauses,
     * packed into the likely sung duration (not stretched across long instrumental gaps).
     */
    fun estimate(text: String, startMs: Long, endMs: Long): List<LyricWord> {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val span = (endMs - startMs).coerceAtLeast(300L)
        val syllables = words.map(::countSyllables)
        val typical = syllables.sum() * 240L + words.size * 70L + punctuationPauseMs(words)
        val sung = minOf(typical, (span * 92L) / 100L).coerceAtLeast(minOf(span, 320L))

        val weights = words.mapIndexed { i, word ->
            val syllWeight = syllables[i] * 10
            val charWeight = word.count { it.isLetterOrDigit() }.coerceIn(1, 12)
            val pauseWeight = when {
                word.endsWith("...") || word.endsWith("…") -> 10
                word.endsWith('.') || word.endsWith('?') || word.endsWith('!') -> 8
                word.endsWith(',') || word.endsWith(';') || word.endsWith(':') || word.endsWith('—') -> 6
                else -> 0
            }
            // Don't add a trailing pause after the final word inside the sung budget.
            (syllWeight + charWeight + if (i == words.lastIndex) 0 else pauseWeight).coerceAtLeast(6)
        }
        val total = weights.sum().coerceAtLeast(1)
        var before = 0
        return words.mapIndexed { i, word ->
            val from = startMs + sung * before / total
            before += weights[i]
            val rawTo = startMs + sung * before / total
            val to = if (i == words.lastIndex) {
                minOf(startMs + span, rawTo + 500L)
            } else {
                rawTo
            }
            LyricWord(word, from, maxOf(from + 60L, to))
        }
    }

    private fun punctuationPauseMs(words: List<String>): Long =
        words.dropLast(1).sumOf { word ->
            when {
                word.endsWith("...") || word.endsWith("…") -> 280L
                word.endsWith('.') || word.endsWith('?') || word.endsWith('!') -> 220L
                word.endsWith(',') || word.endsWith(';') || word.endsWith(':') || word.endsWith('—') -> 160L
                else -> 0L
            }
        }

    /** Lightweight English/Latin vowel-cluster syllable counter for better fallback word pacing. */
    private fun countSyllables(raw: String): Int {
        val clean = raw.lowercase().filter { it.isLetter() }
        if (clean.isEmpty()) return 1
        if (clean.length <= 3) return 1
        val trimmed = if (clean.endsWith('e') && !clean.endsWith("le") && !clean.endsWith("ee") && !clean.endsWith("ie")) {
            clean.dropLast(1)
        } else {
            clean
        }
        val vowels = "aeiouy"
        var count = 0
        var prevVowel = false
        for (ch in trimmed) {
            val isVowel = ch in vowels
            if (isVowel && !prevVowel) count++
            prevVowel = isVowel
        }
        return count.coerceAtLeast(1)
    }

    /** True for the old evenly split guesses still stored in the lyrics cache. */
    private fun isEvenSplit(words: List<LyricWord>): Boolean {
        if (words.size < 3) return false
        val first = words[1].startMs - words[0].startMs
        return words.zipWithNext().all { (a, b) -> abs((b.startMs - a.startMs) - first) <= 1L }
    }

    fun retime(line: LyricLine, forceEstimated: Boolean = false): LyricLine =
        if (forceEstimated || line.words.isEmpty() || isEvenSplit(line.words)) {
            line.copy(words = estimate(line.text, line.startMs, line.endMs))
        } else {
            line
        }
}
