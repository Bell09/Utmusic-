/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * YouTube subtitle and official lyrics providers adapted for Utmusic.
 */
package com.usic.player.data.lyrics

import com.metrolist.innertubex.models.YouTubeClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class YouTubeTranscriptWord(
    val text: String,
    val startMs: Long,
    val durationMs: Long = 0L,
)

data class YouTubeTranscriptCue(
    val text: String,
    val startMs: Long,
    val durationMs: Long,
    val words: List<YouTubeTranscriptWord>? = null,
)

interface YouTubeLyricsApi {
    suspend fun watchNext(videoId: String): JsonObject

    suspend fun browse(browseId: String): JsonObject

    suspend fun browse(
        client: YouTubeClient,
        browseId: String,
    ): JsonObject = browse(browseId)

    suspend fun player(videoId: String): JsonObject

    suspend fun transcript(videoId: String): List<YouTubeTranscriptCue>

    suspend fun getText(url: String): String
}

internal suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        Result.failure(error)
    }

class YouTubeSubtitleLyricsProvider(
    private val youtubeLyricsApi: YouTubeLyricsApi,
    private val preferredLanguage: () -> String = { "en" },
) {
    val name: String = "YouTube Subtitle"

    suspend fun getLyrics(videoId: String): Result<String> =
        runCatchingCancellable {
            getLyricsOrNull(videoId) ?: error("No transcript lyrics returned")
        }

    suspend fun getLyricsDocument(videoId: String): ParsedDocument? {
        val captions = runCatchingCancellable { getCaptionTrackDocument(videoId) }
        captions.getOrNull()?.let { return it }
        val transcript = runCatchingCancellable { getInnertubeTranscriptDocument(videoId) }
        transcript.getOrNull()?.let { return it }
        captions.exceptionOrNull()?.let { throw it }
        transcript.exceptionOrNull()?.let { throw it }
        return null
    }

    internal suspend fun getLyricsOrNull(videoId: String): String? {
        getLyricsDocument(videoId)?.let { return documentToMlx(it) }
        return null
    }

    suspend fun getAllTranscriptCueTracks(videoId: String): List<List<YouTubeTranscriptCue>> {
        val tracks = mutableListOf<List<YouTubeTranscriptCue>>()

        val captionTracks =
            runCatchingCancellable {
                val playerResponse = youtubeLyricsApi.player(videoId)
                playerResponse["captions"]
                    ?.jsonObject
                    ?.get("playerCaptionsTracklistRenderer")
                    ?.jsonObject
                    ?.get("captionTracks")
                    ?.jsonArray
                    .orEmpty()
            }.getOrNull()
                .orEmpty()

        val sortedTracks =
            captionTracks
                .take(MAX_ADVERTISED_TRACKS)
                .sortedBy { trackElement ->
                    val trackObj = trackElement.jsonObject
                    val kind = trackObj["kind"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val vssId = trackObj["vssId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val isAsr = kind.equals("asr", ignoreCase = true) || vssId.startsWith("a.", ignoreCase = true)
                    if (isAsr) 1 else 0
                }.take(MAX_CAPTION_TRACKS)

        var totalCues = 0
        for (trackElement in sortedTracks) {
            val trackObj = trackElement.jsonObject
            val baseUrl = trackObj["baseUrl"]?.jsonPrimitive?.contentOrNull ?: continue
            val cues = runCatchingCancellable { parseCaptionTrackUrl(baseUrl) }.getOrNull()
            if (!cues.isNullOrEmpty()) {
                val remaining = MAX_TOTAL_CUES - totalCues
                if (remaining <= 0) break
                tracks.add(cues.take(remaining))
                totalCues += minOf(cues.size, remaining)
            }
        }

        val defaultCues =
            runCatchingCancellable {
                youtubeLyricsApi.transcript(videoId)
            }.getOrNull()

        if (!defaultCues.isNullOrEmpty() && totalCues < MAX_TOTAL_CUES) {
            tracks.add(
                defaultCues
                    .asSequence()
                    .filter { it.text.length <= MAX_CUE_TEXT_LENGTH }
                    .take(minOf(MAX_CUES_PER_TRACK, MAX_TOTAL_CUES - totalCues))
                    .toList(),
            )
        }

        return tracks
    }

    private suspend fun parseCaptionTrackUrl(baseUrl: String): List<YouTubeTranscriptCue>? =
        runCatchingCancellable {
            val captionUrl =
                if (Regex("[?&]fmt=").containsMatchIn(baseUrl)) {
                    baseUrl.replace(Regex("([?&])fmt=[^&]*"), "$1fmt=json3")
                } else {
                    "$baseUrl&fmt=json3"
                }
            val captions = youtubeLyricsApi.getText(captionUrl)
            val response =
                Json
                    .parseToJsonElement(captions)
                    .jsonObject
            val events = response["events"]?.jsonArray.orEmpty()
            var totalTextLength = 0
            var totalWords = 0
            events.take(MAX_CUES_PER_TRACK).mapNotNull { event ->
                val obj = event.jsonObject
                val startMs = obj["tStartMs"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return@mapNotNull null
                val durationMs = obj["dDurationMs"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                val segs = obj["segs"]?.jsonArray
                if (segs.isNullOrEmpty() || segs.size > MAX_SEGMENTS_PER_CUE) return@mapNotNull null

                val hasWordOffsets =
                    segs.size > 1 &&
                        segs.any {
                            (
                                it.jsonObject["tOffsetMs"]
                                    ?.jsonPrimitive
                                    ?.contentOrNull
                                    ?.toLongOrNull() ?: 0L
                            ) > 0L
                        }

                val words = if (hasWordOffsets) mutableListOf<YouTubeTranscriptWord>() else null
                val textBuilder = StringBuilder()

                for (segElement in segs) {
                    val segObj = segElement.jsonObject
                    val segUtf8 = segObj["utf8"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (textBuilder.length + segUtf8.length > MAX_CUE_TEXT_LENGTH ||
                        totalTextLength + textBuilder.length + segUtf8.length > MAX_TEXT_CHARS_PER_TRACK
                    ) {
                        return@mapNotNull null
                    }
                    textBuilder.append(segUtf8)

                    if (words != null) {
                        val tOffsetMs = segObj["tOffsetMs"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                        val wordStartMs = startMs + tOffsetMs
                        val cleanSeg = segUtf8.replace('\n', ' ').trim()
                        if (cleanSeg.isNotBlank() && cleanSeg != "♪" && cleanSeg != "♫") {
                            val splitWords = cleanSeg.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
                            if (splitWords.isNotEmpty()) {
                                val remainingWords =
                                    minOf(MAX_WORDS_PER_CUE - words.size, MAX_WORDS_PER_TRACK - totalWords)
                                splitWords.take(remainingWords).forEach { w ->
                                    words.add(
                                        YouTubeTranscriptWord(
                                            text = w,
                                            startMs = wordStartMs,
                                            durationMs = 0L,
                                        ),
                                    )
                                    totalWords++
                                }
                            }
                        }
                    }
                }

                val text =
                    textBuilder
                        .toString()
                        .replace('\n', ' ')
                        .trim('♪')
                        .trim()
                        .takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null

                totalTextLength += text.length
                YouTubeTranscriptCue(
                    text = text,
                    startMs = startMs,
                    durationMs = durationMs,
                    words = words?.takeIf { it.isNotEmpty() },
                )
            }
        }.getOrThrow()

    private companion object {
        const val MAX_ADVERTISED_TRACKS = 64
        const val MAX_CAPTION_TRACKS = 8
        const val MAX_CUES_PER_TRACK = 5_000
        const val MAX_TOTAL_CUES = 20_000
        const val MAX_SEGMENTS_PER_CUE = 256
        const val MAX_WORDS_PER_CUE = 512
        const val MAX_WORDS_PER_TRACK = 50_000
        const val MAX_CUE_TEXT_LENGTH = 4_096
        const val MAX_TEXT_CHARS_PER_TRACK = 1024 * 1024
    }

    private suspend fun getInnertubeTranscriptDocument(videoId: String): ParsedDocument? =
        runCatchingCancellable {
            val cues = youtubeLyricsApi.transcript(videoId)
            buildMlxFromCues(videoId, cues)?.let(::parseMlxDocument)?.copy(provider = name)
        }.getOrThrow()

    private suspend fun getCaptionTrackDocument(videoId: String): ParsedDocument? =
        runCatchingCancellable {
            val playerResponse = youtubeLyricsApi.player(videoId)
            val captionTracks =
                playerResponse["captions"]
                    ?.jsonObject
                    ?.get("playerCaptionsTracklistRenderer")
                    ?.jsonObject
                    ?.get("captionTracks")
                    ?.jsonArray
                    .orEmpty()
            val preferredLang = preferredLanguage()
            val primaryLang = preferredLang.substringBefore('-').takeIf(String::isNotBlank)
            val track =
                captionTracks.firstOrNull { track ->
                    track.jsonObject["languageCode"]
                        ?.jsonPrimitive
                        ?.contentOrNull
                        ?.equals(preferredLang, ignoreCase = true) == true &&
                        track.jsonObject["kind"]?.jsonPrimitive?.contentOrNull != "asr"
                } ?: captionTracks.firstOrNull { track ->
                    track.jsonObject["languageCode"]
                        ?.jsonPrimitive
                        ?.contentOrNull
                        ?.substringBefore('-')
                        ?.equals(primaryLang, ignoreCase = true) == true &&
                        track.jsonObject["kind"]?.jsonPrimitive?.contentOrNull != "asr"
                } ?: captionTracks.firstOrNull { track ->
                    track.jsonObject["kind"]?.jsonPrimitive?.contentOrNull != "asr"
                } ?: captionTracks.firstOrNull { track ->
                    track.jsonObject["languageCode"]
                        ?.jsonPrimitive
                        ?.contentOrNull
                        ?.equals(preferredLang, ignoreCase = true) == true
                } ?: captionTracks.firstOrNull { track ->
                    track.jsonObject["languageCode"]
                        ?.jsonPrimitive
                        ?.contentOrNull
                        ?.substringBefore('-')
                        ?.equals(primaryLang, ignoreCase = true) == true
                } ?: captionTracks.firstOrNull()

            val baseUrl =
                track
                    ?.jsonObject
                    ?.get("baseUrl")
                    ?.jsonPrimitive
                    ?.contentOrNull ?: return@runCatchingCancellable null

            val cues = parseCaptionTrackUrl(baseUrl) ?: return@runCatchingCancellable null
            buildMlxFromCues(videoId, cues)?.let(::parseMlxDocument)?.copy(provider = name)
        }.getOrThrow()

    private fun buildMlxFromCues(
        videoId: String,
        cues: List<YouTubeTranscriptCue>,
    ): String? {
        val builder =
            MlxBuilder()
                .meta(source = name)
                .song(youtubeId = videoId)
        var hasLyrics = false
        var totalTextLength = 0
        for (cue in cues.take(MAX_CUES_PER_TRACK)) {
            if (cue.text.length > MAX_CUE_TEXT_LENGTH || totalTextLength + cue.text.length > MAX_TEXT_CHARS_PER_TRACK) break
            val cueEndMs = (cue.startMs + cue.durationMs).coerceAtLeast(cue.startMs + 1L)
            val timedWords = cue.words?.takeIf { it.isNotEmpty() }?.toMlxWords(cue.startMs, cueEndMs)
            if (!timedWords.isNullOrEmpty()) {
                builder.line(startMs = cue.startMs, endMs = cueEndMs, words = timedWords)
            } else if (cue.durationMs > 0L) {
                builder.line(cue.startMs, cueEndMs, cue.text)
            } else {
                builder.line(cue.startMs, cue.text)
            }
            hasLyrics = true
            totalTextLength += cue.text.length
        }
        return builder.build().takeIf { hasLyrics }
    }

    private fun List<YouTubeTranscriptWord>.toMlxWords(
        cueStartMs: Long,
        cueEndMs: Long,
    ): List<MlxWord> {
        val words =
            flatMap { word ->
                word.text.trim().split(WHITESPACE_REGEX).filter(String::isNotBlank).map { text ->
                    text to word.startMs.coerceIn(cueStartMs, (cueEndMs - 1L).coerceAtLeast(cueStartMs))
                }
            }
        if (words.isEmpty()) return emptyList()

        return buildList(words.size) {
            var groupStartIndex = 0
            while (groupStartIndex < words.size) {
                val groupStartMs = words[groupStartIndex].second
                var groupEndIndex = groupStartIndex + 1
                while (groupEndIndex < words.size && words[groupEndIndex].second == groupStartMs) groupEndIndex++
                val nextGroupStartMs = words.getOrNull(groupEndIndex)?.second ?: cueEndMs
                val groupEndMs = nextGroupStartMs.coerceAtLeast(groupStartMs + 1L).coerceAtMost(cueEndMs)
                val groupSize = groupEndIndex - groupStartIndex
                val groupDurationMs = (groupEndMs - groupStartMs).coerceAtLeast(groupSize.toLong())

                for (index in groupStartIndex until groupEndIndex) {
                    val offset = index - groupStartIndex
                    val startMs = groupStartMs + groupDurationMs * offset / groupSize
                    val endMs = (groupStartMs + groupDurationMs * (offset + 1) / groupSize).coerceAtLeast(startMs + 1L)
                    add(
                        MlxWord(
                            text = words[index].first,
                            startMs = startMs,
                            endMs = endMs,
                            hasTrailingSpace = index < words.lastIndex,
                        ),
                    )
                }
                groupStartIndex = groupEndIndex
            }
        }
    }
}

data class TimedLyricLine(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

class YouTubeLyricsProvider(
    private val youtubeLyricsApi: YouTubeLyricsApi,
) {
    suspend fun getLyrics(videoId: String): String? = getLyricsDocument(videoId)?.let(::documentToMlx)

    suspend fun getLyricsDocument(videoId: String): ParsedDocument? {
        return try {
            val nextResponse = youtubeLyricsApi.watchNext(videoId)
            val lyricsEndpointId = extractLyricsEndpointId(nextResponse) ?: return null

            val (androidResult, songwriters) =
                coroutineScope {
                    val androidDeferred =
                        async {
                            runCatching {
                                youtubeLyricsApi.browse(ANDROID_MUSIC_LYRICS_CLIENT, lyricsEndpointId)
                            }.onFailure { if (it is CancellationException) throw it }
                        }
                    val songwritersDeferred = async { getSongwriters(videoId) }
                    androidDeferred.await() to songwritersDeferred.await()
                }
            val androidResponse = androidResult.getOrNull()

            val timedLines = androidResponse?.let(::extractTimedLyrics).orEmpty()
            val hasTimings = timedLines.any { it.startMs > 0L || it.endMs > 0L }

            val parsed =
                if (hasTimings) {
                    MlxBuilder()
                        .meta(source = "YouTube")
                        .apply {
                            if (songwriters.isNotEmpty()) {
                                song(songwriters = songwriters)
                            }
                            timedLines.forEach { line ->
                                if (line.text.isNotBlank()) {
                                    if (line.endMs > line.startMs) {
                                        this.line(line.startMs, line.endMs, line.text)
                                    } else {
                                        this.line(line.startMs, line.text)
                                    }
                                }
                            }
                        }.build().let(::parseMlxDocument)
                } else {
                    val plainText =
                        androidResponse?.let(::extractLyricsText)
                            ?: extractLyricsText(youtubeLyricsApi.browse(lyricsEndpointId))
                            ?: run {
                                androidResult.exceptionOrNull()?.let { throw it }
                                return null
                            }

                    MlxBuilder()
                        .meta(source = "YouTube")
                        .apply {
                            if (songwriters.isNotEmpty()) {
                                song(songwriters = songwriters)
                            }
                            plainText.lines().forEach { line -> if (line.isNotBlank()) unsyncedLine(line.trim()) }
                        }.build().let(::parseMlxDocument)
                }
            parsed?.copy(provider = "YouTube Music", songwriters = songwriters)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw error
        }
    }

    suspend fun getSongwriters(videoId: String): List<String> =
        try {
            val browseResponse = youtubeLyricsApi.browse("MPTC$videoId")
            extractSongwriters(browseResponse)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }

    private fun extractLyricsEndpointId(nextResponse: JsonObject): String? {
        val tabs =
            nextResponse["contents"]
                ?.jsonObject
                ?.get("singleColumnMusicWatchNextResultsRenderer")
                ?.jsonObject
                ?.get("tabbedRenderer")
                ?.jsonObject
                ?.get("watchNextTabbedResultsRenderer")
                ?.jsonObject
                ?.get("tabs")
                ?.jsonArray

        tabs?.forEach { tab ->
            val tabRenderer = tab.jsonObject["tabRenderer"]?.jsonObject ?: return@forEach
            val browseId =
                tabRenderer["endpoint"]
                    ?.jsonObject
                    ?.get("browseEndpoint")
                    ?.jsonObject
                    ?.get("browseId")
                    ?.jsonPrimitive
                    ?.contentOrNull
            if (browseId != null && (browseId.startsWith("MPLYt") || tabRenderer["title"]?.jsonPrimitive?.contentOrNull == "Lyrics")) {
                return browseId
            }
        }
        return findBrowseId(nextResponse)
    }

    private fun findBrowseId(element: JsonElement): String? {
        when (element) {
            is JsonObject -> {
                val browseId = element["browseId"]?.jsonPrimitive?.contentOrNull
                if (browseId != null && browseId.startsWith("MPLYt")) {
                    return browseId
                }
                for (child in element.values) {
                    val found = findBrowseId(child)
                    if (found != null) return found
                }
            }

            is JsonArray -> {
                for (child in element) {
                    val found = findBrowseId(child)
                    if (found != null) return found
                }
            }

            else -> {}
        }
        return null
    }

    companion object {
        val ANDROID_MUSIC_LYRICS_CLIENT: YouTubeClient =
            YouTubeClient.ANDROID_MUSIC.copy(
                clientVersion = "8.25.52",
                userAgent = "com.google.android.apps.youtube.music/8.25.52 (Linux; U; Android 14) gzip",
                androidSdkVersion = "34",
            )

        fun extractTimedLyrics(browseResponse: JsonObject): List<TimedLyricLine> {
            val timedLyricsArray = findTimedLyricsArray(browseResponse)
            if (timedLyricsArray != null) {
                val lines = mutableListOf<TimedLyricLine>()
                for (element in timedLyricsArray) {
                    val obj = (element as? JsonObject) ?: continue
                    val text = obj["lyricLine"]?.jsonPrimitive?.contentOrNull ?: continue
                    val cueRange = obj["cueRange"]?.jsonObject
                    val startMs =
                        cueRange
                            ?.get("startTimeMilliseconds")
                            ?.jsonPrimitive
                            ?.contentOrNull
                            ?.toLongOrNull() ?: 0L
                    val endMs =
                        cueRange
                            ?.get("endTimeMilliseconds")
                            ?.jsonPrimitive
                            ?.contentOrNull
                            ?.toLongOrNull() ?: 0L
                    lines.add(TimedLyricLine(text = text, startMs = startMs, endMs = endMs))
                }
                if (lines.isNotEmpty()) return lines
            }

            val lines = mutableListOf<TimedLyricLine>()
            collectTimedLyricLines(browseResponse, lines)
            return lines
        }

        private fun findTimedLyricsArray(element: JsonElement): JsonArray? {
            when (element) {
                is JsonObject -> {
                    element["timedLyricsData"]?.jsonArray?.let { return it }
                    for (child in element.values) {
                        val found = findTimedLyricsArray(child)
                        if (found != null) return found
                    }
                }

                is JsonArray -> {
                    for (child in element) {
                        val found = findTimedLyricsArray(child)
                        if (found != null) return found
                    }
                }

                else -> {}
            }
            return null
        }

        private fun collectTimedLyricLines(
            element: JsonElement,
            result: MutableList<TimedLyricLine>,
        ) {
            when (element) {
                is JsonObject -> {
                    val text = element["lyricLine"]?.jsonPrimitive?.contentOrNull
                    val cueRange = element["cueRange"]?.jsonObject
                    if (text != null && cueRange != null) {
                        val startMs = cueRange["startTimeMilliseconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                        val endMs = cueRange["endTimeMilliseconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                        result.add(TimedLyricLine(text = text, startMs = startMs, endMs = endMs))
                    }
                    for (child in element.values) {
                        collectTimedLyricLines(child, result)
                    }
                }

                is JsonArray -> {
                    for (child in element) {
                        collectTimedLyricLines(child, result)
                    }
                }

                else -> {}
            }
        }

        fun extractLyricsText(browseResponse: JsonObject): String? {
            val description =
                browseResponse["contents"]
                    ?.jsonObject
                    ?.get("sectionListRenderer")
                    ?.jsonObject
                    ?.get("contents")
                    ?.jsonArray
                    ?.getOrNull(0)
                    ?.jsonObject
                    ?.get("musicDescriptionShelfRenderer")
                    ?.jsonObject
                    ?.get("description")
                    ?.jsonObject
                    ?.get("runs")
                    ?.jsonArray
                    ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
            if (!description.isNullOrBlank()) return description

            return findDescriptionRunsText(browseResponse)
        }

        private fun findDescriptionRunsText(element: JsonElement): String? {
            when (element) {
                is JsonObject -> {
                    val shelf = element["musicDescriptionShelfRenderer"]?.jsonObject
                    val runs =
                        shelf
                            ?.get("description")
                            ?.jsonObject
                            ?.get("runs")
                            ?.jsonArray
                    if (runs != null) {
                        val text = runs.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                        if (text.isNotBlank()) return text
                    }
                    for (child in element.values) {
                        val found = findDescriptionRunsText(child)
                        if (found != null) return found
                    }
                }

                is JsonArray -> {
                    for (child in element) {
                        val found = findDescriptionRunsText(child)
                        if (found != null) return found
                    }
                }

                else -> {}
            }
            return null
        }

        fun extractSongwriters(browseResponse: JsonObject): List<String> {
            val sections = findSections(browseResponse) ?: return emptyList()
            val writers = mutableListOf<String>()
            for (sectionElement in sections) {
                val sectionObj = (sectionElement as? JsonObject) ?: continue
                val contentSection = sectionObj["dismissableDialogContentSectionRenderer"]?.jsonObject ?: sectionObj
                val titleObj = contentSection["title"]?.jsonObject
                val titleText =
                    titleObj
                        ?.get("runs")
                        ?.jsonArray
                        ?.joinToString("") { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull ?: "" }
                        ?: titleObj?.get("simpleText")?.jsonPrimitive?.contentOrNull
                        ?: contentSection["title"]?.jsonPrimitive?.contentOrNull
                        ?: ""

                if (!isSongwritersTitle(titleText)) continue

                val subtitleObj = contentSection["subtitle"]?.jsonObject
                val runs = subtitleObj?.get("runs")?.jsonArray
                if (runs != null) {
                    for (run in runs) {
                        val text = (run as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull ?: continue
                        text.split('\n', ',').forEach { part ->
                            val trimmed = part.trim()
                            if (trimmed.isNotBlank()) {
                                writers.add(trimmed)
                            }
                        }
                    }
                } else {
                    val simpleText =
                        subtitleObj?.get("simpleText")?.jsonPrimitive?.contentOrNull
                            ?: contentSection["subtitle"]?.jsonPrimitive?.contentOrNull
                    simpleText?.split('\n', ',')?.forEach { part ->
                        val trimmed = part.trim()
                        if (trimmed.isNotBlank()) {
                            writers.add(trimmed)
                        }
                    }
                }
            }
            return writers.distinct()
        }

        private fun findSections(browseResponse: JsonObject): JsonArray? {
            val actions = browseResponse["onResponseReceivedActions"]?.jsonArray
            if (actions != null) {
                for (action in actions) {
                    val popup =
                        (action as? JsonObject)
                            ?.get("openPopupAction")
                            ?.jsonObject
                            ?.get("popup")
                            ?.jsonObject ?: continue
                    val dialog =
                        popup["dismissableDialogRenderer"]?.jsonObject
                            ?: popup.values.filterIsInstance<JsonObject>().firstOrNull { it.containsKey("sections") }
                    val sections = dialog?.get("sections")?.jsonArray
                    if (sections != null) return sections
                }
            }
            val popup = browseResponse["popup"]?.jsonObject
            if (popup != null) {
                val dialog =
                    popup["dismissableDialogRenderer"]?.jsonObject
                        ?: popup.values.filterIsInstance<JsonObject>().firstOrNull { it.containsKey("sections") }
                val sections = dialog?.get("sections")?.jsonArray
                if (sections != null) return sections
            }
            return null
        }

        private fun isSongwritersTitle(titleText: String): Boolean {
            val lower = titleText.trim().lowercase()
            if (lower.isEmpty()) return false
            if (lower.contains("perform") ||
                lower.contains("produc") ||
                lower.contains("metadata") ||
                lower.contains("provid") ||
                lower.contains("dibawakan") ||
                lower.contains("diproduksi") ||
                lower.contains("interpret")
            ) {
                return false
            }
            return lower.contains("written") ||
                lower.contains("writer") ||
                lower.contains("ditulis") ||
                lower.contains("geschrieben") ||
                lower.contains("écrit") ||
                lower.contains("ecrit") ||
                lower.contains("escrito") ||
                lower.contains("scritto") ||
                lower.contains("schrijver") ||
                lower.contains("geschreven") ||
                lower.contains("auteur") ||
                lower.contains("autor") ||
                lower.contains("autori") ||
                lower.contains("twórcy") ||
                lower.contains("napisane") ||
                lower.contains("yazan") ||
                lower.contains("söz yazarı") ||
                lower.contains("soz yazari") ||
                lower.contains("композитор") ||
                lower.contains("автор") ||
                lower.contains("تأليف") ||
                lower.contains("作詞") ||
                lower.contains("作曲") ||
                lower.contains("작사") ||
                lower.contains("composer")
        }
    }
}
