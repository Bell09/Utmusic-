package com.usic.player.model

import android.os.Build
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
enum class ThemeMode { DARK, LIGHT, VIBRANT }

@Serializable
enum class AppStyle { GLASS, FROST, SOLID }

@Serializable
enum class PlayerLayout { YT_MUSIC, APPLE_MUSIC, MATERIAL_YOU }

@Serializable
enum class ProgressBarStyle { GLOW, PLAIN, SQUIGGLE }

@Serializable
enum class MiniPlayerShape { SQUARED, CIRCULAR }

@Serializable
enum class DialTileStyle { EDGE, GLASS, NONE }

@Serializable
enum class QuickThemeId { DEFAULT, APPLE, GOOGLE, CUSTOM }

@Serializable
enum class AppFont(val label: String) {
    ALLO("Allo"),
}

@Serializable(with = BackgroundMotionSerializer::class)
enum class BackgroundMotion { LIQUID, VIBRANT }

object BackgroundMotionSerializer : kotlinx.serialization.KSerializer<BackgroundMotion> {
    override val descriptor = kotlinx.serialization.descriptors.PrimitiveSerialDescriptor(
        "BackgroundMotion",
        kotlinx.serialization.descriptors.PrimitiveKind.STRING,
    )
    override fun serialize(encoder: kotlinx.serialization.encoding.Encoder, value: BackgroundMotion) {
        encoder.encodeString(value.name)
    }
    override fun deserialize(decoder: kotlinx.serialization.encoding.Decoder): BackgroundMotion {
        return when (decoder.decodeString().uppercase()) {
            "VIBRANT" -> BackgroundMotion.VIBRANT
            else -> BackgroundMotion.LIQUID
        }
    }
}

enum class NavTab { HOME, LIBRARY, SEARCH, SETTINGS }

enum class RailSection { QUICK_PICKS, PLAYLISTS, ARTISTS, LIBRARY, SEARCH, SETTINGS }

enum class LibTab { SONGS, PLAYLISTS, ARTISTS, ALBUMS, LIKED, LOCAL, HISTORY, DOWNLOADS }

@Serializable
enum class MoodId(val label: String, val colorHex: String) {
    ALL("All", "#fa2d48"),
    WORKOUT("Workout", "#f97316"),
    ENERGIZE("Energize", "#eab308"),
    FEEL_GOOD("Feel good", "#10b981"),
    RELAX("Relax", "#38bdf8"),
    AUTOPLAY("Autoplay", "#a855f7"),
}

@Serializable
enum class RepeatMode { OFF, ALL, ONE }

@Serializable
enum class EqualizerMode { DYNAMIC, MANUAL }

@Serializable
enum class AudioQualityPreference(val label: String) {
    AUTO("Auto"),
    HIGH("High"),
    LOW("Low"),
}

@Serializable
enum class CrossfadeCurve(val label: String, val subtitle: String) {
    EQUAL_POWER("Equal power", "Constant perceived loudness across tracks"),
    SMOOTH("Smooth curve", "Gentle start and finish with a soft middle"),
    LINEAR("Linear", "Even straight fade out and fade in"),
}

@Serializable
enum class LyricsTextSize(val label: String) {
    SMALL("Small"),
    MEDIUM("Medium"),
    LARGE("Large"),
    XLARGE("Extra Large"),
}

@Serializable
enum class LyricsAlignment(val label: String) {
    START("Left"),
    CENTER("Center"),
    END("Right"),
}

@Serializable
enum class TrackSource { YOUTUBE, PODCAST, LOCAL }

@Serializable
data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val syllables: List<LyricWord> = emptyList(),
)

