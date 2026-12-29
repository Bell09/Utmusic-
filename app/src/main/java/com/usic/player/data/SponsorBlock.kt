package com.usic.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * SponsorBlock segment skipping, adapted from Metrolist
 * (shared/src/commonMain/kotlin/com/metrolist/shared/playback/sponsorblock/SponsorBlock.kt,
 * GPL-3.0). Uses the public sponsor.ajay.app API.
 */
data class SponsorSegment(
    val category: String,
    val startMs: Long,
    val endMs: Long,
)

object SponsorBlock {
    private const val BASE_URL = "https://sponsor.ajay.app/api/skipSegments"
    private const val MAX_RESPONSE_CHARS = 1_000_000
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, Pair<Long, List<SponsorSegment>>>()

    suspend fun segments(
        videoId: String,
        categories: List<String> = listOf("sponsor", "selfpromo", "interaction"),
        force: Boolean = false,
    ): List<SponsorSegment> = withContext(Dispatchers.IO) {
        val id = videoId.trim()
        if (id.isEmpty() || categories.isEmpty()) return@withContext emptyList()
        val key = "$id:${categories.sorted().joinToString(",")}"
        val now = System.currentTimeMillis()
        if (!force) {
            cache[key]?.let { (at, value) ->
                if (now - at < 60 * 60_000L) return@withContext value
            }
        }
        val cats = categories.joinToString(",") { "\"$it\"" }
        val url = "$BASE_URL/$id?categories=[${java.net.URLEncoder.encode(cats, "UTF-8")}]&actionType=skip"
        val result = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "UtmusicAndroid/1.0")
                .build()
            AppHttpClient.client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching emptyList()
                val body = res.body?.string()?.take(MAX_RESPONSE_CHARS) ?: return@runCatching emptyList()
                parseSegments(body, categories)
            }
        }.getOrDefault(emptyList())
        cache[key] = now to result
        result
    }

    fun parseSegments(body: String, allowedCategories: List<String> = listOf("sponsor", "selfpromo", "interaction")): List<SponsorSegment> {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
        val objects: List<JsonObject> = when (root) {
            is JsonArray -> root.mapNotNull { it as? JsonObject }
            is JsonObject -> listOf(root)
            else -> emptyList()
        }
        val out = mutableListOf<SponsorSegment>()
        for (video in objects) {
            val segments = video["segments"] as? JsonArray
            if (segments != null) {
                for (el in segments) {
                    val seg = el as? JsonObject ?: continue
                    val category = (seg["category"] as? JsonPrimitive)?.contentOrNull ?: continue
                    val action = (seg["actionType"] as? JsonPrimitive)?.contentOrNull ?: "skip"
                    if (category !in allowedCategories || action != "skip") continue
                    val range = seg["segment"] as? JsonArray ?: continue
                    if (range.size != 2) continue
                    val start = (range[0] as? JsonPrimitive)?.doubleOrNull ?: continue
                    val end = (range[1] as? JsonPrimitive)?.doubleOrNull ?: continue
                    if (!start.isFinite() || !end.isFinite() || start < 0.0 || end <= start) continue
                    out += SponsorSegment(category, (start * 1000).toLong(), (end * 1000).toLong())
                }
            } else if (video["segment"] is JsonArray) {
                // /skipSegments/:videoId returns a flat array of segments.
                val category = (video["category"] as? JsonPrimitive)?.contentOrNull ?: continue
                val action = (video["actionType"] as? JsonPrimitive)?.contentOrNull ?: "skip"
                if (category !in allowedCategories || action != "skip") continue
                val range = video["segment"] as JsonArray
                if (range.size != 2) continue
                val start = (range[0] as? JsonPrimitive)?.doubleOrNull ?: continue
                val end = (range[1] as? JsonPrimitive)?.doubleOrNull ?: continue
                if (!start.isFinite() || !end.isFinite() || start < 0.0 || end <= start) continue
                out += SponsorSegment(category, (start * 1000).toLong(), (end * 1000).toLong())
            }
        }
        return out.sortedBy { it.startMs }.fold(mutableListOf<SponsorSegment>()) { acc, seg ->
            val prev = acc.lastOrNull()
            if (prev != null && seg.startMs <= prev.endMs) {
                acc[acc.lastIndex] = prev.copy(endMs = maxOf(prev.endMs, seg.endMs))
            } else acc.add(seg)
            acc
        }
    }

    fun skipTarget(segments: List<SponsorSegment>, positionMs: Long, durationMs: Long): SponsorSegment? =
        segments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs && (durationMs <= 0L || it.endMs <= durationMs) }
}
