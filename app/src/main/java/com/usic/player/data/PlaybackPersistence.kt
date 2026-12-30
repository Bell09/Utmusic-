package com.usic.player.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.usic.player.model.RepeatMode
import com.usic.player.model.Track
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PlaybackSnapshot(
    val queue: List<Track> = emptyList(),
    val currentTrackId: String? = null,
    val positionMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val wasPlaying: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

private val Context.playbackDataStore by preferencesDataStore(name = "usic_playback_v1")

/**
 * Small, separate DataStore for the live queue/position checkpoint. It is intentionally
 * outside StoredState so four-second position writes never rewrite library JSON or backups.
 */
class PlaybackSnapshotStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val key = stringPreferencesKey("playback_snapshot_v1")

    suspend fun load(): PlaybackSnapshot? {
        return try {
            val raw = context.playbackDataStore.data.first()[key] ?: return null
            json.decodeFromString<PlaybackSnapshot>(raw)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun save(snapshot: PlaybackSnapshot) {
        runCatching {
            context.playbackDataStore.edit { prefs ->
                prefs[key] = json.encodeToString(snapshot)
            }
        }
    }

    suspend fun clear() {
        runCatching {
            context.playbackDataStore.edit { prefs -> prefs.remove(key) }
        }
    }
}
