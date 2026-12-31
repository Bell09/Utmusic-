package com.usic.player.data

import com.usic.player.model.Playlist
import com.usic.player.model.StoredState
import com.usic.player.model.Track

/**
 * Built-in smart playlists derived from local likes, history and play counts.
 * Inspired by Metrolist's smart playlists (GPL-3.0).
 */
object SmartPlaylists {
    private const val LIMIT = 200

    fun build(tracks: List<Track>, store: StoredState): List<Playlist> {
        val byId = tracks.associateBy { it.id }
        val likedById = store.likedTracks.associateBy { it.id }
        val liked = store.likedTrackIds.mapNotNull { byId[it] ?: likedById[it] }.distinctBy { it.id }.take(LIMIT)
        val history = store.playHistory.map { it.track }.distinctBy { it.id }.take(LIMIT)
        val mostPlayed = store.playCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { (id, _) -> byId[id] ?: likedById[id] ?: history.firstOrNull { it.id == id } }
            .distinctBy { it.id }
            .take(LIMIT)
        val recentlyAdded = store.localTracks.distinctBy { it.id }.take(LIMIT)
        return buildList {
            add(smart("smart-liked", "Liked Songs", "Every song you've liked", liked, "#fa2d48"))
            add(smart("smart-most-played", "Most Played", "Your most played tracks", mostPlayed, "#a855f7"))
            add(smart("smart-recent", "Recently Played", "Your latest listening history", history, "#38bdf8"))
            if (recentlyAdded.isNotEmpty()) {
                add(smart("smart-local", "Recently Imported", "Newest local files on this device", recentlyAdded, "#10b981"))
            }
        }
    }

    private fun smart(
        id: String,
        name: String,
        description: String,
        tracks: List<Track>,
        accent: String,
    ): Playlist = Playlist(
        id = id,
        name = name,
        description = description,
        trackIds = tracks.map { it.id },
        tracks = tracks,
        itemCount = tracks.size,
        accent = accent,
        accentSecondary = "#1e1b4b",
        source = "smart",
    )
}
