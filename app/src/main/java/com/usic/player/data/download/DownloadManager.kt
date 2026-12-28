package com.usic.player.data.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.usic.player.data.cache.AudioCacheManager
import com.usic.player.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class DownloadUiState(
    val queue: List<Track> = emptyList(),
    val activeTrackId: String? = null,
    val activeTitle: String? = null,
    val progress: Float = 0f,
    val lastError: String? = null,
    val downloadedIds: Set<String> = emptySet(),
    val downloadedTracks: List<Track> = emptyList(),
)

@Serializable
private data class DownloadQueueFile(
    val tracks: List<Track> = emptyList(),
)

/**
 * Persistent download queue and UI state shared by the in-app screens and
 * [AudioDownloadService]. The service owns the actual network work.
 */
class DownloadManager(
    private val context: Context,
    private val cache: AudioCacheManager,
) {
    private val appContext = context.applicationContext
    private val queueFile = File(appContext.filesDir, "download_queue_v1.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    private val _state = MutableStateFlow(DownloadUiState())
    val state: StateFlow<DownloadUiState> = _state.asStateFlow()

    init {
        runCatching {
            if (queueFile.exists()) {
                val loaded = json.decodeFromString<DownloadQueueFile>(queueFile.readText()).tracks
                _state.value = _state.value.copy(queue = loaded)
            }
        }
        refreshCacheState()
    }

    private fun persistLocked(queue: List<Track>) {
        runCatching {
            val tmp = File(appContext.filesDir, "download_queue_v1.json.tmp")
            tmp.writeText(json.encodeToString(DownloadQueueFile(queue)))
            if (!tmp.renameTo(queueFile)) {
                queueFile.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    fun refreshCacheState() {
        synchronized(lock) {
            val downloaded = cache.downloadedTracks()
            _state.value = _state.value.copy(
                downloadedIds = downloaded.map { it.id }.toSet(),
                downloadedTracks = downloaded,
            )
        }
    }

    fun enqueue(track: Track): Boolean {
        val shouldStart = synchronized(lock) {
            if (cache.findEntry(track.id)?.downloaded == true) return false
            val current = _state.value.queue
            if (current.any { it.id == track.id }) return false
            val next = current + track
            persistLocked(next)
            _state.value = _state.value.copy(queue = next, lastError = null)
            true
        }
        if (shouldStart) {
            runCatching {
                ContextCompat.startForegroundService(appContext, Intent(appContext, AudioDownloadService::class.java))
            }
        }
        return shouldStart
    }

    fun remove(trackId: String) {
        synchronized(lock) {
            val next = _state.value.queue.filterNot { it.id == trackId }
            persistLocked(next)
            _state.value = _state.value.copy(queue = next)
        }
    }

    fun clearQueue() {
        synchronized(lock) {
            persistLocked(emptyList())
            _state.value = _state.value.copy(queue = emptyList(), activeTrackId = null, activeTitle = null, progress = 0f)
        }
    }

    fun nextPending(): Track? = synchronized(lock) { _state.value.queue.firstOrNull() }

    fun pendingCount(): Int = synchronized(lock) { _state.value.queue.size }

    fun setActive(track: Track) {
        synchronized(lock) {
            _state.value = _state.value.copy(
                activeTrackId = track.id,
                activeTitle = track.title,
                progress = 0f,
                lastError = null,
            )
        }
    }

    fun setProgress(progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        synchronized(lock) {
            _state.value = _state.value.copy(progress = p)
        }
    }

    fun complete(track: Track) {
        synchronized(lock) {
            val next = _state.value.queue.filterNot { it.id == track.id }
            persistLocked(next)
            val downloaded = cache.downloadedTracks()
            _state.value = _state.value.copy(
                queue = next,
                activeTrackId = null,
                activeTitle = null,
                progress = 0f,
                downloadedIds = downloaded.map { it.id }.toSet(),
                downloadedTracks = downloaded,
            )
        }
    }

    fun fail(track: Track, message: String) {
        synchronized(lock) {
            val next = _state.value.queue.filterNot { it.id == track.id }
            persistLocked(next)
            _state.value = _state.value.copy(
                queue = next,
                activeTrackId = null,
                activeTitle = null,
                progress = 0f,
                lastError = "${track.title}: $message",
            )
        }
    }

    fun refreshAfterDelete() {
        refreshCacheState()
    }
}
