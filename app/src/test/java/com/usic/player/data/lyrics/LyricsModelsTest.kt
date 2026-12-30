package com.usic.player.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsModelsTest {
    private fun line(
        startMs: Long?,
        text: String,
        words: List<ParsedWord> = emptyList(),
        isBackground: Boolean = false,
        backgroundText: String? = null,
    ) = ParsedLine(startMs = startMs, text = text, words = words, isBackground = isBackground, backgroundText = backgroundText)

    private fun word(text: String, startMs: Long, endMs: Long, space: Boolean = true) =
        ParsedWord(text = text, startMs = startMs, endMs = endMs, hasTrailingSpace = space)

    @Test
    fun timingKindClassifiesUnsyncedLineSyncedAndWordSynced() {
        assertEquals(LyricsTimingKind.UNSYNCED, ParsedDocument(listOf(line(null, "a"), line(null, "b"))).timingKind())
        assertEquals(LyricsTimingKind.UNSYNCED, ParsedDocument(listOf(line(0L, "a"), line(0L, "b"))).timingKind())
        assertEquals(LyricsTimingKind.UNSYNCED, ParsedDocument(listOf(line(0L, "only"), line(0L, "two"))).timingKind())
        assertEquals(LyricsTimingKind.LINE_SYNCED, ParsedDocument(listOf(line(1_000L, "only"))).timingKind())
        assertEquals(
            LyricsTimingKind.LINE_SYNCED,
            ParsedDocument(listOf(line(1_000L, "a"), line(2_000L, "b"))).timingKind(),
        )
        assertEquals(
            LyricsTimingKind.WORD_SYNCED,
            ParsedDocument(listOf(line(1_000L, "a", listOf(word("a", 1_000L, 1_500L))))).timingKind(),
        )
        // Background-only line timing does not create word sync.
        assertEquals(
            LyricsTimingKind.LINE_SYNCED,
            ParsedDocument(
                listOf(
                    line(
                        1_000L,
                        "Lead",
                        listOf(
                            ParsedWord("Lead", 1_000L, 2_000L, isBackground = true, isLineTimed = true),
                        ),
                        backgroundText = "Echo",
                    ),
                ),
            ).timingKind(),
        )
    }

    @Test
    fun selectionPrefersWordSyncedAcrossProvidersThenEarlierProviderForEqualTiming() {
        var bestTiming: LyricsTimingKind? = null
        var bestIndex = Int.MAX_VALUE
        fun accept(timing: LyricsTimingKind, index: Int): Boolean {
            if (bestTiming == LyricsTimingKind.WORD_SYNCED) return false // early stop
            if (!isBetterLyricsCandidate(timing, index, bestTiming, bestIndex)) return false
            bestTiming = timing
            bestIndex = index
            return true
        }

        // Provider 0 returns line synced; provider 2 returns word synced -> word synced wins.
        assertTrue(accept(LyricsTimingKind.LINE_SYNCED, 0))
        assertTrue(accept(LyricsTimingKind.LINE_SYNCED, 1).not())
        assertTrue(accept(LyricsTimingKind.WORD_SYNCED, 2))
        assertFalse(accept(LyricsTimingKind.LINE_SYNCED, 3))
        assertEquals(LyricsTimingKind.WORD_SYNCED, bestTiming)
        assertEquals(2, bestIndex)
    }

    @Test
    fun selectionKeepsEarlierSyncedOverLaterSyncedAndSyncedOverUnsynced() {
        var bestTiming: LyricsTimingKind? = null
        var bestIndex = Int.MAX_VALUE
        fun consider(timing: LyricsTimingKind, index: Int): Boolean {
            if (isBetterLyricsCandidate(timing, index, bestTiming, bestIndex)) {
                bestTiming = timing
                bestIndex = index
                return true
            }
            return false
        }

        assertTrue(consider(LyricsTimingKind.UNSYNCED, 0))
        assertTrue(consider(LyricsTimingKind.LINE_SYNCED, 1))
        assertFalse(consider(LyricsTimingKind.LINE_SYNCED, 2))
        assertFalse(consider(LyricsTimingKind.UNSYNCED, 3))
        // A later word-synced result still outranks an earlier line-synced one.
        assertTrue(consider(LyricsTimingKind.WORD_SYNCED, 4))
        assertEquals(LyricsTimingKind.WORD_SYNCED, bestTiming)
        assertEquals(4, bestIndex)
    }

    @Test
    fun usableProviderLyricsRejectsPlaceholdersAndEmptyDocuments() {
        assertTrue(usableProviderLyrics(ParsedDocument(listOf(line(1_000L, "Real lyric line")))))
        assertFalse(usableProviderLyrics(ParsedDocument(emptyList())))
        assertFalse(usableProviderLyrics(ParsedDocument(listOf(line(null, "  ")))))
        assertFalse(usableProviderLyrics(ParsedDocument(listOf(line(null, "Test line 1"), line(null, "Placeholder lyrics")))))
        assertTrue(usableProviderLyrics(ParsedDocument(listOf(line(null, "Test line 1"), line(null, "Actual lyric")))))
    }

    @Test
    fun providerLabelUsesLyprioSubproviderAndAppendsCredit() {
        assertEquals(
            "Lyprio/KUGOU",
            ParsedDocument(provider = "Lyprio", subprovider = "KUGOU").providerLabel(),
        )
        assertEquals(
            "Lyprio/KUGOU · alice, bob",
            ParsedDocument(provider = "Lyprio", subprovider = "KUGOU", curator = "alice, bob").providerLabel(),
        )
        assertEquals("LRCLIB", ParsedDocument(provider = "LRCLIB").providerLabel())
        assertEquals("lrc.red · credit", ParsedDocument(provider = "lrc.red", curator = "credit").providerLabel())
    }

    @Test
    fun removeMatchingIntroHeaderOnlyRemovesFirstNonBlankHeaderWithRemainingLines() {
        val doc =
            ParsedDocument(
                lines = listOf(
                    line(null, ""),
                    line(null, "Song - Artist"),
                    line(1_000L, "First lyric"),
                    line(2_000L, "Second lyric"),
                ),
            )
        val removed = removeMatchingIntroHeader(doc, "Song", "Artist")
        assertEquals(listOf("", "First lyric", "Second lyric"), removed.lines.map { it.text })
        assertEquals(doc, removeMatchingIntroHeader(doc, "Other Song", "Artist"))

        val onlyHeader = ParsedDocument(listOf(line(null, "Artist - Song")))
        assertEquals(onlyHeader, removeMatchingIntroHeader(onlyHeader, "Song", "Artist"))

        val timedHeader =
            ParsedDocument(
                listOf(
                    line(0L, "Song - Artist", listOf(word("Song", 0L, 500L))),
                    line(1_000L, "First lyric"),
                ),
            )
        assertEquals(timedHeader, removeMatchingIntroHeader(timedHeader, "Song", "Artist"))
    }

    @Test
    fun wordSyncedConversionKeepsSyllablesAndStripsTrailingSpaces() {
        val document =
            ParsedDocument(
                lines =
                    listOf(
                        line(
                            1_000L,
                            "Good morning Echo",
                            words =
                                listOf(
                                    word("Good ", 1_000L, 1_200L).copy(text = "Good "),
                                    word("morn", 1_200L, 1_400L, space = false),
                                    word("ing ", 1_400L, 1_600L),
                                    word("Echo", 1_600L, 1_900L, space = false),
                                    ParsedWord("Echo", 1_500L, 1_800L, isBackground = true),
                                ),
                            backgroundText = "Echo",
                        ),
                    ),
                provider = "Lyprio",
                subprovider = "KUGOU",
            )

        assertEquals(LyricsTimingKind.WORD_SYNCED, document.timingKind())
        val converted = document.toLyricLines(180_000L)
        assertTrue(converted.wordSynced)
        val lyricLine = converted.lines.single()
        assertEquals("Good morning Echo", lyricLine.text)
        assertEquals(1_000L, lyricLine.startMs)
        assertEquals(1_900L, lyricLine.endMs)

        val words = lyricLine.words
        assertEquals(listOf("Good", "morning", "Echo"), words.map { it.text })
        assertTrue(words.none { it.text.endsWith(' ') || it.text.endsWith('\t') })
        assertEquals(1_000L to 1_200L, words[0].startMs to words[0].endMs)
        assertEquals(1_200L to 1_600L, words[1].startMs to words[1].endMs)
        assertEquals(listOf("morn", "ing"), words[1].syllables.map { it.text })
        assertEquals(1_600L to 1_900L, words[2].startMs to words[2].endMs)
        assertTrue(words[2].syllables.isEmpty())
    }

    @Test
    fun wordSyncedConversionGroupsUnspacedChunksIntoOneWordWithSyllables() {
        val document =
            ParsedDocument(
                lines =
                    listOf(
                        line(
                            10_000L,
                            "你好世界",
                            words =
                                listOf(
                                    word("你", 10_000L, 10_200L, space = false),
                                    word("好", 10_200L, 10_400L, space = false),
                                    word("世", 10_400L, 10_600L, space = false),
                                    word("界", 10_600L, 10_800L, space = false),
                                ),
                        ),
                    ),
            )
        val converted = document.toLyricLines(180_000L)
        val words = converted.lines.single().words
        assertEquals(1, words.size)
        assertEquals("你好世界", words[0].text)
        assertEquals(listOf("你", "好", "世", "界"), words[0].syllables.map { it.text })
        assertEquals(10_000L, words[0].startMs)
        assertEquals(10_800L, words[0].endMs)
    }

    @Test
    fun lineSyncedConversionEstimatesWordsWithoutMarkingCacheWordSynced() {
        val document =
            ParsedDocument(
                lines = listOf(line(1_000L, "Hello world"), line(3_000L, "Next line")),
                provider = "LrcLib",
            )
        val converted = document.toLyricLines(5_000L)
        assertFalse(converted.wordSynced)
        assertEquals(2, converted.lines.size)
        val first = converted.lines.first()
        assertEquals("Hello world", first.text)
        assertEquals(listOf("Hello", "world"), first.words.map { it.text })
        assertTrue(first.words.all { it.endMs > it.startMs })
    }

    @Test
    fun unsyncedConversionSpreadsLinesAcrossDuration() {
        val document = ParsedDocument(lines = listOf(line(null, "One"), line(null, "Two")))
        val converted = document.toLyricLines(20_000L)
        assertFalse(converted.wordSynced)
        assertEquals(2, converted.lines.size)
        assertEquals(0L, converted.lines[0].startMs)
        assertEquals(10_000L, converted.lines[1].startMs)
        assertEquals(20_000L, converted.lines[1].endMs)
    }
}
