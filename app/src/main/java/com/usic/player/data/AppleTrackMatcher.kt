package com.usic.player.data

import com.usic.player.model.Track
import java.text.Normalizer
import java.util.Locale

data class AppleTrackMatch(
    val track: Track,
    val score: Double,
)

/**
 * Matches Apple Music/iTunes tracks to YouTube Music search results using normalized title,
 * artist, duration, and version-marker (live/remix/cover/etc.) agreement instead of taking the
 * first search result.
 */
object AppleTrackMatcher {
    const val DEFAULT_ACCEPT_THRESHOLD = 0.62
    private const val UNKNOWN_PREVIEW_DURATION_MS = 30_000L

    private val VARIANT_PATTERN = Regex(
        "\\b(live|remix|remixed|cover|karaoke|instrumental|acoustic|sped\\s*up|nightcore|8d|slowed|reverb|mashup|demo|concert|session|extended|edit)\\b",
    )
    private val BRACKET_PATTERN = Regex("\\([^)]*\\)|\\[[^\\]]*\\]|\\{[^}]*\\}")
    private val FEAT_PATTERN = Regex("\\s+(feat\\.?|ft\\.?|featuring)\\s+.*$", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_PATTERN = Regex("[^a-z0-9]+")
    private val PRIMARY_ARTIST_SPLIT = Regex("\\s*(,|&|;|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bx\\b)\\s*", RegexOption.IGNORE_CASE)

    fun queryVariants(title: String, artist: String): List<String> {
        val rawTitle = title.trim()
        val rawArtist = artist.trim()
        val coreTitle = stripTitleDecorations(rawTitle).ifBlank { rawTitle }
        val primaryArtist =
            rawArtist.split(PRIMARY_ARTIST_SPLIT)
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
        val variants = listOf(
            listOf(rawTitle, rawArtist).filter { it.isNotBlank() }.joinToString(" "),
            listOf(coreTitle, rawArtist).filter { it.isNotBlank() }.joinToString(" "),
            listOf(coreTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" "),
            coreTitle,
        )
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (variant in variants) {
            val clean = variant.trim().replace(Regex("\\s+"), " ")
            if (clean.isNotEmpty() && seen.add(clean.lowercase(Locale.ROOT))) result += clean
        }
        return result
    }

    fun selectBest(
        preview: Track,
        candidates: List<Track>,
        threshold: Double = DEFAULT_ACCEPT_THRESHOLD,
    ): AppleTrackMatch? {
        var best: AppleTrackMatch? = null
        for (candidate in candidates) {
            if (candidate.youtubeVideoId.isNullOrBlank()) continue
            val score = scoreCandidate(preview, candidate)
            if (score >= threshold && (best == null || score > best.score)) {
                best = AppleTrackMatch(candidate, score)
            }
        }
        return best
    }

    fun scoreCandidate(preview: Track, candidate: Track): Double {
        val previewTitle = stripTitleDecorations(preview.title)
        val candidateTitle = stripTitleDecorations(candidate.title)
        val titleScore = textSimilarity(previewTitle, candidateTitle)
        if (titleScore < 0.35) return 0.0

        val artistScore = textSimilarity(normalize(preview.artist), normalize(candidate.artist))
        if (artistScore < 0.2) return 0.0

        val previewVariants = variantMarkers(preview.title)
        val candidateVariants = variantMarkers(candidate.title)
        val extraCandidateVariants = candidateVariants - previewVariants
        val missingPreviewVariants = previewVariants - candidateVariants

        val previewDuration = preview.durationMs
        val candidateDuration = candidate.durationMs
        val durationKnown =
            previewDuration > 0L && previewDuration != UNKNOWN_PREVIEW_DURATION_MS &&
                candidateDuration > 0L && candidateDuration != UNKNOWN_PREVIEW_DURATION_MS
        val durationScore =
            if (durationKnown) {
                durationSimilarity(previewDuration, candidateDuration)
            } else {
                0.5
            }

        val base =
            if (durationKnown) {
                titleScore * 0.52 + artistScore * 0.28 + durationScore * 0.20
            } else {
                titleScore * 0.62 + artistScore * 0.38
            }
        val variantPenalty =
            0.45 * extraCandidateVariants.size + 0.45 * missingPreviewVariants.size
        return (base - variantPenalty).coerceIn(0.0, 1.0)
    }

    internal fun durationSimilarity(firstMs: Long, secondMs: Long): Double {
        val diffMs = kotlin.math.abs(firstMs - secondMs)
        return when {
            diffMs <= 2_000L -> 1.0
            diffMs <= 5_000L -> 0.85
            diffMs <= 12_000L -> 0.55
            diffMs <= 25_000L -> 0.25
            else -> 0.0
        }
    }

    internal fun stripTitleDecorations(raw: String): String {
        val withoutBrackets = BRACKET_PATTERN.replace(raw, " ")
        val withoutFeat = FEAT_PATTERN.replace(withoutBrackets, " ")
        return withoutFeat.trim()
    }

    internal fun variantMarkers(raw: String): Set<String> =
        VARIANT_PATTERN.findAll(raw.lowercase(Locale.ROOT))
            .map { it.groupValues[1].replace(Regex("\\s+"), " ") }
            .toSet()

    internal fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val asciiLike = decomposed.replace(Regex("\\p{M}+"), "")
        return NON_ALNUM_PATTERN.replace(asciiLike.lowercase(Locale.ROOT), " ").trim()
    }

    private fun textSimilarity(first: String, second: String): Double {
        val a = normalize(first)
        val b = normalize(second)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a.length >= 2 && b.length >= 2 && (a.contains(b) || b.contains(a))) {
            val shorter = minOf(a.length, b.length).toDouble()
            val longer = maxOf(a.length, b.length).toDouble()
            return 0.80 + 0.12 * (shorter / longer)
        }
        val tokensA = a.split(' ').filter { it.isNotEmpty() }.toSet()
        val tokensB = b.split(' ').filter { it.isNotEmpty() }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val intersection = tokensA.intersect(tokensB).size.toDouble()
        val union = tokensA.union(tokensB).size.toDouble()
        val jaccard = if (union > 0.0) intersection / union else 0.0
        val overlap = intersection / minOf(tokensA.size, tokensB.size).toDouble()
        return 0.55 * jaccard + 0.45 * overlap
    }
}
