package com.usic.player.data

import com.usic.player.data.ytm.SimilarToSeed
import com.usic.player.data.ytm.TimeOfDayMix
import com.usic.player.model.MoodId
import com.usic.player.model.StoredState
import com.usic.player.model.Track
import java.util.Calendar

/**
 * Pure Kotlin builder for time-of-day personal vibe mixes and "Similar to" discovery seeds
 * derived from listening history, likes, play counts, and catalog fallbacks.
 */
object DiscoveryMixBuilder {
    private data class TimeWindowSpec(
        val slotKey: String,
        val title: String,
        val subtitle: String,
        val moodLabel: String,
        val targetMoods: Set<MoodId>,
        val keywords: List<String>,
    )

    private fun specForHour(hourOfDay: Int): TimeWindowSpec {
        val h = ((hourOfDay % 24) + 24) % 24
        return when (h) {
            in 5..11 -> TimeWindowSpec(
                slotKey = "morning",
                title = "Morning Boost",
                subtitle = "Bright picks to start your day",
                moodLabel = "Energize",
                targetMoods = setOf(MoodId.ENERGIZE, MoodId.FEEL_GOOD),
                keywords = listOf("morning", "sun", "shine", "bright", "good", "day", "happy", "wake"),
            )
            in 12..16 -> TimeWindowSpec(
                slotKey = "afternoon",
                title = "Afternoon Flow",
                subtitle = "Steady rhythm for your midday",
                moodLabel = "Feel good",
                targetMoods = setOf(MoodId.FEEL_GOOD, MoodId.WORKOUT, MoodId.ENERGIZE),
                keywords = listOf("flow", "run", "move", "focus", "gold", "beat", "groove"),
            )
            in 17..21 -> TimeWindowSpec(
                slotKey = "evening",
                title = "Evening Unwind",
                subtitle = "Warm grooves as the day slows down",
                moodLabel = "Relax",
                targetMoods = setOf(MoodId.RELAX, MoodId.FEEL_GOOD),
                keywords = listOf("evening", "sunset", "chill", "slow", "warm", "easy", "soft"),
            )
            else -> TimeWindowSpec(
                slotKey = "late_night",
                title = "Late Night Drive",
                subtitle = "Deep cuts & atmospheric midnight vibes",
                moodLabel = "Sleep",
                targetMoods = setOf(MoodId.RELAX, MoodId.AUTOPLAY),
                keywords = listOf("night", "midnight", "moon", "dark", "dream", "sleep", "drive", "fade"),
            )
        }
    }

    fun currentHourOfDay(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    fun buildTimeOfDayMix(
        hourOfDay: Int = currentHourOfDay(),
        store: StoredState,
        candidatePool: List<Track>,
        maxTracks: Int = 16,
    ): TimeOfDayMix {
        val spec = specForHour(hourOfDay)
        val likedIds = store.likedTrackIds.toSet()
        val historyTracks = store.playHistory.map { it.track }
        val poolById = (candidatePool + store.likedTracks + historyTracks + store.localTracks)
            .associateBy { it.id }
        val mostPlayed = store.playCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { (id, _) -> poolById[id] }

        val combined = ContentFilter.apply(
            (store.likedTracks + historyTracks + mostPlayed + candidatePool + store.localTracks)
                .distinctBy { it.youtubeVideoId ?: it.id },
            store,
        )

        fun score(track: Track): Int {
            var points = 0
            if (track.moods.any { it in spec.targetMoods }) points += 40
            val hay = "${track.title} ${track.album} ${track.genre}".lowercase()
            if (spec.keywords.any { hay.contains(it) }) points += 25
            if (track.id in likedIds) points += 18
            val plays = store.playCounts[track.id] ?: 0
            if (plays > 0) points += minOf(15, plays * 3)
            return points
        }

        val ranked = combined
            .mapIndexed { idx, track -> Triple(track, score(track), idx) }
            .sortedWith(compareByDescending<Triple<Track, Int, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
            .take(maxTracks.coerceAtLeast(1))

        return TimeOfDayMix(
            slotKey = spec.slotKey,
            title = spec.title,
            subtitle = spec.subtitle,
            moodLabel = spec.moodLabel,
            tracks = ranked,
        )
    }

    fun buildSimilarToSeeds(
        currentTrack: Track?,
        store: StoredState,
        fallbackTracks: List<Track>,
        maxSeeds: Int = 8,
    ): List<SimilarToSeed> {
        val byId = (fallbackTracks + store.likedTracks + store.playHistory.map { it.track })
            .associateBy { it.id }
        val mostPlayed = store.playCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { (id, _) -> byId[id] }

        val orderedCandidates = ContentFilter.apply(
            buildList {
                if (currentTrack != null) add(currentTrack)
                addAll(store.playHistory.map { it.track })
                addAll(store.likedTracks)
                addAll(mostPlayed)
                addAll(fallbackTracks)
            }.distinctBy { it.youtubeVideoId ?: it.id },
            store,
        )

        val seeds = mutableListOf<SimilarToSeed>()
        val seenVideoIds = HashSet<String>()
        val seenArtists = HashSet<String>()

        // Pass 1: unique artists for rich variety when switching seeds
        for (track in orderedCandidates) {
            val videoId = track.youtubeVideoId?.trim().takeIf { !it.isNullOrEmpty() } ?: continue
            if (videoId in seenVideoIds) continue
            val cleanArtist = track.artist.trim()
            val normArtist = cleanArtist.lowercase()
            if (normArtist.isNotEmpty() && normArtist != "youtube music" && !seenArtists.add(normArtist)) {
                continue
            }
            seenVideoIds.add(videoId)
            seeds += toSeed(track, videoId, cleanArtist)
            if (seeds.size >= maxSeeds) return seeds
        }

        // Pass 2: allow additional tracks if fewer unique artists were available
        if (seeds.size < maxSeeds) {
            for (track in orderedCandidates) {
                val videoId = track.youtubeVideoId?.trim().takeIf { !it.isNullOrEmpty() } ?: continue
                if (!seenVideoIds.add(videoId)) continue
                seeds += toSeed(track, videoId, track.artist.trim())
                if (seeds.size >= maxSeeds) break
            }
        }
        return seeds
    }

    private fun toSeed(track: Track, videoId: String, cleanArtist: String): SimilarToSeed {
        val hasArtist = cleanArtist.isNotBlank() &&
            !cleanArtist.equals("YouTube Music", ignoreCase = true) &&
            !cleanArtist.equals("Unknown Artist", ignoreCase = true)
        return if (hasArtist) {
            SimilarToSeed(
                id = "seed_$videoId",
                label = "Similar to $cleanArtist",
                subtitle = "Based on ${track.title}",
                videoId = videoId,
                artistName = cleanArtist,
                artworkUrl = track.artworkUrl,
            )
        } else {
            SimilarToSeed(
                id = "seed_$videoId",
                label = "More like ${track.title}",
                subtitle = "Recommended from your listening",
                videoId = videoId,
                artistName = cleanArtist,
                artworkUrl = track.artworkUrl,
            )
        }
    }
}
