package com.usic.player.data.ytm

import com.metrolist.innertubex.sabr.SabrBootstrap
import com.metrolist.innertubex.sabr.SabrChunk
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import kotlinx.coroutines.flow.Flow

enum class YtmSearchFilter(val label: String, val innerTubeParams: String?) {
    ALL("All", null),
    SONGS("Songs", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"),
    VIDEOS("Videos", "EgWKAQIQAWoKEAMQBBAJEAoQBQ%3D%3D"),
    ARTISTS("Artists", "EgWKAQIgAWoKEAMQBBAJEAoQBQ%3D%3D"),
    ALBUMS("Albums", "EgWKAQIYAWoKEAMQBBAJEAoQBQ%3D%3D"),
    PLAYLISTS("Playlists", "EgWKAQIoAWoKEAMQBBAJEAoQBQ%3D%3D"),
}

data class YtmArtistItem(
    val browseId: String,
    val name: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
)

data class YtmAlbumItem(
    val browseId: String,
    val title: String,
    val artist: String = "",
    val year: String = "",
    val artworkUrl: String? = null,
)

data class YtmSearchResults(
    val songs: List<Track> = emptyList(),
    val videos: List<Track> = emptyList(),
    val artists: List<YtmArtistItem> = emptyList(),
    val albums: List<YtmAlbumItem> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val error: String? = null,
) {
    fun isEmpty(): Boolean =
        songs.isEmpty() && videos.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
}

data class YtmBrowseDetail(
    val browseId: String,
    val title: String,
    val subtitle: String = "",
    val description: String = "",
    val artworkUrl: String? = null,
    val tracks: List<Track> = emptyList(),
    val albums: List<YtmAlbumItem> = emptyList(),
    val singles: List<YtmAlbumItem> = emptyList(),
    val kind: String = "collection", // "artist", "album", "playlist"
)

data class YtmShelf(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val albums: List<YtmAlbumItem> = emptyList(),
    val artists: List<YtmArtistItem> = emptyList(),
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && playlists.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

data class YtmMoodCategory(
    val label: String,
    val params: String,
    val browseId: String = "FEmusic_moods_and_genres_category",
    val colorHex: String = "#fa2d48",
)

data class YtmHomeData(
    val quickPicks: List<Track> = emptyList(),
    val trending: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val shelves: List<YtmShelf> = emptyList(),
    val error: String? = null,
)

data class ExploreChartCountry(
    val code: String,
    val name: String,
    val badge: String,
)

val EXPLORE_CHART_COUNTRIES: List<ExploreChartCountry> = listOf(
    ExploreChartCountry("ZZ", "Global", "GL"),
    ExploreChartCountry("US", "United States", "US"),
    ExploreChartCountry("PH", "Philippines", "PH"),
    ExploreChartCountry("JP", "Japan", "JP"),
    ExploreChartCountry("KR", "South Korea", "KR"),
    ExploreChartCountry("GB", "United Kingdom", "UK"),
    ExploreChartCountry("CA", "Canada", "CA"),
    ExploreChartCountry("AU", "Australia", "AU"),
    ExploreChartCountry("BR", "Brazil", "BR"),
    ExploreChartCountry("DE", "Germany", "DE"),
    ExploreChartCountry("FR", "France", "FR"),
    ExploreChartCountry("IN", "India", "IN"),
    ExploreChartCountry("ID", "Indonesia", "ID"),
    ExploreChartCountry("MX", "Mexico", "MX"),
    ExploreChartCountry("ES", "Spain", "ES"),
    ExploreChartCountry("IT", "Italy", "IT"),
    ExploreChartCountry("TW", "Taiwan", "TW"),
    ExploreChartCountry("TH", "Thailand", "TH"),
)

fun findExploreCountry(code: String): ExploreChartCountry =
    EXPLORE_CHART_COUNTRIES.firstOrNull { it.code.equals(code, ignoreCase = true) }
        ?: EXPLORE_CHART_COUNTRIES.first()

data class TimeOfDayMix(
    val slotKey: String,
    val title: String,
    val subtitle: String,
    val moodLabel: String,
    val tracks: List<Track> = emptyList(),
)

data class SimilarToSeed(
    val id: String,
    val label: String,
    val subtitle: String,
    val videoId: String,
    val artistName: String = "",
    val artworkUrl: String? = null,
)

data class SimilarToShelfState(
    val seed: SimilarToSeed? = null,
    val candidates: List<SimilarToSeed> = emptyList(),
    val shelves: List<YtmShelf> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

data class YtmExploreData(
    val countryCode: String = "ZZ",
    val shelves: List<YtmShelf> = emptyList(),
    val chartShelves: List<YtmShelf> = emptyList(),
    val moodCategories: List<YtmMoodCategory> = emptyList(),
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val albums: List<YtmAlbumItem> = emptyList(),
    val artists: List<YtmArtistItem> = emptyList(),
    val error: String? = null,
)

data class YtmLibraryData(
    val playlists: List<Playlist> = emptyList(),
    val likedSongs: List<Track> = emptyList(),
    val artists: List<YtmArtistItem> = emptyList(),
    val albums: List<YtmAlbumItem> = emptyList(),
    val lastSyncedMs: Long = 0L,
    val authExpired: Boolean = false,
    val error: String? = null,
)

enum class StreamTransport {
    /** Plain HTTP progressive media file. */
    PROGRESSIVE,

    /** HTTP media read through bounded Range requests. */
    BOUNDED_RANGE,

    /** HLS playlist + segments played through Media3's HLS source. */
    HLS,

    /** InnerTubeX SABR adaptive audio transport. */
    SABR,
}

/**
 * Everything the playback engine needs to open a SABR stream. [chunkFlow] builds a fresh
 * [SabrChunk] flow for each seek/restart using the shared InnerTubeX HTTP client.
 */
class SabrStreamHandle(
    val bootstrap: SabrBootstrap,
    val tokenSupplier: (suspend () -> ByteArray?)?,
    val chunkFlow: (initialPlayerTimeMs: Long, playbackPositionMs: () -> Long) -> Flow<SabrChunk>,
) {
    override fun toString(): String =
        "SabrStreamHandle(videoId=${bootstrap.videoId}, contentLengthBytes=${bootstrap.contentLengthBytes})"
}

data class ResolvedStream(
    val videoId: String,
    val audioUrl: String,
    val mimeType: String,
    val bitrateBps: Int,
    val durationMs: Long,
    val expiresAtMs: Long,
    val clientUsed: String,
    val qualityLabel: String,
    val requestHeaders: Map<String, String> = emptyMap(),
    /** Non-null when the CDN requires bounded Range requests of at most this size. */
    val rangeChunkBytes: Long? = null,
    val contentLength: Long? = null,
    val transport: StreamTransport = StreamTransport.PROGRESSIVE,
    val profileId: String = "",
    val sabr: SabrStreamHandle? = null,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis(), safetyMarginMs: Long = 5 * 60_000L): Boolean =
        expiresAtMs > 0L && nowMs >= (expiresAtMs - safetyMarginMs)

    /** Redacted to avoid logging signed googlevideo URLs containing session parameters. */
    override fun toString(): String =
        "ResolvedStream(videoId=$videoId, mimeType=$mimeType, transport=$transport, bitrateBps=$bitrateBps, " +
            "clientUsed=$clientUsed, expiresAtMs=$expiresAtMs)"
}

sealed interface StreamResolutionResult {
    data class Success(val stream: ResolvedStream) : StreamResolutionResult
    data class Error(
        val reason: String,
        val userMessage: String,
        val requiresAuth: Boolean = false,
        val retryable: Boolean = false,
    ) : StreamResolutionResult
}

sealed interface AccountVerifyOutcome {
    data class Valid(val profile: YtmAccountProfile) : AccountVerifyOutcome
    data class Rejected(val reason: String, val code: Int = 401) : AccountVerifyOutcome
    data class TransientFailure(val message: String, val cause: Throwable? = null) : AccountVerifyOutcome
}