@Serializable
data class LyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val backgroundText: String? = null,
    // Singer/agent identifier from synced lyrics (duet, group/choir, backing vocals).
    val agent: String? = null,
)

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "Single",
    val year: Int = 2025,
    val durationMs: Long = 180_000L,
    val moods: List<MoodId> = listOf(MoodId.AUTOPLAY),
    val genre: String = "Music",
    val accent: String = "#fa2d48",
    val accentSecondary: String = "#8f1d4e",
    val artworkUrl: String? = null,
    val audioUrl: String? = null,
    val youtubeVideoId: String? = null,
    val source: TrackSource = TrackSource.YOUTUBE,
    val isLocal: Boolean = false,
    val isPodcastEpisode: Boolean = false,
    val isExplicit: Boolean = false,
    val qualityLabel: String = "High Quality",
    val sizeBytes: Long = 0L,
)

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val trackIds: List<String> = emptyList(),
    val tracks: List<Track> = emptyList(),
    val itemCount: Int? = null,
    val artworkUrl: String? = null,
    val accent: String = "#fa2d48",
    val accentSecondary: String = "#8f1d4e",
    val createdAt: Long = System.currentTimeMillis(),
    val source: String = "local",
)

@Serializable
data class ArtistSummary(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
)

@Serializable
data class AudioFx(
    val speed: Float = 1f,
    val pitchShift: Boolean = false,
    val reverb: Int = 0,     // 0..100 step 10
    val muffle: Int = 0,     // 0..100 step 10
    val circle: Int = 0,     // 0..100 step 20 (8D spatial orbit)
) {
    fun isNormal(): Boolean =
        abs(speed - 1f) < 0.001f && !pitchShift && reverb == 0 && muffle == 0 && circle == 0
}

@Serializable
data class EqSettings(
    val enabled: Boolean = false,
    val mode: EqualizerMode = EqualizerMode.DYNAMIC,
    val preset: String = "Flat",
    val bands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val toneX: Float = 0f,
    val toneY: Float = 0f,
    val focused: Boolean = false,
    val balance: Float = 0f,
)

@Serializable
data class AppSettingsState(
    val quickTheme: QuickThemeId = QuickThemeId.DEFAULT,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val appStyle: AppStyle = AppStyle.FROST,
    val playerLayout: PlayerLayout = PlayerLayout.YT_MUSIC,
    val progressBarStyle: ProgressBarStyle = ProgressBarStyle.GLOW,
    val miniPlayerShape: MiniPlayerShape = MiniPlayerShape.SQUARED,
    val dialTileStyle: DialTileStyle = DialTileStyle.EDGE,
    val appFont: AppFont = AppFont.ALLO,
    val fontScale: Float = 1.0f,
    val fontWeightOffset: Int = 0,
    val fontRoundness: Int = 50,
    val fontOpticalSize: Int = 21,
    val accentColor: String = "#fa2d48",
    // Material You: accent follows the system wallpaper palette, like Metrolist dynamic color.
    val materialYou: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    val ambientBackground: Boolean = true,
    val ambientFollowsArtwork: Boolean = true,
    val backgroundMotion: BackgroundMotion = BackgroundMotion.LIQUID,
    val dialColumns: Int = 3,
    val audioFxChain: Boolean = false,
    // Phase A: offline-first mode
    val offlineMode: Boolean = false,
    // Phase B: playback recovery and integrations
    val resumePlaybackOnReopen: Boolean = false,
    val autoSkipOnError: Boolean = false,
    val scrobbleEnabled: Boolean = false,
    val listenBrainzEnabled: Boolean = false,
    val lastFmUsername: String = "",
    // Phase C: audio cache and downloads
    val audioCacheEnabled: Boolean = true,
    val audioCacheLimitMb: Int = 512,
    val downloadWifiOnly: Boolean = false,
    // Phase D: DSP and transitions
    val volumeNormalization: Boolean = false,
    val skipSilence: Boolean = false,
    val gaplessPlayback: Boolean = true,
    val crossfadeMs: Int = 0,
    val crossfadeCurve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER,
    val crossfadeOnSkip: Boolean = false,
    // Metrolist-inspired playback, content filters and lyrics controls
    val sponsorBlockEnabled: Boolean = false,
    val sponsorBlockCategories: List<String> = listOf("sponsor", "selfpromo", "interaction"),
    val rydEnabled: Boolean = true,
    val spreadShuffle: Boolean = true,
    val pauseOnMute: Boolean = true,
    val audioQuality: AudioQualityPreference = AudioQualityPreference.AUTO,
    val contentFilterExplicit: Boolean = false,
    val contentFilterShort: Boolean = false,
    val contentFilterMinDurationSec: Int = 45,
    val lyricsTextSize: LyricsTextSize = LyricsTextSize.XLARGE,
    val lyricsAlignment: LyricsAlignment = LyricsAlignment.CENTER,
    // Metrolist "Align lyrics by singer": per-line left/right/center placement from agent tags.
    val respectAgentPositioning: Boolean = true,
    val lyricsAutoScroll: Boolean = true,
    val lyricsAnimationStyle: String = "APPLE",
    val lyricsTextZoom: Float = 1f,
    val lyricsTextSizeSp: Float = 35f,
    val lyricsLineSpacing: Float = 1.8f,
    val lyricsKeepScreenOn: Boolean = true,
    val lyricsRomanize: Boolean = false,
    val lyricsTranslationLanguage: String = "",
    val lyricsTextPosition: String = "CENTER",
    val lyricsClickToSeek: Boolean = true,
    val lyricsProgressiveBlur: Boolean = true,
    val lyricsShowTranslations: Boolean = true,
    val lyricsShowBackgroundLines: Boolean = false,
    val exploreCountryCode: String = "ZZ",
)

