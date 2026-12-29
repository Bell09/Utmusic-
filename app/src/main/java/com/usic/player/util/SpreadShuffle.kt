package com.usic.player.util

import com.usic.player.model.Track
import kotlin.random.Random

/**
 * Spread shuffle: keeps songs by the same artist or album apart in shuffled queues.
 * Adapted from Metrolist shared/playback/SpreadShuffle.kt (GPL-3.0).
 */
object SpreadShuffle {
    fun spread(tracks: List<Track>, anchorId: String? = null, random: Random = Random.Default): List<Track> {
        if (tracks.size < 2) return tracks
        val current = tracks.firstOrNull { it.id == anchorId }
        val rest = tracks.filterNot { it.id == anchorId }
        if (rest.size < 2) return tracks
        val order = buildOrder(rest, random)
        val separated = separate(order, current, random)
        return if (current != null) listOf(current) + separated else separated
    }

    private fun buildOrder(items: List<Track>, random: Random): List<Track> {
        val byArtist = items.groupBy { it.artist.trim().lowercase().ifBlank { it.id } }
        if (byArtist.size <= 1) return items.groupBy { it.album.trim().lowercase().ifBlank { it.id } }
            .values.flatMap { it.shuffled(random) }.shuffled(random)
        return byArtist.values
            .flatMap { group ->
                val ordered = if (group.size <= 1) group else group.groupBy { it.album.lowercase() }.values.flatMap { it.shuffled(random) }
                val offset = random.nextDouble()
                ordered.mapIndexed { idx, track -> track to ((idx + offset) / ordered.size) % 1.0 }
            }
            .sortedBy { it.second }
            .map { it.first }
    }

    private fun separate(items: List<Track>, anchor: Track?, random: Random): List<Track> {
        if (items.size < 2) return items
        val mutable = items.toMutableList()
        val counts = items.groupingBy { it.artist.lowercase() }.eachCount()
        val albumCounts = items.groupingBy { it.album.lowercase() }.eachCount()
        var prev = anchor
        for (i in mutable.indices) {
            val cur = mutable[i]
            val previous = prev
            if (previous != null && related(previous, cur, counts, albumCounts, mutable.size)) {
                val swapIdx = (i + 1 until minOf(i + 17, mutable.size))
                    .firstOrNull { j ->
                        val candidate = mutable[j]
                        val next = mutable.getOrNull(j + 1)
                        !related(previous, candidate, counts, albumCounts, mutable.size) &&
                            (next == null || !related(candidate, next, counts, albumCounts, mutable.size))
                    } ?: i
                if (swapIdx != i) {
                    val tmp = mutable[i]
                    mutable[i] = mutable[swapIdx]
                    mutable[swapIdx] = tmp
                }
            }
            prev = mutable[i]
        }
        return mutable
    }

    private fun related(a: Track, b: Track, artistCounts: Map<String, Int>, albumCounts: Map<String, Int>, size: Int): Boolean {
        if (a.id == b.id) return true
        val artist = a.artist.lowercase()
        if (artist.isNotBlank() && artist == b.artist.lowercase() && (artistCounts[artist] ?: 0) * 2 <= size) return true
        val album = a.album.lowercase()
        return album.isNotBlank() && album == b.album.lowercase() && (albumCounts[album] ?: 0) * 2 <= size
    }
}
