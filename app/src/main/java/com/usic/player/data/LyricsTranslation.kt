package com.usic.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.Request
import java.net.URLEncoder

/**
 * Lyrics translation and romanization using Google Translate's public endpoint.
 * Adapted from Metrolist's LyricsTranslationClient (GPL-3.0,
 * https://github.com/MetrolistGroup/Metrolist).
 */
data class LyricsLanguage(val code: String, val label: String)

object LyricsTranslation {
    private const val ENDPOINT = "https://translate.googleapis.com/translate_a/single"
    private const val MAX_BATCH_CHARS = 1_200
    private const val MAX_LINES = 200

    val LANGUAGES: List<LyricsLanguage> = listOf(
        LyricsLanguage("en", "English"),
        LyricsLanguage("es", "Spanish"),
        LyricsLanguage("fr", "French"),
        LyricsLanguage("de", "German"),
        LyricsLanguage("it", "Italian"),
        LyricsLanguage("pt", "Portuguese"),
        LyricsLanguage("ru", "Russian"),
        LyricsLanguage("ja", "Japanese"),
        LyricsLanguage("ko", "Korean"),
        LyricsLanguage("zh-CN", "Chinese"),
        LyricsLanguage("ar", "Arabic"),
        LyricsLanguage("hi", "Hindi"),
        LyricsLanguage("id", "Indonesian"),
        LyricsLanguage("tr", "Turkish"),
        LyricsLanguage("vi", "Vietnamese"),
        LyricsLanguage("nl", "Dutch"),
        LyricsLanguage("pl", "Polish"),
        LyricsLanguage("sv", "Swedish"),
    )

    fun languageLabel(code: String): String {
        if (code.isBlank()) return "Off"
        return LANGUAGES.firstOrNull { it.code == code }?.label ?: code
    }

    /** Cycles Off -> first language -> ... -> last language -> Off. */
    fun nextLanguage(current: String): String {
        if (current.isBlank()) return LANGUAGES.first().code
        val idx = LANGUAGES.indexOfFirst { it.code == current }
        if (idx < 0 || idx == LANGUAGES.lastIndex) return ""
        return LANGUAGES[idx + 1].code
    }

    suspend fun translate(lines: List<String>, targetLanguage: String): List<String>? =
        withContext(Dispatchers.IO) {
            if (lines.isEmpty() || targetLanguage.isBlank()) return@withContext null
            val input = lines.take(MAX_LINES)
            runCatching {
                val out = ArrayList<String>(input.size)
                var batchStart = 0
                while (batchStart < input.size) {
                    val batch = mutableListOf<String>()
                    var chars = 0
                    while (batchStart < input.size) {
                        val line = input[batchStart]
                        if (batch.isNotEmpty() && chars + line.length > MAX_BATCH_CHARS) break
                        batch.add(line)
                        chars += line.length + 1
                        batchStart++
                    }
                    val translated = requestBatch(batch, targetLanguage, "t")
                    if (translated.size == batch.size) {
                        out.addAll(translated)
                    } else {
                        // Unexpected line count: fall back to per-line translation.
                        for (line in batch) {
                            if (line.isBlank()) {
                                out.add(line)
                            } else {
                                val single = requestBatch(listOf(line), targetLanguage, "t")
                                out.add(single.firstOrNull() ?: line)
                            }
                        }
                    }
                }
                if (out.size == input.size) out else null
            }.getOrNull()
        }

    suspend fun romanize(lines: List<String>): List<String>? =
        withContext(Dispatchers.IO) {
            if (lines.isEmpty()) return@withContext null
            val input = lines.take(MAX_LINES)
            runCatching {
                val out = ArrayList<String>(input.size)
                var batchStart = 0
                while (batchStart < input.size) {
                    val batch = mutableListOf<String>()
                    var chars = 0
                    while (batchStart < input.size) {
                        val line = input[batchStart]
                        if (batch.isNotEmpty() && chars + line.length > MAX_BATCH_CHARS) break
                        batch.add(line)
                        chars += line.length + 1
                        batchStart++
                    }
                    val romanized = requestBatch(batch, "la", "rm")
                    if (romanized.size == batch.size) {
                        out.addAll(romanized)
                    } else {
                        for (line in batch) {
                            if (line.isBlank()) {
                                out.add(line)
                            } else {
                                val single = requestBatch(listOf(line), "la", "rm")
                                out.add(single.firstOrNull() ?: line)
                            }
                        }
                    }
                }
                if (out.size == input.size) out else null
            }.getOrNull()
        }

    private fun requestBatch(lines: List<String>, targetLanguage: String, dt: String): List<String> {
        val joined = lines.joinToString("\n")
        val body = FormBody.Builder()
            .add("client", "gtx")
            .add("sl", "auto")
            .add("tl", targetLanguage)
            .add("dt", dt)
            .add("q", joined)
            .build()
        val req = Request.Builder()
            .url(ENDPOINT)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android) Utmusic/1.0")
            .post(body)
            .build()
        val raw = AppHttpClient.client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            res.body?.string() ?: error("Empty response")
        }
        val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonArray
            ?: error("Invalid response")
        val segments = root.firstOrNull() as? JsonArray ?: return emptyList()
        val text = buildString {
            for (segmentEl in segments) {
                val segment = segmentEl as? JsonArray ?: continue
                if (dt == "rm") {
                    val piece = segment.getOrNull(3)?.asString()
                        ?: segment.getOrNull(2)?.asString()
                        ?: segment.getOrNull(0)?.asString()
                    if (!piece.isNullOrEmpty()) append(piece)
                } else {
                    val piece = segment.getOrNull(0)?.asString()
                    if (!piece.isNullOrEmpty()) append(piece)
                }
            }
        }
        return text.split('\n')
    }

    private fun kotlinx.serialization.json.JsonElement.asString(): String? =
        runCatching { jsonPrimitive.contentOrNull }.getOrNull()

    @Suppress("unused")
    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
