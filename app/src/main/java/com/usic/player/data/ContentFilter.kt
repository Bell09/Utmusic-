package com.usic.player.data

import com.usic.player.model.StoredState
import com.usic.player.model.Track

/**
 * Content filtering and blocklist helpers. Inspired by Metrolist's content
 * filters and blocked tracks/artists (GPL-3.0, https://github.com/MetrolistGroup/Metrolist).
 */
object ContentFilter {
    private val explicitTitleRegex = Regex(
        pattern = """[\(\[]\s*explicit\s*[\)\]]|explicit\s+version""",
        option = RegexOption.IGNORE_CASE,
    )

    fun isExplicit(track: Track): Boolean =
        track.isExplicit || explicitTitleRegex.containsMatchIn(track.title)

    fun apply(tracks: List<Track>, store: StoredState): List<Track> {
        if (tracks.isEmpty()) return tracks
        val blockedIds = store.blockedTrackIds.toSet()
        val blockedArtists = store.blockedArtists
        val settings = store.settings
        val minDurationMs = settings.contentFilterMinDurationSec.coerceAtLeast(1) * 1_000L
        return tracks.filter { track ->
            if (track.id in blockedIds) return@filter false
            if (blockedArtists.any { it.equals(track.artist.trim(), ignoreCase = true) }) return@filter false
            if (settings.contentFilterExplicit && isExplicit(track)) return@filter false
            if (settings.contentFilterShort && track.durationMs in 1 until minDurationMs) return@filter false
            true
        }
    }
}
