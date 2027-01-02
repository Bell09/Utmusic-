package com.usic.player.nativebridge

import com.usic.player.audio.CrossfadeMath
import com.usic.player.model.CrossfadeCurve

/**
 * Runtime parameters mirroring `rust_core/src/dsp.rs::DspParams`.
 */
data class DspParamsNative(
    val eqEnabled: Boolean = false,
    val eqBandsDb: List<Float> = List(7) { 0f },
    val reverbMix: Float = 0f,
    val muffleAmount: Float = 0f,
    val spatialPanDepth: Float = 0f,
    val balance: Float = 0f
)

data class CrossfadeGainsNative(
    val outgoing: Float,
    val incoming: Float
)

data class ParsedLyricLineNative(
    val timeMs: Long,
    val endTimeMs: Long,
    val text: String
)

data class ParsedLyricsResultNative(
    val offsetMs: Long,
    val lines: List<ParsedLyricLineNative>
)

data class SearchEntryNative(
    val id: String,
    val title: String,
    val artist: String,
    val album: String
)

data class SearchMatchNative(
    val id: String,
    val score: Float
)

/**
 * Safe bridge to the sibling `rust_core` (`libusic_core.so`) UniFFI crate.
 *
 * When `libusic_core.so` is compiled locally via `./rust_core/build-android.sh` (using
 * `cargo-ndk` + `uniffi-bindgen` with 16 KB page-size alignment), [isNativeLoaded] becomes
 * `true` and the generated `com.usic.player.rust` UniFFI bindings can be uncommented and
 * wired directly into the methods below (along with the JNA runtime dependency in
 * `app/build.gradle.kts`).
 *
 * When built in environments without Rust/NDK installed, this bridge cleanly falls back to
 * equivalent pure-Kotlin implementations so the app compiles and runs without errors.
 */
object RustCoreBridge {
    private const val LIB_NAME = "usic_core"

