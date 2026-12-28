package com.usic.player.data.scrobble

import android.content.Context
import com.usic.player.data.AppHttpClient
import com.usic.player.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest

@Serializable
data class ScrobbleCredentials(
    val lastFmUsername: String = "",
    val lastFmSessionKey: String = "",
    val listenBrainzToken: String = "",
) {
    val hasLastFm: Boolean get() = lastFmSessionKey.isNotBlank()
    val hasListenBrainz: Boolean get() = listenBrainzToken.isNotBlank()
}

@Serializable
private data class ScrobbleQueueFile(
    val entries: List<ScrobbleQueueEntry> = emptyList(),
)

@Serializable
data class ScrobbleQueueEntry(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
    val timestampMs: Long = 0L,
)

/**
 * Last.fm + ListenBrainz scrobbling with a persistent offline queue.
 *
 * Credentials live in a dedicated file outside [com.usic.player.data.UsicStorage] so
 * exported backups can never leak session keys or user tokens. Failed scrobbles are
 * queued and retried on later submissions or explicit flushes.
 */
class ScrobbleManager(context: Context) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val credFile = File(appContext.filesDir, "scrobble_credentials_v1.json")
    private val queueFile = File(appContext.filesDir, "scrobble_queue_v1.json")
    private val lock = Any()

    @Volatile
    var credentials: ScrobbleCredentials = ScrobbleCredentials()
        private set

    init {
        runCatching {
            if (credFile.exists()) {
                credentials = json.decodeFromString<ScrobbleCredentials>(credFile.readText())
            }
        }
    }

    fun lastFmSignature(params: Map<String, String>): String {
        val base = params.entries.sortedBy { it.key }.joinToString("") { it.key + it.value } + LASTFM_SECRET
        val digest = MessageDigest.getInstance("MD5").digest(base.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun lastFmApiSignatureForTest(params: Map<String, String>): String = lastFmSignature(params)

    // ---------- credential management ----------

    private fun saveCredentials(creds: ScrobbleCredentials) {
        credentials = creds
        runCatching {
            credFile.parentFile?.mkdirs()
            credFile.writeText(json.encodeToString(creds))
        }
    }

    /** Exchanges username/password for a stored Last.fm session key. */
    suspend fun loginLastFm(username: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val params = mutableMapOf(
                "method" to "auth.getMobileSession",
                "username" to username.trim(),
                "password" to password,
                "api_key" to LASTFM_API_KEY,
            )
            val body = lastFmPost(params)
            val sessionKey = body["session"]?.jsonObject?.get("key")?.jsonPrimitive?.content
            if (sessionKey.isNullOrBlank()) error("Last.fm rejected the sign-in")
            saveCredentials(credentials.copy(lastFmUsername = username.trim(), lastFmSessionKey = sessionKey))
            sessionKey
        }
    }

    /** Validates and stores a ListenBrainz user token. */
    suspend fun loginListenBrainz(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = token.trim()
            check(clean.isNotEmpty()) { "ListenBrainz token is empty" }
            val request = Request.Builder()
                .url("https://api.listenbrainz.org/1/validate-token")
                .header("Authorization", "Token $clean")
                .get()
                .build()
            AppHttpClient.client.newCall(request).execute().use { res ->
                val text = res.body?.string().orEmpty()
                val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                    ?: error("ListenBrainz returned an invalid response")
                if (root["valid"]?.jsonPrimitive?.content != "true") {
                    error("ListenBrainz token is invalid")
                }
                val name = root["user_name"]?.jsonPrimitive?.content.orEmpty()
                saveCredentials(credentials.copy(listenBrainzToken = clean))
                name
            }
        }
    }

    fun clearCredentials() {
        saveCredentials(ScrobbleCredentials())
        synchronized(lock) {
            runCatching { queueFile.delete() }
        }
    }

    // ---------- queue ----------

    private fun enqueueLocked(entry: ScrobbleQueueEntry) {
        val entries = readQueueLocked() + entry
        val trimmed = entries.takeLast(MAX_QUEUE)
        runCatching {
            queueFile.parentFile?.mkdirs()
            queueFile.writeText(json.encodeToString(ScrobbleQueueFile(trimmed)))
        }
    }

    private fun readQueueLocked(): List<ScrobbleQueueEntry> = runCatching {
        if (queueFile.exists()) json.decodeFromString<ScrobbleQueueFile>(queueFile.readText()).entries else emptyList()
    }.getOrDefault(emptyList())

    fun queuedCount(): Int = synchronized(lock) { readQueueLocked().size }

    // ---------- submission ----------

    /** Pushes a "now playing" update to every enabled service. */
    suspend fun updateNowPlaying(track: Track, enabled: ScrobbleTargets) {
        if (!enabled.any) return
        val creds = credentials
        withContext(Dispatchers.IO) {
            if (enabled.lastFm && creds.hasLastFm) {
                runCatching {
                    lastFmPost(
                        buildMap {
                            put("method", "track.updateNowPlaying")
                            put("artist", track.artist)
                            put("track", track.title)
                            put("api_key", LASTFM_API_KEY)
                            put("sk", creds.lastFmSessionKey)
                            if (track.album.isNotBlank() && track.album != "Single") put("album", track.album)
                            if (track.durationMs > 0L) put("duration", (track.durationMs / 1000L).toString())
                        },
                    )
                }
            }
            if (enabled.listenBrainz && creds.hasListenBrainz) {
                runCatching { listenBrainzSubmitNowPlaying(track) }
            }
        }
    }

    /** Records a finished listen; queues offline and flushes opportunistically. */
    suspend fun scrobble(track: Track, playedAtMs: Long, enabled: ScrobbleTargets) {
        if (!enabled.any) return
        val entry = ScrobbleQueueEntry(
            title = track.title,
            artist = track.artist,
            album = track.album.takeUnless { it.isBlank() || it == "Single" },
            durationMs = track.durationMs,
            timestampMs = playedAtMs / 1000L,
        )
        synchronized(lock) { enqueueLocked(entry) }
        flushQueue(enabled)
    }

    /** Retries every queued listen; entries submitted to at least one service are removed. */
    suspend fun flushQueue(enabled: ScrobbleTargets): Int = withContext(Dispatchers.IO) {
        if (!enabled.any) return@withContext 0
        val creds = credentials
        if (!creds.hasLastFm && !creds.hasListenBrainz) return@withContext 0
        val entries = synchronized(lock) {
            val all = readQueueLocked()
            if (all.isEmpty()) return@withContext 0
            all
        }
        var submitted = 0
        val remaining = mutableListOf<ScrobbleQueueEntry>()
        for (entry in entries) {
            var ok = false
            if (enabled.lastFm && creds.hasLastFm) {
                ok = runCatching {
                    val body = lastFmPost(
                        buildMap {
                            put("method", "track.scrobble")
                            put("artist", entry.artist)
                            put("track", entry.title)
                            put("timestamp", entry.timestampMs.toString())
                            put("api_key", LASTFM_API_KEY)
                            put("sk", creds.lastFmSessionKey)
                            put("chosenByUser", "1")
                            entry.album?.let { put("album", it) }
                            if (entry.durationMs > 0L) put("duration", (entry.durationMs / 1000L).toString())
                        },
                    )
                    body["scrobbles"]?.jsonObject?.get("@attr")?.jsonObject?.get("accepted")
                        ?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                }.getOrDefault(0) > 0
            }
            if (enabled.listenBrainz && creds.hasListenBrainz) {
                val lbOk = runCatching {
                    listenBrainzSubmit("single", entry, entry.timestampMs)
                }.isSuccess
                ok = ok || lbOk
            }
            if (ok) {
                submitted++
            } else {
                remaining.add(entry)
            }
        }
        synchronized(lock) {
            runCatching {
                queueFile.writeText(json.encodeToString(ScrobbleQueueFile(remaining.takeLast(MAX_QUEUE))))
            }
        }
        submitted
    }

    private fun lastFmPost(params: Map<String, String>): kotlinx.serialization.json.JsonObject {
        val signed = params + ("api_sig" to lastFmSignature(params)) + ("format" to "json")
        val form = FormBody.Builder().apply {
            signed.forEach { (k, v) -> add(k, v) }
        }.build()
        val request = Request.Builder()
            .url("https://ws.audioscrobbler.com/2.0/")
            .post(form)
            .build()
        AppHttpClient.client.newCall(request).execute().use { res ->
            val text = res.body?.string().orEmpty()
            val root = runCatching { json.parseToJsonElement(text).jsonObject }
                .getOrElse { error("Last.fm returned an invalid response (HTTP ${res.code})") }
            root["error"]?.let { err ->
                val message = root["message"]?.jsonPrimitive?.content ?: "Last.fm error $err"
                error(message)
            }
            return root
        }
    }

    private fun listenBrainzSubmit(
        listenType: String,
        metaTitle: String,
        metaArtist: String,
        metaAlbum: String?,
        metaDurationMs: Long,
        timestampSec: Long?,
    ): Boolean {
        val token = credentials.listenBrainzToken
        if (token.isBlank()) return false
        val payload = buildString {
            append("{\"listen_type\":\"").append(listenType).append("\",\"payload\":[{")
            if (timestampSec != null) append("\"listened_at\":").append(timestampSec).append(',')
            append("\"track_metadata\":{\"artist_name\":")
            append(json.encodeToString(metaArtist))
            append(",\"track_name\":")
            append(json.encodeToString(metaTitle))
            if (!metaAlbum.isNullOrBlank()) {
                append(",\"release_name\":").append(json.encodeToString(metaAlbum))
            }
            if (metaDurationMs > 0L) {
                append(",\"additional_info\":{\"duration_ms\":").append(metaDurationMs)
                append(",\"submission_client\":\"Utmusic\"}}")
            } else {
                append('}')
            }
            append("}]}")
        }
        val request = Request.Builder()
            .url("https://api.listenbrainz.org/1/submit-listens")
            .header("Authorization", "Token $token")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        AppHttpClient.client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) error("ListenBrainz rejected the listen (HTTP ${res.code})")
            val text = res.body?.string().orEmpty()
            val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            return root?.get("status")?.jsonPrimitive?.content == "ok"
        }
    }

    private fun listenBrainzSubmit(listenType: String, entry: ScrobbleQueueEntry, timestampSec: Long?): Boolean =
        listenBrainzSubmit(
            listenType = listenType,
            metaTitle = entry.title,
            metaArtist = entry.artist,
            metaAlbum = entry.album,
            metaDurationMs = entry.durationMs,
            timestampSec = timestampSec,
        )

    private fun listenBrainzSubmitNowPlaying(track: Track): Boolean = listenBrainzSubmit(
        listenType = "playing_now",
        metaTitle = track.title,
        metaArtist = track.artist,
        metaAlbum = track.album.takeUnless { it.isBlank() || it == "Single" },
        metaDurationMs = track.durationMs,
        timestampSec = null,
    )

    companion object {
        /**
         * Public FOSS client values, identical to the ones Metrolist ships so reproducible
         * F-Droid-style builds embed the same constants (see Metrolist's lastfm.properties).
         */
        const val LASTFM_API_KEY = "b78b45822bf96da886e41623cd85a280"
        const val LASTFM_SECRET = "2194dc94997f0d60e65266c8fb832095"
        private const val MAX_QUEUE = 200
    }
}

/** Which scrobble services are currently enabled in settings. */
data class ScrobbleTargets(
    val lastFm: Boolean = false,
    val listenBrainz: Boolean = false,
) {
    val any: Boolean get() = lastFm || listenBrainz
}
