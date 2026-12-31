package com.usic.player.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LyricsParserTest {
    @Test
    fun sparseLimusicRomanizationKeepsLongLyricsReadable() {
        val lines = (1..2499).joinToString(",") { """{"time_ms":${it * 1000},"text":"Line"}""" }
        val response =
            """
            {"video_id":"J42CQsVbEGU","lines":[
                $lines,{"time_ms":2500000,"text":"朝","romanized":"asa"}
            ]}
            """.trimIndent()
        val mlx = requireNotNull(limusicToMlx(response, "J42CQsVbEGU", "Song", "Artist", false))
        val parsed = MlxParser.parse(mlx).lines
        assertEquals(2500, parsed.size)
        assertEquals("asa", parsed.last().romanizedText)
    }

    @Test
    fun limusicKeepsSyllableTimingAndSeparatesBackingVocalsForTheExactVideo() {
        val response =
            """
            {
              "video_id":"J42CQsVbEGU","revision":2,"origin":"community","authors":["alex","sam"],
              "singers":{"v2":"Guest"},
              "lines":[
                {"time_ms":16977,"end_time_ms":18821,"agent":"v2","text":"Good morning Echo","words":[
                  {"text":"Good ","start_ms":16977,"end_ms":17194},
                  {"text":"morn","start_ms":17327,"end_ms":17577},
                  {"text":"ing","start_ms":17577,"end_ms":18821},
                  {"text":"Echo","start_ms":17113,"end_ms":17930,"bg":true}
                ]},
                {"time_ms":19600,"agent":"v2","text":"Next line"},
                {"time_ms":19600,"agent":"v1","text":"朝","romanized":"asa"},
                {"time_ms":101484,"end_time_ms":103997,"agent":"v1","text":"난 사탕을 Baby (Baby)","words":[
                  {"text":"난 ","start_ms":101484,"end_ms":101673},
                  {"text":"사탕을 ","start_ms":101673,"end_ms":102280},
                  {"text":"Baby ","start_ms":102847,"end_ms":103609},
                  {"text":"(Baby)","start_ms":103414,"end_ms":103997,"bg":true}
                ],"romanized":"nan sa tang eul Baby (Baby)","romanized_words":[
                  {"text":"nan ","start_ms":101484,"end_ms":101673},
                  {"text":"sa tang eul ","start_ms":101673,"end_ms":102280},
                  {"text":"Baby ","start_ms":102847,"end_ms":103609},
                  {"text":"(Baby)","start_ms":103414,"end_ms":103997,"bg":true}
                ]}
              ]
            }
            """.trimIndent()
        assertNull(limusicToMlx(response, "otherVideo1", "Song", "Artist", true))
        val mlx = requireNotNull(limusicToMlx(response, "J42CQsVbEGU", "Song", "Artist", true))
        val document = MlxParser.parse(mlx)
        assertTrue(document.meta.ignoreRetiming)
        assertEquals("alex, sam", document.meta.lyricsCurator)
        assertEquals("Guest", document.agents["v2"]?.name)
        val first = document.lines.first()
        assertEquals("v2", first.agent)
        assertEquals("Good morning", first.text)
        assertEquals("Echo", first.backgroundText)
        val words = requireNotNull(first.words)
        assertEquals(17.194, words.first().endTime, 0.0)
        assertEquals(17.327, words[1].startTime, 0.0)
        assertTrue(words.last().isBackground)
        assertEquals(19_600L, document.lines[2].time)
        assertEquals("v1", document.lines[2].agent)
        assertEquals(listOf(null, null, "asa", "nan sa tang eul Baby"), document.lines.map { it.romanizedText })
        val romanWords = requireNotNull(document.lines.last().romanizedWords)
        assertEquals(listOf("nan", "sa tang eul", "Baby", "(Baby)"), romanWords.map { it.text.trim() })
        assertEquals(101.673, romanWords[1].startTime, 0.0)
        assertEquals(102.28, romanWords[1].endTime, 0.0)
        assertTrue(romanWords.last().isBackground)
    }

    @Test
    fun rejectsKugouChineseTranslationInRomanizationWithoutChangingOtherFields() {
        for (translation in listOf("你好", "Hello 世界", "\uD840\uDC00", "\uFA11")) {
            val mlx =
                """
                {
                  "version":2,"provider":"LYPRIO","subprovider":"KUGOU","sourceFormat":"krc",
                  "song":{"title":"Song"},"agents":{"v1":{"type":"person"}},
                  "lines":[{
                    "startMs":1000,"endMs":2000,"text":"Hello","agent":"v1",
                    "words":[{"text":"Hello","startMs":1000,"endMs":2000}],
                    "backgroundText":"Echo","translatedText":"Bonjour",
                    "romanizedText":"$translation",
                    "romanizedWords":[{"text":"$translation","startMs":1000,"endMs":2000}]
                  }]
                }
                """.trimIndent()
            val unvalidated = requireNotNull(MlxJsonParser.parse(mlx))
            val expected = unvalidated.copy(lines = unvalidated.lines.map { it.copy(romanizedText = null, romanizedWords = null) })
            assertEquals(expected, MlxParser.parse(mlx))
        }
    }

    @Test
    fun rejectsMalformedRomanizedWordsEvenWithoutMalformedLineText() {
        for (romanizedText in listOf("null", "\"Hello\"")) {
            val mlx =
                """
                {"version":2,"provider":"lyprio","subprovider":"kugou","lines":[{
                  "text":"Hello","romanizedText":$romanizedText,
                  "romanizedWords":[{"text":"你好","startMs":1000,"endMs":2000}]
                }]}
                """.trimIndent()
            val entry = MlxParser.parse(mlx).lines.single()
            assertNull(entry.romanizedText)
            assertNull(entry.romanizedWords)
        }
    }

    @Test
    fun preservesCorrectedKugouRomanizationAndOtherProviders() {
        val corrected =
            """
            {"version":2,"provider":"LYPRIO","subprovider":"KUGOU","lines":[
              {"text":"你好","romanizedText":"nǐ hǎo","translatedText":"Hello",
               "romanizedWords":[{"text":"nǐ hǎo","startMs":1000,"endMs":2000}]},
              {"text":"こんにちは","romanizedText":"konnichiwa","translatedText":"你好"},
              {"text":"Hello","translatedText":"你好"}
            ]}
            """.trimIndent()
        assertEquals(MlxJsonParser.parse(corrected), MlxParser.parse(corrected))
        for (metadata in listOf("\"provider\":\"OTHER\",\"subprovider\":\"KUGOU\",", "\"provider\":\"LYPRIO\",", "")) {
            val mlx = """{"version":2,$metadata"lines":[{"text":"Hello","romanizedText":"你好"}]}"""
            assertEquals(MlxJsonParser.parse(mlx), MlxParser.parse(mlx))
        }
    }

    @Test
    fun validatesLegacyKugouMlxRomanization() {
        val mlx =
            """
            [meta]
            provider=LYPRIO
            subprovider=KUGOU
            source_format=krc
            [lyrics]
            [00:01.000~00:02.000]<00:01.000>Hello<00:02.000>
            [00:02.000]こんにちは
            [romanLyrics]
            [00:01.000~00:02.000]<00:01.000>你好<00:02.000>
            [00:02.000]konnichiwa
            [translatedLyrics]
            [00:01.000]Bonjour
            [00:02.000]你好
            """.trimIndent()
        val document = MlxParser.parse(mlx)
        val original = MlxParser.parse(mlx.replace("provider=LYPRIO", "provider=OTHER"))
        assertEquals(original.lines[0].copy(romanizedText = null, romanizedWords = null), document.lines[0])
        assertEquals(original.lines[1], document.lines[1])
    }

    @Test
    fun jsonStructuralBudgetsRejectExcessLinesWordsAndLineText() {
        fun document(lines: String) = """{"version":2,"lines":[$lines]}"""
        val line = """{"text":"line"}"""
        assertEquals(5000, MlxParser.parse(document(List(5000) { line }.joinToString(","))).lines.size)
        assertTrue(MlxParser.parse(document(List(5001) { line }.joinToString(","))).lines.isEmpty())
        val word = """{"text":"x","startMs":0,"endMs":1}"""
        val words = List(10000) { word }.joinToString(",")
        for (field in listOf("words", "backgroundWords", "romanizedWords")) {
            val wordLine = """{"$field":[$words]}"""
            assertEquals(2, MlxParser.parse(document("$wordLine,$wordLine")).lines.size)
            val extraWord = """{"$field":[$word]}"""
            assertTrue(MlxParser.parse(document("$wordLine,$wordLine,$extraWord")).lines.isEmpty())
        }
        val mixedWords = List(7000) { word }.joinToString(",")
        val mixedLines = listOf("words", "backgroundWords", "romanizedWords").joinToString(",") { """{"$it":[$mixedWords]}""" }
        assertTrue(MlxParser.parse(document(mixedLines)).lines.isEmpty())
        val backgroundFallback = """{"backgroundText":"background","words":[$words]}"""
        assertTrue(MlxParser.parse(document("$backgroundFallback,$backgroundFallback")).lines.isEmpty())
        for (field in listOf("text", "backgroundText", "romanizedText", "translatedText")) {
            assertEquals(1, MlxParser.parse(document("""{"$field":"${"x".repeat(16384)}"}""")).lines.size)
            assertTrue(MlxParser.parse(document("""{"$field":"${"x".repeat(16385)}"}""")).lines.isEmpty())
        }
        val combined = """{"text":"${"x".repeat(10000)}","backgroundText":"${"x".repeat(10000)}"}"""
        assertTrue(MlxParser.parse(document(combined)).lines.isEmpty())
    }

    @Test
    fun duplicateTimestampsMatchAuxiliaryLinesByOccurrence() {
        val document =
            MlxParser.parse(
                """
                [meta]
                [lyrics]
                [00:01.000]First
                [00:01.000]Second
                [romanlyrics]
                [00:01.000]Roman first
                [00:01.000]Roman second
                [translatedlyrics]
                [00:01.000]Translation first
                [00:01.000]Translation second
                """.trimIndent(),
            )
        assertEquals(listOf("Roman first", "Roman second"), document.lines.map { it.romanizedText })
        assertEquals(listOf("Translation first", "Translation second"), document.lines.map { it.translatedText })
    }

    @Test
    fun jsonDocumentLimitMatchesDownloadLimit() {
        val mlx = """{"version":2,"lines":[{"startMs":1000,"endMs":2000,"text":"Line"}]}""".padEnd(8 * 1024 * 1024)

        assertTrue(MlxParser.isMlxFormat(mlx))
        assertEquals(
            "Line",
            MlxParser
                .parse(mlx)
                .lines
                .single()
                .text,
        )
        assertFalse(MlxParser.isMlxFormat(mlx + " "))
        assertTrue(MlxParser.parse(mlx + " ").lines.isEmpty())
    }

    @Test
    fun parsesTextDocumentsAboveOldLimit() {
        val mlx = "[meta]\n[lyrics]\n" + ("[00:01.000]" + "x".repeat(1_000) + "\n").repeat(600)

        assertTrue(mlx.length > 512 * 1024)
        assertTrue(MlxParser.isMlxFormat(mlx))
        assertEquals(600, MlxParser.parse(mlx).lines.size)
    }

    @Test
    fun formatValidationRejectsDocumentsWithoutUsableParsedLyrics() {
        val documents =
            listOf(
                """{"version":2,"lines":[{}]}""",
                """{"version":1,"lines":[{"text":"Line"}]}""",
                "[meta]\n[lyrics]\n",
                "[meta]\n[lyrics]\n" + "x".repeat(16 * 1024 + 1),
            )

        for (mlx in documents) {
            assertFalse(mlx, MlxParser.isMlxFormat(mlx))
        }
    }

    @Test
    fun derivesVisibleTextFromBackgroundContentWhenForegroundIsAbsent() {
        val lines =
            """
            [
              {"background":true,"backgroundText":"Echo"},
              {"background":true,"backgroundWords":[{"text":"Echo ","startMs":1000,"endMs":1500},{"text":"again","startMs":1500,"endMs":2000}]},
              {"text":"Lead","backgroundText":"Echo"},
              {"words":[{"text":"Lead","startMs":1000,"endMs":2000}],"backgroundText":"Echo"},
              {"backgroundText":"Unmarked echo"}
            ]
            """.trimIndent()
        val mlx = """{"version":2,"lines":$lines}"""

        assertTrue(MlxParser.isMlxFormat(mlx))
        assertEquals(listOf("Echo", "Echo again", "Lead", "Lead", "Unmarked echo"), MlxParser.parse(mlx).lines.map { it.text })
        assertTrue(
            MlxParser
                .parse(mlx)
                .lines
                .last()
                .isBackground,
        )
    }

    @Test
    fun untimedBackgroundTextDoesNotCountAsWordTiming() {
        for (foreground in listOf("", "Lead")) {
            val mlx =
                """{"version":2,"lines":[{"startMs":1000,"endMs":2000,"text":"$foreground","backgroundText":"Echo"}]}"""
            val parsed = MlxParser.parse(mlx).lines
            val backgroundWord =
                parsed
                    .single()
                    .words
                    .orEmpty()
                    .single()

            assertEquals("Echo", backgroundWord.text)
            assertEquals(1.0, backgroundWord.startTime, 0.0)
            assertEquals(2.0, backgroundWord.endTime, 0.0)
            assertTrue(backgroundWord.isBackground)
            assertTrue(backgroundWord.isLineTimed)
            assertEquals(LyricsTimingKind.LINE_SYNCED, MlxParser.parse(mlx).toParsedDocument().timingKind())
        }

        val timedBackground =
            """{"version":2,"lines":[{"startMs":1000,"endMs":2000,"backgroundWords":[{"text":"Echo","startMs":1000,"endMs":2000}]}]}"""
        assertEquals(LyricsTimingKind.WORD_SYNCED, MlxParser.parse(timedBackground).toParsedDocument().timingKind())
    }

    @Test
    fun backgroundRowsKeepPrimaryAndNestedWordGroupsSeparate() {
        val document =
            MlxParser.parse(
                """
                [meta]
                [lyrics]
                [00:01.000~00:02.000]{bg}<00:01.000>你好<00:02.000> [bg:<00:01.000>Oh<00:02.000>]
                [romanlyrics]
                [00:01.000~00:02.000]<00:01.000>ni hao<00:02.000>
                """.trimIndent(),
            )
        val entry = document.lines.single()
        assertTrue(entry.isBackground)
        assertEquals(listOf(false, true), entry.words.orEmpty().map { it.isBackground })
        assertEquals(
            "Oh",
            entry.words
                .orEmpty()
                .last()
                .text,
        )
        assertTrue(entry.romanizedWords.orEmpty().none { it.isBackground })
    }

    // ---------- Enhanced LRC prefix handling ----------

    @Test
    fun lineTimestampStartsTextBeforeTheFirstWordMarker() {
        val line = MlxParser.parse("[00:01.00]First <00:01.50>word<00:02.00>").lines.single()
        val words = assertNonNull(line.words)

        assertEquals("First word", line.text)
        assertEquals(listOf("First", "word"), words.map { it.text })
        assertEquals(listOf(true, false), words.map { it.hasTrailingSpace })
        assertEquals(listOf(1.0, 1.5), words.map { it.startTime })
        assertEquals(listOf(1.5, 2.0), words.map { it.endTime })
    }

    @Test
    fun aPrefixWithoutALineTimestampDoesNotMoveTheLineEarlier() {
        val line = MlxParser.parse("First <00:01.50>word<00:02.00>").lines.single()
        val words = assertNonNull(line.words)

        assertEquals(1500L, line.time)
        assertEquals("First word", line.text)
        assertEquals(listOf(1.5, 1.5), words.map { it.startTime })
        assertEquals(listOf(1.5, 2.0), words.map { it.endTime })
    }

    @Test
    fun inlineBackgroundKeepsItsOwnLeadingText() {
        val line =
            MlxParser
                .parse("[00:01.00]<00:01.00>Lead<00:02.00> [bg:Echo <00:01.50>now<00:02.00>]")
                .lines
                .single()
        val words = assertNonNull(line.words)

        assertEquals("Lead", line.text)
        assertEquals("Echo now", line.backgroundText)
        assertEquals(listOf("Lead", "Echo", "now"), words.map { it.text })
        assertEquals(listOf(false, true, true), words.map { it.isBackground })
        assertEquals(listOf(1.0, 1.0, 1.5), words.map { it.startTime })
        assertEquals(listOf(2.0, 1.5, 2.0), words.map { it.endTime })
    }

    @Test
    fun anExplicitStartAtOrAfterTheFirstMarkerDoesNotProduceABackwardWord() {
        for (lineTag in listOf("00:01.50", "00:01.75")) {
            val line = MlxParser.parse("[$lineTag]First <00:01.50>word<00:02.00>").lines.single()
            val first = assertNonNull(line.words).first()

            assertEquals("First", first.text)
            assertEquals(1.5, first.startTime, 0.0)
            assertEquals(1.5, first.endTime, 0.0)
        }
    }

    @Test
    fun regularTimingMarkersAndPlainLinesAreUnchanged() {
        val lines =
            MlxParser
                .parse("[00:01.00] <00:01.20>First <00:01.50>word<00:02.00>\n[00:03.00] Plain line")
                .lines
        val words = assertNonNull(lines.first().words)

        assertEquals(listOf("First word", "Plain line"), lines.map { it.text })
        assertEquals(listOf(1.2, 1.5), words.map { it.startTime })
        assertEquals(listOf(1.5, 2.0), words.map { it.endTime })
        assertEquals(null, lines.last().words)
    }

    // ---------- LRC conversion ----------

    @Test
    fun enhancedLrcRetainsWordTimingThroughMlxConversion() {
        val mlx = assertNonNull(lrcToMlx("[00:01.000]<00:01.000>Hello <00:01.500>world<00:02.000>", null, null))
        val line = MlxParser.parse(mlx).lines.single()
        assertEquals("Hello world", line.text)
        assertEquals(listOf(1.0, 1.5), line.words?.map { it.startTime })
        assertEquals(listOf(1.5, 2.0), line.words?.map { it.endTime })
    }

    @Test
    fun expandsWholeSecondAndRepeatedTimestampsInTimeOrder() {
        val mlx = assertNonNull(lrcToMlx("[ar:Artist]\n[00:12][00:03.5]Repeat\n[00:04.25]Next\n[01:00.123]Last", null, null))
        val lines = MlxParser.parse(mlx).lines
        assertEquals(listOf(3500L, 4250L, 12000L, 60123L), lines.map { it.time })
        assertEquals(listOf("Repeat", "Next", "Repeat", "Last"), lines.map { it.text })
    }

    // ---------- Lyricsfile YAML subset ----------

    @Test
    fun lyricsfileParsesIndentedWordEntriesAndDerivesMissingEnds() {
        val lyricsfile =
            """
            version: '1.0'
            metadata:
              title: Blinding Lights
              artist: The Weeknd
              duration_ms: 200000
              instrumental: false
            lines:
            - text: I've been tryna call
              start_ms: 27100
              end_ms: 28198
              words:
              - text: 'I''ve '
                start_ms: 27139
              - text: 'been '
                start_ms: 27528
              - text: 'tryna '
                start_ms: 27819
              - text: call
                start_ms: 28130
            - text: Line only
              start_ms: 29000
              end_ms: 30000
            - text: Hello world
              start_ms: 31000
              words:
              - text: Hello
                start_ms: 31000
              - text: ' '
                start_ms: 31400
              - text: world
                start_ms: 31500
                end_ms: 32000
            """.trimIndent()

        val mlx = assertNonNull(lyricsfileToMlx(lyricsfile, "Blinding Lights", "The Weeknd", "8277104"))
        val document = MlxParser.parse(mlx)
        assertEquals("8277104", document.meta.sourceId)
        val (wordLine, plainLine, segmentLine) = document.lines
        assertEquals(27_100L, wordLine.time)
        assertEquals(28_198L, wordLine.endTime)
        assertEquals(
            listOf(
                "I've" to (27_139L to 27_528L),
                "been" to (27_528L to 27_819L),
                "tryna" to (27_819L to 28_130L),
                "call" to (28_130L to 28_198L),
            ),
            wordLine.words.orEmpty().map { it.text to (Math.round(it.startTime * 1000) to Math.round(it.endTime * 1000)) },
        )
        assertEquals(listOf(true, true, true, false), wordLine.words.orEmpty().map { it.hasTrailingSpace })
        assertEquals("Line only", plainLine.text)
        assertEquals(29_000L, plainLine.time)
        assertEquals("Hello world", segmentLine.text)
        assertEquals(32_000L, segmentLine.endTime)
        assertEquals(listOf(true, false), segmentLine.words.orEmpty().map { it.hasTrailingSpace })
        assertNull(lyricsfileToMlx(lyricsfile.replace("version: '1.0'", "version: '2.0'"), "Blinding Lights", "The Weeknd"))
        assertNull(lyricsfileToMlx(lyricsfile.replace("instrumental: false", "instrumental: true"), "Blinding Lights", "The Weeknd"))
    }

    @Test
    fun lyricsfileParsesCompactUnindentedWordEntries() {
        val lyricsfile =
            """
            version: '1.0'
            metadata:
              title: Track
              artist: Artist
              duration_ms: 180000
              instrumental: false
            lines:
            - text: Word line
              start_ms: 1000
              end_ms: 2000
              words:
              - text: 'Word '
                start_ms: 1000
              - text: line
                start_ms: 1500
                end_ms: 2000
            """.trimIndent()
        val mlx = assertNonNull(lyricsfileToMlx(lyricsfile, "Track", "Artist", "42"))
        val line = MlxParser.parse(mlx).lines.single()
        assertEquals("Word line", line.text)
        assertEquals(listOf("Word", "line"), line.words.orEmpty().map { it.text })
        assertEquals(listOf(1.0, 1.5), line.words.orEmpty().map { it.startTime })
    }

    // ---------- XML ----------

    @Test
    fun commentsCannotHideNestingFromParserLimits() {
        val xml = "<a><!-- ></a> -->".repeat(2000) + "<!-- ><a> --></a>".repeat(2000)
        assertFalse(isTtmlWithinLimits(xml))
        try {
            parseXml(xml)
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
        assertEquals("", parseTtmlToMlx(xml, "Title", "Artist", "test"))
    }

    @Test
    fun limitsCountElementsTextAndCdataNodes() {
        try {
            parseXml("<a>" + "<b/>".repeat(MAX_TTML_NODES) + "</a>")
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
        try {
            parseXml("<a>" + "x<![CDATA[y]]>".repeat(MAX_TTML_NODES / 2) + "</a>")
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
        assertEquals("ok", parseXml("<a>".repeat(MAX_TTML_DEPTH) + "ok" + "</a>".repeat(MAX_TTML_DEPTH)).textContent)
    }

    @Test
    fun whitespaceAroundAttributeEqualsPreservesValuesAndEntities() {
        val root =
            parseXml(
                """<p begin = "1s" end=
 '2s' title = "A &amp; B">plain text</p>""",
            )
        assertEquals("1s", root.getAttribute("begin"))
        assertEquals("2s", root.getAttribute("end"))
        assertEquals("A & B", root.getAttribute("title"))
        assertEquals("plain text", root.textContent)
    }

    @Test
    fun namespacesInheritShadowAndIgnoreAttributeOrder() {
        val root =
            parseXml(
                """<tt xmlns:m="urn:metadata" xmlns="urn:default"><p m:agent="a" xml:lang="pl" agent="plain"><span m:agent="b" xmlns:m="urn:other"/></p><p m:agent="c"/></tt>""",
            )
        val first = root.children.first()
        assertEquals("a", first.getAttributeNS("urn:metadata", "agent"))
        assertEquals("pl", first.getAttributeNS("http://www.w3.org/XML/1998/namespace", "lang"))
        assertEquals("", first.getAttributeNS("urn:default", "agent"))
        assertEquals("b", first.children.single().getAttributeNS("urn:other", "agent"))
        assertEquals("c", root.children.last().getAttributeNS("urn:metadata", "agent"))
    }

    @Test
    fun entitiesDecodeOnceIncludingSupplementaryScalarsButNotCdata() {
        val root =
            parseXml(
                """<p title="&amp;lt; &#39; &#x2019; &#x1F3B5;">&amp;lt; &#39; &#x2019; &#x1F3B5;<![CDATA[&amp;]]>&#xD800;&#1114112;</p>""",
            )
        assertEquals("&lt; ' ’ 🎵", root.getAttribute("title"))
        assertEquals("&lt; ' ’ 🎵&amp;&#xD800;&#1114112;", root.textContent)
    }

    // ---------- Word boundary regressions ----------

    @Test
    fun limusicWithoutTrailingSpacesRecoversWordBoundariesFromLineText() {
        val response =
            """
            {
              "video_id":"vid123",
              "lines":[
                {
                  "time_ms":1000,"end_time_ms":3000,
                  "text":"Wait, 50 Gon a jet",
                  "words":[
                    {"text":"Wait,","start_ms":1000,"end_ms":1300},
                    {"text":"50","start_ms":1300,"end_ms":1600},
                    {"text":"Gon","start_ms":1600,"end_ms":2000},
                    {"text":"a","start_ms":2000,"end_ms":2400},
                    {"text":"jet","start_ms":2400,"end_ms":3000}
                  ]
                }
              ]
            }
            """.trimIndent()
        val mlx = assertNonNull(limusicToMlx(response, "vid123", "Song", "Artist", false))
        val parsed = MlxParser.parse(mlx)
        val line = parsed.lines.single()
        assertEquals("Wait, 50 Gon a jet", line.text)
        assertEquals(listOf(true, true, true, true, false), line.words.orEmpty().map { it.hasTrailingSpace })
        val uiLine = parsed.toParsedDocument().toLyricLines(10_000L).lines.single()
        assertEquals(listOf("Wait,", "50", "Gon", "a", "jet"), uiLine.words.map { it.text })
    }

    @Test
    fun mlxStandaloneSpaceAndLeadingSpaceSegmentsPreserveWordBreaks() {
        val line = MlxParser.parse("[00:01.00]<00:01.00>Wait,<00:01.20> <00:01.30>50<00:01.50> Gon<00:01.80>").lines.single()
        val words = assertNonNull(line.words)
        assertEquals("Wait, 50 Gon", line.text)
        assertEquals(listOf("Wait,", "50", "Gon"), words.map { it.text })
        assertEquals(listOf(true, true, false), words.map { it.hasTrailingSpace })
    }

    @Test
    fun ttmlMixedParagraphsKeepNewlineWordSpacesPerParagraph() {
        val ttml =
            """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body>
                <div>
                  <p begin="00:01.000" end="00:03.000">
                    <span begin="00:01.000" end="00:01.500">First</span>
                    <span begin="00:01.500" end="00:02.000">line</span>
                    <span begin="00:02.000" end="00:03.000">here</span>
                  </p>
                  <p begin="00:04.000" end="00:06.000"><span begin="00:04.000" end="00:05.000">Second </span><span begin="00:05.000" end="00:06.000">line</span></p>
                </div>
              </body>
            </tt>
            """.trimIndent()
        val doc = assertNonNull(parseTtmlDocument(ttml, "Title", "Artist", "Test"))
        assertEquals(2, doc.lines.size)
        assertEquals("First line here", doc.lines[0].text)
        assertEquals("Second line", doc.lines[1].text)
        val firstUi = doc.toLyricLines(10_000L).lines[0]
        assertEquals(listOf("First", "line", "here"), firstUi.words.map { it.text })
    }

    @Test
    fun paxsenixContentRespectsPartFlagAndLeadingSpacesWhenSeparatingWords() {
        val json =
            """
            {
              "type":"Word",
              "content":[
                {
                  "timestamp":1000,"endtime":3000,
                  "text":[
                    {"text":"Can't","timestamp":1000,"endtime":1400,"part":false},
                    {"text":"af","timestamp":1400,"endtime":1800,"part":true},
                    {"text":"ford","timestamp":1800,"endtime":2300,"part":false},
                    {"text":"time","timestamp":2300,"endtime":3000,"part":false}
                  ]
                }
              ]
            }
            """.trimIndent()
        val mlx = assertNonNull(paxsenixLyricsJsonToMlx(json, "Song", "Artist"))
        val parsed = MlxParser.parse(mlx)
        val line = parsed.lines.single()
        assertEquals("Can't afford time", line.text)
        val uiWords = parsed.toParsedDocument().toLyricLines(10_000L).lines.single().words
        assertEquals(listOf("Can't", "afford", "time"), uiWords.map { it.text })
        assertEquals(listOf("af", "ford"), uiWords[1].syllables.map { it.text })
    }

    @Test
    fun lrcToMlxAcceptsColonMillisecondTimestamps() {
        val mlx = assertNonNull(lrcToMlx("[00:12:340]Hello world", "Song", "Artist"))
        val line = MlxParser.parse(mlx).lines.single()
        assertEquals(12_340L, line.time)
        assertEquals("Hello world", line.text)
    }
}