@Serializable
data class AuthUser(
    val uid: String,
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val isGuest: Boolean = false,
)

@Serializable
data class PlayHistoryEntry(
    val track: Track,
    val playedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class StoredState(
    val settings: AppSettingsState = AppSettingsState(),
    val likedTrackIds: List<String> = emptyList(),
    val likedTracks: List<Track> = emptyList(),
    val speedDialIds: List<String> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val hiddenArtists: List<String> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val trackFx: Map<String, AudioFx> = emptyMap(),
    val globalFx: AudioFx = AudioFx(),
    val eq: EqSettings = EqSettings(),
    val localTracks: List<Track> = emptyList(),
    val playHistory: List<PlayHistoryEntry> = emptyList(),
    val playCounts: Map<String, Int> = emptyMap(),
    val blockedTrackIds: List<String> = emptyList(),
    val blockedArtists: List<String> = emptyList(),
    val bookmarkedArtists: List<ArtistSummary> = emptyList(),
)

val CROSSFADE_PRESETS_MS = listOf(0, 2000, 4000, 6000, 8000, 12000)

val EQ_FREQUENCIES = listOf(60, 170, 400, 1000, 2400, 6000, 14000)
val EQ_LABELS = listOf("60Hz", "170Hz", "400Hz", "1kHz", "2.4kHz", "6kHz", "14kHz")

val EQ_PRESETS: Map<String, List<Float>> = linkedMapOf(
    "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f),
    "Bass Boost" to listOf(6.5f, 5f, 2.5f, 0f, 0.5f, 1.5f, 2f),
    "Vocal" to listOf(-2f, -1f, 1.5f, 4.5f, 4f, 1.5f, -1f),
    "Treble" to listOf(-1f, -0.5f, 0f, 1f, 3.5f, 5.5f, 6.5f),
    "Rock" to listOf(4.5f, 3f, 0.5f, -1.5f, 1f, 3.5f, 4.5f),
    "Pop" to listOf(-1f, 1.5f, 3.5f, 4f, 2f, 0f, 1.5f),
    "Hip-Hop" to listOf(6f, 4.5f, 1f, 0f, -1f, 1.5f, 3f),
    "Electronic" to listOf(5f, 4f, 0f, -1.5f, 1.5f, 4f, 5f),
    "Jazz" to listOf(3f, 2f, 0.5f, 1.5f, -1f, 1.5f, 3f),
    "Classical" to listOf(3.5f, 2.5f, 1f, 0f, 1f, 2.5f, 3.5f),
    "Late Night" to listOf(3f, 2f, 0.5f, -1f, 0.5f, 2f, 1.5f),
    "Acoustic" to listOf(2.5f, 1.5f, 0.5f, 1.5f, 2.5f, 2f, 1.5f),
)

data class AccentSwatch(val name: String, val hex: String)

val ACCENT_SWATCHES = listOf(
    AccentSwatch("Utmusic Red", "#fa2d48"),
    AccentSwatch("Sunset", "#f97316"),
    AccentSwatch("Emerald", "#10b981"),
    AccentSwatch("Sky", "#38bdf8"),
    AccentSwatch("Cobalt", "#3b82f6"),
    AccentSwatch("Violet", "#a855f7"),
    AccentSwatch("Rose", "#ec4899"),
    AccentSwatch("Amber", "#eab308"),
)

val TRACK_PALETTES = listOf(
    "#fa2d48" to "#8f1d4e",
    "#38bdf8" to "#312e81",
    "#f97316" to "#dc2626",
    "#10b981" to "#0f766e",
    "#a855f7" to "#4c1d95",
    "#2563eb" to "#1e3a8a",
    "#eab308" to "#b45309",
    "#ec4899" to "#6d28d9",
)

fun pickPalette(seed: String): Pair<String, String> {
    var hash = 0
    for (ch in seed) {
        hash = (hash * 31 + ch.code)
    }
    return TRACK_PALETTES[abs(hash) % TRACK_PALETTES.size]
}

fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}