    val isNativeLoaded: Boolean by lazy {
        try {
            System.loadLibrary(LIB_NAME)
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    val backendLabel: String
        get() = if (isNativeLoaded) "Rust (lib$LIB_NAME.so)" else "Kotlin fallback"

    /**
     * Stateful DSP session interface mirroring `rust_core/src/dsp.rs::DspEngine`.
     * Returns `null` when running on the Kotlin fallback so [SpectrumAudioProcessor]
     * keeps using its zero-allocation Goertzel path without extra byte-array copies.
     */
    interface DspSession {
        fun reconfigure(sampleRateHz: Int, channels: Int)
        fun updateParams(params: DspParamsNative)
        fun processPcm16Le(pcmBytes: ByteArray): ByteArray
        fun spectrumSnapshot(): FloatArray
        fun reset()
    }

    fun createDspSession(sampleRateHz: Int, channels: Int): DspSession? {
        if (!isNativeLoaded) return null
        // After running ./rust_core/build-android.sh and enabling JNA:
        // val engine = com.usic.player.rust.DspEngine(
        //     sampleRateHz.toUInt(),
        //     channels.coerceAtLeast(1).toUShort()
        // )
        // return object : DspSession {
        //     override fun reconfigure(sampleRateHz: Int, channels: Int) {
        //         engine.reconfigure(sampleRateHz.toUInt(), channels.coerceAtLeast(1).toUShort())
        //     }
        //     override fun updateParams(params: DspParamsNative) {
        //         engine.updateParams(
        //             com.usic.player.rust.DspParams(
        //                 eqEnabled = params.eqEnabled,
        //                 eqBandsDb = params.eqBandsDb,
        //                 reverbMix = params.reverbMix,
        //                 muffleAmount = params.muffleAmount,
        //                 spatialPanDepth = params.spatialPanDepth,
        //                 balance = params.balance,
        //             )
        //         )
        //     }
        //     override fun processPcm16Le(pcmBytes: ByteArray): ByteArray =
        //         engine.processPcm16Le(pcmBytes)
        //     override fun spectrumSnapshot(): FloatArray =
        //         engine.spectrumSnapshot().toFloatArray()
        //     override fun reset() = engine.reset()
        // }
        return null
    }

    /**
     * Computes `(outgoing, incoming)` crossfade gains for normalized [progress] in `0f..1f`.
     */
    fun computeCrossfadeGains(progress: Float, curve: CrossfadeCurve): CrossfadeGainsNative {
        // After running ./rust_core/build-android.sh and enabling JNA:
        // if (isNativeLoaded) {
        //     val nativeCurve = when (curve) {
        //         CrossfadeCurve.EQUAL_POWER -> com.usic.player.rust.CrossfadeCurveNative.EQUAL_POWER
        //         CrossfadeCurve.SMOOTH -> com.usic.player.rust.CrossfadeCurveNative.SMOOTH
        //         CrossfadeCurve.LINEAR -> com.usic.player.rust.CrossfadeCurveNative.LINEAR
        //     }
        //     val res = com.usic.player.rust.computeCrossfadeGains(progress, nativeCurve)
        //     return CrossfadeGainsNative(res.outgoing, res.incoming)
        // }
        val (outgoing, incoming) = CrossfadeMath.computeGains(progress, curve)
        return CrossfadeGainsNative(outgoing = outgoing, incoming = incoming)
    }

    /**
     * Parses LRC lyrics supporting `[offset:]`, multi-timestamp lines, sorting, and
     * non-overlapping [ParsedLyricLineNative.endTimeMs] bounds (matching `rust_core/src/lyrics.rs`).
     */
    fun parseLrcLyrics(rawLrc: String): ParsedLyricsResultNative {
        var offsetMs = 0L
        val parsed = mutableListOf<ParsedLyricLineNative>()

        for (rawLine in rawLrc.lineSequence()) {
            var cursor = rawLine.trim()
            if (cursor.isEmpty()) continue

            val timestamps = mutableListOf<Long>()
            while (cursor.startsWith('[')) {
                val closeIdx = cursor.indexOf(']')
                if (closeIdx <= 0) break
                val tag = cursor.substring(1, closeIdx)
                if (tag.startsWith("offset:")) {
                    tag.removePrefix("offset:").trim().toLongOrNull()?.let { offsetMs = it }
                } else {
                    parseTimestampMs(tag)?.let { timestamps.add(it) }
                }
                cursor = cursor.substring(closeIdx + 1).trimStart()
            }

            val text = cursor.trim()
            if (timestamps.isEmpty() || text.isEmpty()) continue
            for (ts in timestamps) {
                parsed.add(ParsedLyricLineNative(timeMs = ts, endTimeMs = ts, text = text))
            }
        }

        val shifted = if (offsetMs != 0L) {
            parsed.map { line ->
                val adjusted = (line.timeMs - offsetMs).coerceAtLeast(0L)
                line.copy(timeMs = adjusted, endTimeMs = adjusted)
            }
        } else {
            parsed
        }

        val sorted = shifted.sortedBy { it.timeMs }.toMutableList()
        for (i in sorted.indices) {
            val current = sorted[i]
            val nextStart = sorted.getOrNull(i + 1)?.timeMs
            val endMs = if (nextStart != null && nextStart > current.timeMs) {
                nextStart
            } else {
                current.timeMs + 3_500L
            }
            sorted[i] = current.copy(endTimeMs = endMs)
        }

        return ParsedLyricsResultNative(offsetMs = offsetMs, lines = sorted)
    }

    /**
     * Ranks tracks with tokenized fuzzy matching across title, artist, and album
     * (matching `rust_core/src/search.rs`).
     */
    fun rankTracksFuzzy(
        query: String,
        entries: List<SearchEntryNative>,
        limit: Int = 25
    ): List<SearchMatchNative> {
        val q = query.trim().lowercase()
        if (q.isEmpty() || entries.isEmpty() || limit <= 0) return emptyList()

        val tokens = q.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val ranked = mutableListOf<SearchMatchNative>()
        for (entry in entries) {
            val titleL = entry.title.lowercase()
            val artistL = entry.artist.lowercase()
            val albumL = entry.album.lowercase()

            var total = 0f
            var allMatched = true
            for (token in tokens) {
                val best = maxOf(
                    fuzzySubsequenceScore(token, titleL) * 1.35f,
                    fuzzySubsequenceScore(token, artistL) * 1.15f,
                    fuzzySubsequenceScore(token, albumL) * 0.85f
                )
                if (best <= 0f) {
                    allMatched = false
                    break
                }
                total += best
            }

            if (allMatched && total > 0f) {
                ranked.add(SearchMatchNative(id = entry.id, score = total / tokens.size.toFloat()))
            }
        }

        ranked.sortByDescending { it.score }
        return if (ranked.size > limit) ranked.subList(0, limit) else ranked
    }

    private fun parseTimestampMs(tag: String): Long? {
        val inner = tag.trim()
        val colonIdx = inner.indexOf(':')
        if (colonIdx <= 0) return null
        val mins = inner.substring(0, colonIdx).trim().toLongOrNull() ?: return null
        val rest = inner.substring(colonIdx + 1)
        val dotIdx = rest.indexOf('.')
        val secStr = if (dotIdx >= 0) rest.substring(0, dotIdx) else rest
        val fracStr = if (dotIdx >= 0) rest.substring(dotIdx + 1) else "0"
        val secs = secStr.trim().toLongOrNull() ?: return null
        val fracDigits = fracStr.takeWhile { it.isDigit() }
        val fracMs = when (fracDigits.length) {
            0 -> 0L
            1 -> (fracDigits.toLongOrNull() ?: return null) * 100L
            2 -> (fracDigits.toLongOrNull() ?: return null) * 10L
            else -> fracDigits.substring(0, 3).toLongOrNull() ?: return null
        }
        return mins * 60_000L + secs * 1_000L + fracMs
    }

    private fun fuzzySubsequenceScore(query: String, candidate: String): Float {
        if (query.isEmpty() || candidate.isEmpty()) return 0f
        if (candidate == query) return 100f
        if (candidate.startsWith(query)) {
            return 85f + (query.length.toFloat() / candidate.length.toFloat()) * 10f
        }
        val pos = candidate.indexOf(query)
        if (pos >= 0) {
            val boundaryBonus = if (pos == 0 || !candidate[pos - 1].isLetterOrDigit()) 12f else 0f
            return 62f + boundaryBonus - (pos * 0.25f).coerceAtMost(15f)
        }

        var qi = 0
        var streak = 0
        var score = 0f
        for (ch in candidate) {
            if (qi < query.length && ch == query[qi]) {
                qi++
                streak++
                score += 4f + streak * 2f
            } else {
                streak = 0
            }
        }
        return if (qi == query.length) {
            ((score / query.length.toFloat()) * 4.5f).coerceAtMost(58f)
        } else {
            0f
        }
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
}
