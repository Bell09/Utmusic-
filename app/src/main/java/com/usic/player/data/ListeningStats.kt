package com.usic.player.data

import com.usic.player.model.StoredState
import com.usic.player.model.Track

data class TrackPlayStat(val track: Track, val plays: Int)

data class ArtistPlayStat(val artist: String, val plays: Int)

data class ListeningStats(
    val totalTracks: Int,
    val totalArtists: Int,
    val totalAlbums: Int,
    val likedCount: Int,
    val playlistCount: Int,
    val localCount: Int,
    val totalPlays: Long,
    val totalListeningMs: Long,
    val topTracks: List<TrackPlayStat>,
    val topArtists: List<ArtistPlayStat>,
    val recentTracks: List<Track>,
)

/**
 * Local listening statistics computed from stored play history and play counts.
 * Inspired by Metrolist's Statistics screen (GPL-3.0).
 */
object ListeningStatsCalculator {
    fun compute(tracks: List<Track>, store: StoredState): ListeningStats {
        val byId = tracks.associateBy { it.id }
        val historyTracks = store.playHistory.map { it.track }
        fun findTrack(id: String): Track? = byId[id] ?: historyTracks.firstOrNull { it.id == id }
        val allTracks = (tracks + historyTracks).distinctBy { it.id }
        val totalPlays = store.playCounts.values.sumOf { it.toLong() }
        val totalListeningMs = store.playCounts.entries.sumOf { (id, count) ->
            val duration = findTrack(id)?.durationMs?.coerceIn(1_000L, 20 * 60_000L) ?: 0L
            duration * count.toLong()
        }
        val topTracks = store.playCounts.entries
            .mapNotNull { (id, count) -> findTrack(id)?.let { TrackPlayStat(it, count) } }
            .sortedWith(compareByDescending<TrackPlayStat> { it.plays }.thenBy { it.track.title })
            .take(5)
        val artistPlays = mutableMapOf<String, Long>()
        for ((id, count) in store.playCounts) {
            val track = findTrack(id) ?: continue
            val artist = track.artist.trim().ifBlank { "Unknown Artist" }
            artistPlays[artist] = (artistPlays[artist] ?: 0L) + count
        }
        val topArtists = artistPlays.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { ArtistPlayStat(it.key, it.value.toInt()) }
        val recentTracks = historyTracks.map { it.id }.distinct().take(10).mapNotNull { findTrack(it) }
        return ListeningStats(
            totalTracks = allTracks.size,
            totalArtists = allTracks.map { it.artist.trim().lowercase() }.filter { it.isNotBlank() }.distinct().size,
            totalAlbums = allTracks.map { it.album.trim().lowercase() }
                .filter { it.isNotBlank() && it != "single" }
                .distinct()
                .size,
            likedCount = store.likedTrackIds.size,
            playlistCount = store.playlists.size,
            localCount = store.localTracks.size,
            totalPlays = totalPlays,
            totalListeningMs = totalListeningMs,
            topTracks = topTracks,
            topArtists = topArtists,
            recentTracks = recentTracks,
        )
    }
}