fun formatSpeed(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return if (abs(rounded - rounded.roundToInt()) < 0.001f) {
        "${rounded.roundToInt()}x"
    } else {
        String.format("%.1fx", rounded)
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
    else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
}

fun applyQuickThemePreset(current: AppSettingsState, preset: QuickThemeId): AppSettingsState =
    when (preset) {
        QuickThemeId.DEFAULT -> current.copy(
            quickTheme = QuickThemeId.DEFAULT,
            themeMode = ThemeMode.DARK,
            appStyle = AppStyle.FROST,
            materialYou = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            ambientBackground = true,
            ambientFollowsArtwork = true,
            progressBarStyle = ProgressBarStyle.GLOW,
            miniPlayerShape = MiniPlayerShape.SQUARED,
            dialTileStyle = DialTileStyle.EDGE,
            playerLayout = PlayerLayout.YT_MUSIC,
        )
        QuickThemeId.APPLE -> current.copy(
            quickTheme = QuickThemeId.APPLE,
            themeMode = ThemeMode.DARK,
            appStyle = AppStyle.GLASS,
            materialYou = false,
            ambientBackground = false,
            ambientFollowsArtwork = true,
            progressBarStyle = ProgressBarStyle.PLAIN,
            miniPlayerShape = MiniPlayerShape.CIRCULAR,
            dialTileStyle = DialTileStyle.GLASS,
            playerLayout = PlayerLayout.APPLE_MUSIC,
        )
        QuickThemeId.GOOGLE -> current.copy(
            quickTheme = QuickThemeId.GOOGLE,
            themeMode = ThemeMode.VIBRANT,
            appStyle = AppStyle.SOLID,
            materialYou = false,
            ambientBackground = false,
            ambientFollowsArtwork = true,
            progressBarStyle = ProgressBarStyle.SQUIGGLE,
            miniPlayerShape = MiniPlayerShape.CIRCULAR,
            dialTileStyle = DialTileStyle.NONE,
            playerLayout = PlayerLayout.MATERIAL_YOU,
        )
        QuickThemeId.CUSTOM -> current.copy(quickTheme = QuickThemeId.CUSTOM)
    }
