package com.usic.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Request

data class UpdateInfo(
    val version: String,
    val url: String,
    val notes: String = "",
    val apkUrl: String? = null,
)

/** Checks the Utmusic GitHub repository for a newer release. */
object UpdateChecker {
    private const val RELEASES_URL = "https://api.github.com/repos/Bell09/Utmusic-/releases/latest"
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(currentVersion: String): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(RELEASES_URL)
                .header("User-Agent", "UtmusicAndroid/1.0")
                .header("Accept", "application/vnd.github+json")
                .build()
            AppHttpClient.client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                val body = res.body?.string() ?: return@runCatching null
                val obj = json.parseToJsonElement(body) as? JsonObject ?: return@runCatching null
                val tag = (obj["tag_name"] as? JsonPrimitive)?.contentOrNull?.trim()?.removePrefix("v").orEmpty()
                if (tag.isEmpty() || compareVersions(tag, currentVersion) <= 0) return@runCatching null
                val assets = obj["assets"] as? JsonArray
                val apk = assets?.mapNotNull { it as? JsonObject }
                    ?.firstOrNull { ((it["name"] as? JsonPrimitive)?.contentOrNull ?: "").endsWith(".apk", true) }
                    ?.let { (it["browser_download_url"] as? JsonPrimitive)?.contentOrNull }
                UpdateInfo(
                    version = tag,
                    url = (obj["html_url"] as? JsonPrimitive)?.contentOrNull ?: "https://github.com/Bell09/Utmusic-/releases",
                    notes = (obj["body"] as? JsonPrimitive)?.contentOrNull.orEmpty().take(500),
                    apkUrl = apk,
                )
            }
        }
    }

    fun compareVersions(a: String, b: String): Int {
        val pa = a.trim().removePrefix("v").substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        val pb = b.trim().removePrefix("v").substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
