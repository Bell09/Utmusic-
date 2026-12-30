/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Title/artist normalization helpers shared by lyric providers.
 */
package com.usic.player.data.lyrics

import kotlin.math.abs

internal val WHITESPACE_REGEX = Regex("""\s+""")

internal object MusicMatching {
    private val NON_WORD_PATTERN = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    private val BRACKETED_DECORATOR_PATTERN =
        Regex(
            """[\(\[\{]\s*(?:official\s+music\s+video|official\s+video|official\s+lyric\s+video|official\s+audio|official\s+4k\s+video|official\s+hd\s+video|official\s+visualizer|official\s+visualiser|music\s+video|lyric\s+video|lyrics\s+video|full\s+video|clip\s+officiel|video\s+oficial|video\s+clip|videoclip|visualizer|visualiser|sing[- ]?along|singalong|audio\s+only|official|audio|video|mv|m/v|hd|hq|4k|1080p)\s*[\)\]\}]""",
            RegexOption.IGNORE_CASE,
        )
    private val DECORATOR_PATTERN =
        Regex(
            """\b(official\s+music\s+video|official\s+video|official\s+lyric\s+video|official\s+audio|official\s+4k\s+video|official\s+hd\s+video|official\s+visualizer|official\s+visualiser|music\s+video|lyric\s+video|lyrics\s+video|full\s+video|clip\s+officiel|video\s+oficial|video\s+clip|videoclip|visualizer|visualiser|sing[- ]?along|singalong|audio\s+only|official|mv|m/v|hd|hq|4k|1080p)\b""",
            RegexOption.IGNORE_CASE,
        )

    private val DISQUALIFYING_VARIANTS =
        listOf(
            "cover", "remix", "mashup", "medley", "karaoke", "instrumental", "tribute", "parody",
            "reaction", "tutorial", "piano tutorial", "guitar tutorial", "how to play", "lesson",
            "ai cover", "fan made", "fan-made", "fanmade", "slowed", "sped up", "sped-up",
            "speed up", "nightcore", "8d audio", "8d", "gameplay", "walkthrough", "teaser",
            "trailer", "behind the scenes", "synthesia",
        )
    private val DISQUALIFYING_VARIANT_PATTERNS =
        DISQUALIFYING_VARIANTS.map { variant ->
            val word = normalizeTitle(variant)
            Regex("""(?:\b|\s|^)${Regex.escape(word)}(?:\b|\s|$)""", RegexOption.IGNORE_CASE)
        }

    fun normalizeTitle(title: String): String = title.lowercase().replace(NON_WORD_PATTERN, " ").trim()

    fun normalizeName(name: String): String = normalizeTitle(name)

    fun cleanCoreTitle(title: String): String {
        val withoutBracketDecorators = title.replace(BRACKETED_DECORATOR_PATTERN, " ").trim()
        val withoutDecorators = withoutBracketDecorators.replace(DECORATOR_PATTERN, " ").trim()
        val cleaned = withoutDecorators.ifBlank { withoutBracketDecorators.ifBlank { title } }
        return normalizeTitle(cleaned)
    }

    fun isDisqualifiedVariant(
        trackTitle: String,
        candidateTitle: String,
    ): Boolean {
        val normTrack = normalizeTitle(trackTitle)
        val normCandidate = normalizeTitle(candidateTitle)
        for (pattern in DISQUALIFYING_VARIANT_PATTERNS) {
            if (!pattern.containsMatchIn(normTrack) && pattern.containsMatchIn(normCandidate)) return true
        }
        return false
    }

    fun levenshteinDistance(
        s1: String,
        s2: String,
    ): Int {
        if (s1 == s2) return 0
        if (s1.isEmpty()) return s2.length
        if (s2.isEmpty()) return s1.length
        val dp = IntArray(s2.length + 1) { it }
        for (i in 1..s1.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..s2.length) {
                val temp = dp[j]
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dp[s2.length]
    }

    fun levenshteinSimilarity(
        s1: String,
        s2: String,
    ): Double {
        if (s1 == s2) return 1.0
        val maxLen = maxOf(s1.length, s2.length)
        if (maxLen == 0) return 1.0
        return 1.0 - (levenshteinDistance(s1, s2).toDouble() / maxLen)
    }

    fun lyricsArtistsMatch(
        requestedArtist: String,
        resultArtist: String,
    ): Boolean {
        val requested = lyricsArtistNames(requestedArtist)
        val result = lyricsArtistNames(resultArtist)
        if (requested.isEmpty() || result.isEmpty()) return true
        if ((requested + result).any { name -> name.any { it.isLetter() && it.code > LAST_LATIN_LETTER } }) return true
        return requested.any { name -> result.any { levenshteinSimilarity(name, it) >= 0.8 } }
    }

    private fun lyricsArtistNames(artist: String): Set<String> =
        artist
            .split(ARTIST_SEPARATOR)
            .map { normalizeName(it).removePrefix("the ").trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    private val ARTIST_SEPARATOR =
        Regex("""\s*(?:,|&|\+|/|;|\bx\b|\band\b|\bfeat\.?|\bft\.?|\bfeaturing\b|\bwith\b|\bvs\.?)\s*""", RegexOption.IGNORE_CASE)
    private const val LAST_LATIN_LETTER = 0x24F
}

internal fun String.containsJapaneseKanji(): Boolean {
    var index = 0
    while (index < length) {
        val codePoint = Character.codePointAt(this, index)
        if (codePoint in 0x3400..0x4DBF ||
            codePoint in 0x4E00..0x9FFF ||
            codePoint in 0xF900..0xFAFF ||
            codePoint in 0x20000..0x2A6DF ||
            codePoint in 0x2A700..0x2B73F ||
            codePoint in 0x2B740..0x2B81F ||
            codePoint in 0x2B820..0x2CEAF ||
            codePoint in 0x2CEB0..0x2EBEF ||
            codePoint in 0x2F800..0x2FA1F ||
            codePoint in 0x30000..0x3134F
        ) {
            return true
        }
        index += Character.charCount(codePoint)
    }
    return false
}

internal fun lyricsTranslationTargetLanguage(): String = ""

internal fun lyricsTranslationLanguageMatches(
    language: String,
    target: String,
): Boolean =
    language.isNotBlank() && target.isNotBlank() &&
        language.replace('_', '-').substringBefore('-').equals(target.replace('_', '-').substringBefore('-'), ignoreCase = true)
