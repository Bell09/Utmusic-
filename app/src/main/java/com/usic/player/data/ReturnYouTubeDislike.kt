package com.usic.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/** Third-party dislike estimates from returnyoutubedislikeapi.com (adapted from Metrolist, GPL-3.0). */
@Serializable
data class VideoVotes(
    val likes: Long = 0,
    val dislikes: Long = 0,
    val viewCount: Long = 0,
    val deleted: Boolean = false,
)

object ReturnYouTubeDislike {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, VideoVotes>()

    suspend fun votes(videoId: String): VideoVotes? = withContext(Dispatchers.IO) {
        val id = videoId.trim()
        if (id.isEmpty()) return@withContext null
        cache[id]?.let { return@withContext it }
        val votes = runCatching {
            val url = "https://returnyoutubedislikeapi.com/votes?videoId=${java.net.URLEncoder.encode(id, "UTF-8")}"
            val req = Request.Builder().url(url).header("User-Agent", "UtmusicAndroid/1.0").build()
            AppHttpClient.client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                val body = res.body?.string()?.take(16 * 1024) ?: return@runCatching null
                json.decodeFromString<VideoVotes>(body)
            }
        }.getOrNull() ?: return@withContext null
        if (votes.deleted || votes.viewCount <= 0L) return@withContext null
        cache[id] = votes
        votes
    }
}
