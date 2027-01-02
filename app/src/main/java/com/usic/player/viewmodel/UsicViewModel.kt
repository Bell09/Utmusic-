package com.usic.player.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.CookieManager
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.innertubex.extraction.AudioQuality
import com.usic.player.BuildConfig
import com.usic.player.UtmusicApplication
import com.usic.player.audio.SleepTimerController
import com.usic.player.audio.SleepTimerState
import com.usic.player.data.ContentFilter
import com.usic.player.data.GuestMusicFeed
import com.usic.player.data.ListeningStats
import com.usic.player.data.ListeningStatsCalculator
import com.usic.player.data.LocalMetadataReader
import com.usic.player.data.LyricsTranslation
import com.usic.player.data.MusicApi
import com.usic.player.data.MusicLinkResolver
import com.usic.player.data.OfflineMode
import com.usic.player.data.PlaylistImporter
import com.usic.player.data.ReturnYouTubeDislike
import com.usic.player.data.SmartPlaylists
import com.usic.player.data.SponsorBlock
import com.usic.player.data.SponsorSegment
import com.usic.player.data.UpdateChecker
import com.usic.player.data.UpdateInfo
import com.usic.player.data.VideoVotes
import com.usic.player.data.PlaybackSnapshot
import com.usic.player.data.DiscoveryMixBuilder
import com.usic.player.data.PlaybackSnapshotStore
import com.usic.player.data.UsicStorage
import com.usic.player.data.download.DownloadUiState
import com.usic.player.data.scrobble.ScrobbleTargets
import com.usic.player.data.ytm.PlaybackFailureCategory
import com.usic.player.data.ytm.PlaybackSessionFingerprint
import com.usic.player.data.ytm.SimilarToSeed
import com.usic.player.data.ytm.SimilarToShelfState
import com.usic.player.data.ytm.StreamResolutionResult
import com.usic.player.data.ytm.TokenlessStreamRenewal
import com.usic.player.data.ytm.WebPoTokenHealth
import com.usic.player.data.ytm.TimeOfDayMix
import com.usic.player.data.ytm.YtmAuthStatus
import com.usic.player.data.ytm.handleTrackResolutionError
import com.usic.player.data.ytm.YtmBrowseDetail
import com.usic.player.data.ytm.YtmExploreData
import com.usic.player.data.ytm.YtmHomeData
import com.usic.player.data.ytm.YtmLibraryData
import com.usic.player.data.ytm.YtmMoodCategory
import com.usic.player.data.ytm.YtmSearchFilter
import com.usic.player.nativebridge.RustCoreBridge
import com.usic.player.nativebridge.SearchEntryNative
import com.usic.player.data.ytm.YtmSearchResults
import com.usic.player.data.ytm.YtmShelf
import com.usic.player.audio.UtmusicPlaybackService
import com.usic.player.model.AppSettingsState
import com.usic.player.model.ArtistSummary
import com.usic.player.model.AudioFx
import com.usic.player.model.AudioQualityPreference
import com.usic.player.model.AuthUser
import com.usic.player.model.EqSettings
import com.usic.player.model.LibTab
import com.usic.player.model.LyricLine
import com.usic.player.model.NavTab
import com.usic.player.model.PlayHistoryEntry
import com.usic.player.model.Playlist
import com.usic.player.model.QuickThemeId
import com.usic.player.model.RailSection
import com.usic.player.model.RepeatMode
import com.usic.player.model.StoredState
import com.usic.player.model.ThemeMode
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import com.usic.player.model.applyQuickThemePreset
import com.usic.player.model.pickPalette
import com.usic.player.util.PauseOnMuteController
import com.usic.player.util.SpreadShuffle
import com.usic.player.util.observeOnlineStatus
import com.usic.player.widget.UtmusicWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

data class UsicUiState(
    val isCheckingAuth: Boolean = false,
    val needsAuth: Boolean = false,
    val user: AuthUser? = AuthUser(uid = "guest-user", displayName = "Listener", isGuest = true),
    val authNotice: String? = null,
    val isOnline: Boolean = true,

    // Material You: wallpaper-derived accents, empty when unavailable (pre-Android 12).
    val materialYouAccentLight: String = "",
    val materialYouAccentDark: String = "",

    val store: StoredState = StoredState(),
    val feedTracks: List<Track> = emptyList(),
    val guestQuickPicks: List<Track> = emptyList(),
    val guestTrending: List<Track> = emptyList(),
    val guestPlaylists: List<Playlist> = emptyList(),
    val subscribedArtists: List<ArtistSummary> = emptyList(),
    val isLoadingMusic: Boolean = false,
    val loadError: String? = null,
    val playerNotice: String? = null,

    val activeTab: NavTab = NavTab.HOME,
    val lastTabBeforeSettings: NavTab = NavTab.HOME,
    val libraryTab: LibTab = LibTab.SONGS,

    val queue: List<Track> = emptyList(),
    val autoFetchedQueueIds: Set<String> = emptySet(),
    val isHomeRefreshing: Boolean = false,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isCrossfading: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val volume: Float = 0.85f,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeFx: AudioFx = AudioFx(),

    val playerExpanded: Boolean = false,
    val effectsOpen: Boolean = false,
    val eqOpen: Boolean = false,

    val selectedPlaylist: Playlist? = null,
    val playlistModalTracks: List<Track> = emptyList(),

    val lyrics: List<LyricLine> = emptyList(),
    // Singer/agent metadata used for Metrolist-style per-line lyric alignment.
    val lyricsAgents: Map<String, com.usic.player.data.lyrics.AgentInfo> = emptyMap(),
    val loadingLyrics: Boolean = false,
    val lyricOffsetMs: Long = 0L,
    val lyricsProvider: String? = null,
    val lyricsWordSynced: Boolean = false,
    val lyricTranslations: List<String> = emptyList(),
    val lyricRomanizations: List<String> = emptyList(),
    val lyricsTranslating: Boolean = false,

    // Phase A: sleep timer + offline + history
    val sleepTimer: SleepTimerState = SleepTimerState(),

    // Phase B: recovery, radio, suggestions, scrobbling
    val searchSuggestions: List<String> = emptyList(),
    val radioLoading: Boolean = false,
    val ytmVoteLikedIds: Set<String> = emptySet(),
    val ytmVoteDislikedIds: Set<String> = emptySet(),
    val scrobbleQueueCount: Int = 0,

    // Phase C: downloads + audio cache
    val downloads: DownloadUiState = DownloadUiState(),
    val audioCacheCount: Int = 0,
    val audioCacheBytes: Long = 0L,
    val searchLocalResults: List<Track> = emptyList(),

    val searchQuery: String = "",
    val searchLoading: Boolean = false,
    val searchYtmFilter: YtmSearchFilter = YtmSearchFilter.ALL,
    val searchYtmResults: YtmSearchResults = YtmSearchResults(),
    val searchError: String? = null,

    val ytmAuthStatus: YtmAuthStatus = YtmAuthStatus.SignedOut,
    val ytmSignInOpen: Boolean = false,
    val ytmSignInVerifying: Boolean = false,
    val ytmSignInError: String? = null,
    val ytmLibrary: YtmLibraryData = YtmLibraryData(),
    val ytmLibrarySyncing: Boolean = false,

    val ytmBrowseOpen: Boolean = false,
    val ytmBrowseIsArtist: Boolean = false,
    val ytmBrowseLoading: Boolean = false,
    val ytmBrowseDetail: YtmBrowseDetail? = null,
    val ytmBrowseError: String? = null,

    val ytmHome: YtmHomeData = YtmHomeData(),
    val ytmHomeLoading: Boolean = false,
    val ytmExplore: YtmExploreData = YtmExploreData(),
    val ytmExploreLoading: Boolean = false,
    val ytmSelectedMood: YtmMoodCategory? = null,
    val ytmMoodShelves: List<YtmShelf> = emptyList(),
    val ytmMoodLoading: Boolean = false,
    val ytmMoodError: String? = null,

    val homeSelectedMoodLabel: String = "All",
    val homeMoodShelves: List<YtmShelf> = emptyList(),
    val homeMoodLoading: Boolean = false,
    val homeMoodError: String? = null,

    val timeOfDayMix: TimeOfDayMix? = null,
    val similarToState: SimilarToShelfState = SimilarToShelfState(),

    val lyricsCacheCount: Int = 0,
    val streamCacheCount: Int = 0,
    val storageBytes: Long = 0L,

    // Metrolist-inspired extras: votedislike, SponsorBlock, update checker
    val rydVotes: VideoVotes? = null,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val updateChecking: Boolean = false,
    val updateInfo: UpdateInfo? = null,
    val updateError: String? = null,
) {
    val activeSection: RailSection
        get() = when (activeTab) {
            NavTab.HOME -> RailSection.QUICK_PICKS
            NavTab.SEARCH -> RailSection.SEARCH
            NavTab.SETTINGS -> RailSection.SETTINGS
            NavTab.LIBRARY -> when (libraryTab) {
                LibTab.PLAYLISTS -> RailSection.PLAYLISTS
                LibTab.ARTISTS -> RailSection.ARTISTS
                else -> RailSection.LIBRARY
            }
        }

    val allTracks: List<Track>
        get() = ContentFilter.apply(
            (store.localTracks + store.likedTracks + ytmLibrary.likedSongs + feedTracks + downloads.downloadedTracks)
                .distinctBy { it.id },
            store,
        )

    val allPlaylists: List<Playlist>
        get() = (ytmLibrary.playlists + guestPlaylists + store.playlists).distinctBy { it.id }

    val smartPlaylists: List<Playlist>
        get() = SmartPlaylists.build(allTracks, store)

    val listeningStats: ListeningStats
        get() = ListeningStatsCalculator.compute(allTracks, store)

    val quickPickTracks: List<Track>
        get() {
            val likedSet = store.likedTrackIds.toSet()
            val personal = (store.localTracks + allTracks.filter { it.id in likedSet }).distinctBy { it.id }
            val chartPool = (guestQuickPicks + feedTracks).distinctBy { it.id }
            if (personal.size >= 6) return personal
            val target = minOf(14, maxOf(8, (chartPool.size + 1) / 2))
            return (personal + chartPool.filter { p -> personal.none { it.id == p.id } }).take(target)
        }

    val trendingTracks: List<Track>
        get() {
            val quickIds = quickPickTracks.map { it.id }.toSet()
            val pool = (guestTrending + feedTracks).distinctBy { it.id }
            val filtered = pool.filter { it.id !in quickIds }
            return filtered.ifEmpty { pool }
        }

    val localAudioBytes: Long
        get() = store.localTracks.sumOf { it.sizeBytes }

    val effectiveAccentHex: String
        get() {
            val appSettings = store.settings
            if (currentTrack != null) {
                return currentTrack.accent
            }
            if (appSettings.materialYou) {
                val wallpaperAccent =
                    if (appSettings.themeMode == ThemeMode.LIGHT) materialYouAccentLight else materialYouAccentDark
                if (wallpaperAccent.isNotEmpty()) return wallpaperAccent
            }
            return appSettings.accentColor
        }
}

class UsicViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as UtmusicApplication
    private val appContext = application.applicationContext
    private val storage = UsicStorage(appContext)
    val ytmAuthManager = app.ytmAuthManager
    private val ytmClient = ytmAuthManager.client
    val audioEngine = app.audioEngine
    val lyricsRepository = app.lyricsRepository
    val audioCache = app.audioCache
    val downloadManager = app.downloadManager
    val scrobbleManager = app.scrobbleManager
    private val playbackStore = PlaybackSnapshotStore(appContext)

    private val _uiState = MutableStateFlow(UsicUiState())
    val uiState: StateFlow<UsicUiState> = _uiState.asStateFlow()

    private var clockJob: Job? = null
    private var noticeJob: Job? = null
    private var lyricsJob: Job? = null
    private var streamResolveJob: Job? = null
    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var previousArtistDetail: YtmBrowseDetail? = null
    private var ytmFeedJob: Job? = null
    private var ytmMoodJob: Job? = null
    private var homeMoodJob: Job? = null
    private val homeMoodCache = mutableMapOf<String, List<YtmShelf>>()
    private var similarToJob: Job? = null
    private val similarToCache = mutableMapOf<String, List<YtmShelf>>()
    private var suggestionJob: Job? = null
    private var preloadJob: Job? = null
    private var similarFetchJob: Job? = null

    // Playback watchdog + transition bookkeeping
    private var stallSinceMs = 0L
    private var stallRecoveriesFor: String? = null
    private var stallRecoveries = 0
    private var consecutiveAutoSkips = 0
    private var crossfadeStartedFor: String? = null
    private var preloadedVideoId: String? = null
    private var preloadedStream: Pair<String, com.usic.player.data.ytm.ResolvedStream>? = null
    private var scrobbleFiredFor: String? = null
    private var scrobbleStartedAtMs = 0L
    private var lastSnapshotSaveMs = 0L
    private val inFlightCaches = mutableSetOf<String>()
    private val pauseOnMute = PauseOnMuteController()
    private var lastMuteCheckMs = 0L
    private var sponsorSkippedKey: String? = null
    private val failedStreamProfiles = mutableSetOf<String>()
    private var failedStreamVideoId: String? = null
    private var preferHlsFallback = false
    private var preloadedSessionKey: String? = null
    private var activeStream: com.usic.player.data.ytm.ResolvedStream? = null
    private var streamRenewalJob: Job? = null
    private var renewalAttemptedKey: String? = null
    private var renewalNextAttemptAtMs: Long = 0L
    private var renewalAttempts: Int = 0
    private var extrasJob: Job? = null
    private var lyricsTransformJob: Job? = null
    private var updateJob: Job? = null
    private var ytmSignInJob: Job? = null
    private var userExplicitlyPaused = false
    private var hasEnteredBackground = false

    // Unfiltered feed/search data; filtered copies are published to UI state.
    private var rawHome: YtmHomeData = YtmHomeData()
    private var rawExplore: YtmExploreData = YtmExploreData()
    private var rawGuestFeed: GuestMusicFeed? = null
    private var offlinePool: List<Track> = emptyList()
    private var rawSearchSongs: List<Track> = emptyList()
    private var rawSearchVideos: List<Track> = emptyList()
    private val audioManager: AudioManager? by lazy {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    /** Material You accent seeds taken from the system wallpaper palette; empty before Android 12. */
    private fun resolveMaterialYouAccents(): Pair<String, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return "" to ""
        return runCatching {
            formatHexColor(dynamicLightColorScheme(appContext).primary) to
                formatHexColor(dynamicDarkColorScheme(appContext).primary)
        }.getOrDefault("" to "")
    }

    private fun formatHexColor(color: Color): String = String.format("#%06X", 0xFFFFFF and color.toArgb())

    private fun refreshMaterialYouAccents() {
        val accents = resolveMaterialYouAccents()
        val st = _uiState.value
        if (accents.first != st.materialYouAccentLight || accents.second != st.materialYouAccentDark) {
            _uiState.update { it.copy(materialYouAccentLight = accents.first, materialYouAccentDark = accents.second) }
        }
    }

    init {
        refreshMaterialYouAccents()
        audioEngine.onEnded = {
            val st = _uiState.value
            if (st.sleepTimer.atTrackEnd) {
                audioEngine.pause()
                audioEngine.cancelVolumeFadeAndRestore()
                _uiState.update { it.copy(isPlaying = false, sleepTimer = SleepTimerState()) }
                showNotice("Sleep timer reached the end of the track. Good night!")
            } else {
                handleNext()
            }
        }
        audioEngine.onNextCommand = { handleNext() }
        audioEngine.onPrevCommand = { handlePrev() }
        audioEngine.onToggleLikeCommand = { trackId -> toggleLike(trackId) }
        audioEngine.onCycleRepeatCommand = { cycleRepeat() }
        audioEngine.isTrackLiked = { trackId -> trackId in _uiState.value.store.likedTrackIds }
        audioEngine.getRepeatMode = { _uiState.value.repeat }
        audioEngine.onPlayStateChange = { playing ->
            val engineTrackId = audioEngine.currentTrackId()
            val uiTrackId = _uiState.value.currentTrack?.id
            if (engineTrackId == null || uiTrackId == null || engineTrackId == uiTrackId) {
                _uiState.update { st ->
                    st.copy(
                        isPlaying = playing,
                        isBuffering = if (playing) false else st.isBuffering,
                    )
                }
                if (playing) {
                    stallSinceMs = 0L
                    consecutiveAutoSkips = 0
                    userExplicitlyPaused = false
                    ensurePlaybackService()
                    audioEngine.onSessionStateChanged?.invoke()
                }
                savePlaybackSnapshot(playingOverride = playing)
            }
        }
        audioEngine.onBufferingChange = { buffering ->
            val engineTrackId = audioEngine.currentTrackId()
            val uiTrackId = _uiState.value.currentTrack?.id
            if (!(streamResolveJob?.isActive == true && !buffering) &&
                (engineTrackId == null || uiTrackId == null || engineTrackId == uiTrackId)
            ) {
                _uiState.update { it.copy(isBuffering = buffering) }
                if (!buffering) stallSinceMs = 0L
            }
        }
        audioEngine.onCrossfadeStateChange = { active ->
            _uiState.update { it.copy(isCrossfading = active) }
        }
        audioEngine.onError = { msg ->
            _uiState.update { it.copy(isBuffering = false, isPlaying = false) }
            val st = _uiState.value
            val current = st.currentTrack
            if (st.store.settings.autoSkipOnError && current != null && consecutiveAutoSkips < 5) {
                consecutiveAutoSkips++
                showNotice("$msg — skipping…")
                handleNext()
            } else {
                showNotice(msg)
            }
        }
        audioEngine.onStreamPlaybackStarted = { profileId, clientUsed ->
            ytmClient.recordStreamSuccess(profileId, clientUsed)
            failedStreamProfiles.clear()
            failedStreamVideoId = null
            preferHlsFallback = false
        }
        audioEngine.onStreamRefreshNeeded = { track, resumePosMs, failure ->
            handlePlaybackStreamFailure(track, resumePosMs, failure, forceAttestation = false)
        }
        audioEngine.onAttestationRefreshNeeded = { track, resumePosMs, failure ->
            handlePlaybackStreamFailure(track, resumePosMs, failure, forceAttestation = true)
        }

        viewModelScope.launch {
            observeOnlineStatus(appContext).collect { online ->
                _uiState.update { it.copy(isOnline = online) }
                if (online) {
                    viewModelScope.launch {
                        val flushed = scrobbleManager.flushQueue(scrobbleTargets())
                        if (flushed > 0) updateScrobbleQueueCount()
                    }
                }
            }
        }

        viewModelScope.launch {
            downloadManager.state.collect { dl ->
                val (count, bytes) = withContext(Dispatchers.IO) {
                    audioCache.cacheCount() to audioCache.cacheBytes()
                }
                _uiState.update {
                    it.copy(
                        downloads = dl,
                        audioCacheCount = count,
                        audioCacheBytes = bytes,
                    )
                }
            }
        }

        // Push track/play state to the home-screen widget only when it changes.
        viewModelScope.launch {
            var lastTrackId: String? = null
            var lastPlaying = false
            uiState.collect { st ->
                val id = st.currentTrack?.id
                if (id != lastTrackId || st.isPlaying != lastPlaying) {
                    lastTrackId = id
                    lastPlaying = st.isPlaying
                    UtmusicWidgetProvider.pushUpdate(appContext, st.currentTrack, st.isPlaying)
                }
            }
        }

        viewModelScope.launch {
            ytmAuthManager.authStatus.collect { status ->
                _uiState.update { cur ->
                    val updatedUser = if (status is YtmAuthStatus.Authenticated) {
                        AuthUser(
                            uid = status.account.handle ?: status.account.email ?: "ytm-user",
                            displayName = status.account.displayName,
                            email = status.account.email,
                            photoUrl = status.account.avatarUrl,
                            isGuest = false,
                        )
                    } else {
                        cur.user
                    }
                    cur.copy(ytmAuthStatus = status, user = updatedUser)
                }
                if (status is YtmAuthStatus.Authenticated && _uiState.value.ytmLibrary.lastSyncedMs == 0L) {
                    syncYtmLibrary()
                }
            }
        }

        viewModelScope.launch {
            val loadedStore = storage.loadState()
            val savedUser = storage.loadAuthUser() ?: AuthUser(
                uid = "guest-user",
                displayName = "Listener",
                isGuest = true,
            )
            val bytes = storage.estimateBytes(loadedStore)
            audioEngine.applyEq(loadedStore.eq)
            audioEngine.applyFx(loadedStore.globalFx)
            audioEngine.setNormalizationEnabled(loadedStore.settings.volumeNormalization)
            audioEngine.setSkipSilenceEnabled(loadedStore.settings.skipSilence)
            audioEngine.setGaplessPlaybackEnabled(loadedStore.settings.gaplessPlayback)
            OfflineMode.setEnabled(loadedStore.settings.offlineMode)
            audioCache.setCacheLimitMb(loadedStore.settings.audioCacheLimitMb)
            _uiState.update {
                it.copy(
                    store = loadedStore,
                    activeFx = loadedStore.globalFx,
                    storageBytes = bytes,
                    user = savedUser,
                    needsAuth = false,
                    isCheckingAuth = false,
                    streamCacheCount = ytmClient.getStreamCacheSize(),
                )
            }
            launch(Dispatchers.IO) { refreshCacheStats() }
            launch { ytmAuthManager.restoreSession() }

            // Start fresh on app launch with no open playing song until the user selects one.
            loadMusicFeed()
            launch {
                delay(5_000L)
                checkForUpdates(silent = true)
            }
        }

        startClockLoop()
    }

    private fun ensurePlaybackService() {
        if (UtmusicPlaybackService.isServiceRunning) return
        val intent = Intent(appContext, UtmusicPlaybackService::class.java)
        runCatching {
            appContext.startService(intent)
        }.recoverCatching {
            intent.putExtra(UtmusicPlaybackService.EXTRA_STARTED_AS_FOREGROUND, true)
            androidx.core.content.ContextCompat.startForegroundService(appContext, intent)
        }
    }

    private fun stopPlaybackService() {
        if (!UtmusicPlaybackService.isServiceRunning) return
        runCatching {
            appContext.stopService(Intent(appContext, UtmusicPlaybackService::class.java))
        }
    }

    fun refreshPlaybackNotification() {
        if (_uiState.value.currentTrack != null) {
            ensurePlaybackService()
            audioEngine.onSessionStateChanged?.invoke()
        }
    }

    private fun startClockLoop() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (true) {
                val st = _uiState.value
                if (st.currentTrack != null) {
                    val engineMatchesTrack = audioEngine.currentTrackId() == st.currentTrack.id
                    if (engineMatchesTrack) {
                        val pos = audioEngine.getPositionMs()
                        val dur = audioEngine.getDurationMs(st.currentTrack.durationMs)
                        if (pos != st.positionMs || dur != st.durationMs) {
                            _uiState.update { it.copy(positionMs = pos, durationMs = dur) }
                        }
                        onTickPlayback(st, pos, dur)
                    }
                }
                val now = System.currentTimeMillis()
                if (now - lastSnapshotSaveMs >= 5_000L) {
                    savePlaybackSnapshot()
                }
                delay(if (st.isPlaying && st.playerExpanded) 40L else 400L)
            }
        }
    }

    /**
     * Periodic playback housekeeping: sleep timer expiry, stall watchdog, scrobble
     * threshold, opt-in crossfade transition, and next-track preload.
     */
    private fun onTickPlayback(st: UsicUiState, pos: Long, dur: Long) {
        val track = st.currentTrack ?: return
        val now = System.currentTimeMillis()
        val settings = st.store.settings

        // Sleep timer expiry.
        if (st.sleepTimer.isExpired(now)) {
            audioEngine.pause()
            _uiState.update { it.copy(isPlaying = false, sleepTimer = SleepTimerState()) }
            showNotice("Sleep timer ended. Good night!")
            return
        }

        // SponsorBlock: skip the active sponsor segment once per track pass.
        if (settings.sponsorBlockEnabled && st.sponsorSegments.isNotEmpty() && st.isPlaying) {
            val target = SponsorBlock.skipTarget(st.sponsorSegments, pos, dur)
            val key = target?.let { "${track.id}:${it.startMs}:${it.endMs}" }
            if (target != null && key != sponsorSkippedKey) {
                sponsorSkippedKey = key
                val targetPos = if (dur > 0L) target.endMs.coerceAtMost(dur) else target.endMs
                audioEngine.seekTo(targetPos)
                _uiState.update { it.copy(positionMs = targetPos) }
                showNotice("Skipped ${target.category.replace('_', ' ')} segment")
                return
            }
        }

        // Pause when the device media stream is muted, resume when volume returns.
        if (now - lastMuteCheckMs >= 400L) {
            lastMuteCheckMs = now
            val streamVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (streamVolume != null) {
                pauseOnMute.onVolumeChanged(
                    muted = streamVolume == 0,
                    enabled = settings.pauseOnMute,
                    playing = st.isPlaying && !st.isBuffering,
                    pause = {
                        audioEngine.pause()
                        _uiState.update { it.copy(isPlaying = false) }
                    },
                    resume = {
                        if (_uiState.value.currentTrack != null && !st.sleepTimer.isExpired(System.currentTimeMillis())) {
                            audioEngine.play()
                            _uiState.update { it.copy(isPlaying = true) }
                        }
                    },
                )
            }
        }

        // Stall watchdog: state says playing but the engine has not advanced.
        if (st.isPlaying && !audioEngine.isPlaying() && !st.isBuffering) {
            if (stallSinceMs == 0L) {
                stallSinceMs = now
            } else if (now - stallSinceMs >= 15_000L) {
                stallSinceMs = 0L
                attemptStallRecovery(st)
                return
            }
        } else if (!st.isBuffering) {
            stallSinceMs = 0L
        }

        // Scrobble after half the track or 4 minutes (Last.fm convention).
        if (track.id != scrobbleFiredFor && dur > 0L) {
            val thresholdMs = minOf(dur / 2L, 240_000L).coerceAtLeast(10_000L)
            if (pos >= thresholdMs) {
                scrobbleFiredFor = track.id
                val targets = scrobbleTargets()
                if (targets.any) {
                    val startedAt = scrobbleStartedAtMs
                    viewModelScope.launch {
                        scrobbleManager.scrobble(track, startedAt, targets)
                        updateScrobbleQueueCount()
                    }
                }
            }
        }

        // Proactively renew short-lived tokenless profiles before YouTube cuts them off.
        maybeRenewCurrentStream(st, track, pos, dur)

        // Pre-resolve the next YouTube stream ahead of the crossfade window or for gapless playback.
        val crossfadeMs = settings.crossfadeMs
        val preloadLeadMs = crossfadeMs.toLong() + 12_000L
        val shouldPreload = (crossfadeMs > 0 && dur > preloadLeadMs && pos >= dur - preloadLeadMs) ||
            ((settings.gaplessPlayback || crossfadeMs > 0) && dur > 10_000L && pos >= dur * 0.65f)
        if (shouldPreload && st.repeat != RepeatMode.ONE && !OfflineMode.enabled) {
            val next = peekNextTrack(st)
            val nextVideoId = next?.youtubeVideoId
            if (!nextVideoId.isNullOrBlank() && nextVideoId != preloadedVideoId &&
                audioCache.findFile(next.id) == null
            ) {
                preloadedVideoId = nextVideoId
                preloadJob?.cancel()
                preloadJob = viewModelScope.launch {
                    val res = runCatching { ytmClient.resolveAudioStream(nextVideoId, quality = innerAudioQuality()) }.getOrNull()
                    if (res is StreamResolutionResult.Success) {
                        preloadedStream = nextVideoId to res.stream
                        preloadedSessionKey = PlaybackSessionFingerprint.currentKey()
                    }
                }
            }
        }

        // Overlapping dual-deck crossfade: transition into the next track before this one ends.
        if (crossfadeMs > 0 && st.isPlaying && !st.sleepTimer.atTrackEnd && st.repeat != RepeatMode.ONE &&
            dur > crossfadeMs + 2_000L && pos >= dur - crossfadeMs &&
            crossfadeStartedFor != track.id
        ) {
            val next = peekNextTrack(st)
            if (next != null && next.id != track.id) {
                crossfadeStartedFor = track.id
                playTrack(next, useCrossfade = true)
                return
            }
        }
    }

    /** Same-track stall recovery: refresh the stream, or skip when auto-skip is enabled. */
    private fun attemptStallRecovery(st: UsicUiState) {
        val track = st.currentTrack ?: return
        if (stallRecoveriesFor != track.id) {
            stallRecoveriesFor = track.id
            stallRecoveries = 0
        }
        if (stallRecoveries >= 2 || audioEngine.recoveryAttemptsRemaining() <= 0) {
            stallRecoveries = 0
            audioEngine.pause()
            _uiState.update { it.copy(isPlaying = false) }
            if (st.store.settings.autoSkipOnError) {
                consecutiveAutoSkips++
                handleNext()
            } else {
                showNotice("Playback stalled. Tap play to retry.")
            }
            return
        }
        stallRecoveries++
        if (track.source == TrackSource.YOUTUBE && !track.youtubeVideoId.isNullOrBlank()) {
            showNotice("Reconnecting stream…")
            resolveAndPlayYouTubeTrack(
                track,
                nextQueue = null,
                startMs = st.positionMs,
                forceRefresh = true,
                isRefresh = true,
            )
        } else if (st.store.settings.autoSkipOnError) {
            consecutiveAutoSkips++
            handleNext()
        } else {
            showNotice("Playback stalled. Tap play to retry.")
        }
    }

    /** The track [handleNext] would play, without side effects. */
    private fun peekNextTrack(st: UsicUiState): Track? {
        val q = st.queue
        val cur = st.currentTrack ?: return null
        if (q.isEmpty()) return null
        if (st.repeat == RepeatMode.ONE) return cur
        val idx = q.indexOfFirst { it.id == cur.id }
        val nextIdx = if (st.shuffle && q.size > 1 && !st.store.settings.spreadShuffle) {
            var r = idx
            var guard = 0
            while (r == idx && guard++ < 8) r = (0 until q.size).random()
            r
        } else {
            (idx + 1) % q.size
        }
        return q.getOrNull(nextIdx)
    }

    /** Persists the live queue checkpoint to its dedicated DataStore. */
    private fun savePlaybackSnapshot(playingOverride: Boolean? = null) {
        val st = _uiState.value
        val track = st.currentTrack ?: return
        val pos = audioEngine.getPositionMs().takeIf { it > 0L } ?: st.positionMs
        val playing = playingOverride ?: st.isPlaying
        lastSnapshotSaveMs = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            playbackStore.save(
                PlaybackSnapshot(
                    queue = st.queue,
                    currentTrackId = track.id,
                    positionMs = pos,
                    shuffle = st.shuffle,
                    repeat = st.repeat,
                    wasPlaying = playing,
                ),
            )
        }
    }

    fun onAppBackground() {
        hasEnteredBackground = true
        savePlaybackSnapshot()
    }

    fun onAppForeground() {
        // The wallpaper may have changed while the app was in the background.
        refreshMaterialYouAccents()
        if (!hasEnteredBackground) return
        hasEnteredBackground = false
        val st = _uiState.value
        val track = st.currentTrack ?: return
        if (!st.store.settings.resumePlaybackOnReopen || userExplicitlyPaused) return
        if (st.isPlaying || audioEngine.isPlaying()) return

        ensurePlaybackService()
        if (audioEngine.hasLoadedTrack()) {
            audioEngine.play()
            audioEngine.cancelVolumeFadeAndRestore()
            _uiState.update { it.copy(isPlaying = true) }
            savePlaybackSnapshot(playingOverride = true)
        } else {
            viewModelScope.launch {
                val cachedFile = withContext(Dispatchers.IO) { audioCache.findFile(track.id) }
                when {
                    cachedFile != null -> {
                        audioEngine.loadTrack(
                            track = track,
                            autoPlay = true,
                            startMs = st.positionMs,
                            overrideUrl = Uri.fromFile(cachedFile).toString(),
                        )
                        _uiState.update { it.copy(isPlaying = true) }
                        savePlaybackSnapshot(playingOverride = true)
                    }
                    track.source == TrackSource.LOCAL || track.audioUrl?.startsWith("file://") == true -> {
                        audioEngine.loadTrack(track, autoPlay = true, startMs = st.positionMs)
                        _uiState.update { it.copy(isPlaying = true) }
                        savePlaybackSnapshot(playingOverride = true)
                    }
                    track.source == TrackSource.YOUTUBE && !track.youtubeVideoId.isNullOrBlank() &&
                        !OfflineMode.enabled -> {
                        resolveAndPlayYouTubeTrack(
                            track = track,
                            nextQueue = null,
                            startMs = st.positionMs,
                            forceRefresh = false,
                            isRefresh = true,
                            autoPlay = true,
                        )
                    }
                }
            }
        }
    }

    private fun recordPlayHistory(track: Track) {
        persistStore { st ->
            val history = (listOf(PlayHistoryEntry(track = track)) +
                st.playHistory.filterNot { it.track.id == track.id }).take(300)
            st.copy(
                playHistory = history,
                playCounts = st.playCounts + (track.id to ((st.playCounts[track.id] ?: 0) + 1)),
            )
        }
    }

    private fun scrobbleTargets(): ScrobbleTargets {
        val s = _uiState.value.store.settings
        return ScrobbleTargets(lastFm = s.scrobbleEnabled, listenBrainz = s.listenBrainzEnabled)
    }

    private fun updateScrobbleQueueCount() {
        val count = scrobbleManager.queuedCount()
        _uiState.update { it.copy(scrobbleQueueCount = count) }
    }

    private fun refreshCacheStats() {
        _uiState.update {
            it.copy(
                audioCacheCount = audioCache.cacheCount(),
                audioCacheBytes = audioCache.cacheBytes(),
                lyricsCacheCount = lyricsRepository.count(),
                scrobbleQueueCount = scrobbleManager.queuedCount(),
            )
        }
    }

    private fun showNotice(msg: String) {
        noticeJob?.cancel()
        _uiState.update { it.copy(playerNotice = msg) }
        noticeJob = viewModelScope.launch {
            delay(3200L)
            _uiState.update { if (it.playerNotice == msg) it.copy(playerNotice = null) else it }
        }
    }

    private fun persistStore(transform: (StoredState) -> StoredState) {
        var next: StoredState? = null
        _uiState.update { state ->
            val updated = transform(state.store)
            next = updated
            state.copy(
                store = updated,
                storageBytes = storage.estimateBytes(updated),
                lyricsCacheCount = MusicApi.getLyricsCacheCount(),
            )
        }
        next?.let { toSave ->
            viewModelScope.launch(Dispatchers.IO) {
                storage.saveState(toSave)
            }
        }
    }

    fun continueAsGuest() {
        val guest = AuthUser(
            uid = "guest-user",
            displayName = "Guest Listener",
            isGuest = true,
        )
        viewModelScope.launch {
            storage.saveAuthUser(guest)
        }
        _uiState.update {
            it.copy(
                user = guest,
                needsAuth = false,
                authNotice = null,
            )
        }
        loadMusicFeed()
    }

    fun signOut() {
        audioEngine.pause()
        viewModelScope.launch {
            storage.saveAuthUser(null)
        }
        _uiState.update {
            it.copy(
                user = null,
                needsAuth = true,
                isPlaying = false,
                playerExpanded = false,
                authNotice = null,
            )
        }
    }

    fun showAuthNotice(message: String) {
        _uiState.update { it.copy(authNotice = message) }
    }

    // ---------- YouTube Music Authentication & Library Sync ----------

    fun openYtmSignIn() {
        ytmSignInJob?.cancel()
        ytmSignInJob = null
        if (ytmAuthManager.authStatus.value is YtmAuthStatus.Expired) {
            runCatching {
                val cm = CookieManager.getInstance()
                cm.removeAllCookies(null)
                cm.flush()
            }
        }
        _uiState.update {
            it.copy(
                ytmSignInOpen = true,
                ytmSignInVerifying = false,
                ytmSignInError = null,
            )
        }
    }

    fun closeYtmSignIn() {
        ytmSignInJob?.cancel()
        ytmSignInJob = null
        _uiState.update {
            it.copy(
                ytmSignInOpen = false,
                ytmSignInVerifying = false,
                ytmSignInError = null,
            )
        }
    }

    fun completeYtmSignIn(cookies: String, visitorData: String?, dataSyncId: String?) {
        if (_uiState.value.ytmSignInVerifying) return
        ytmSignInJob?.cancel()
        ytmSignInJob = viewModelScope.launch {
            _uiState.update { it.copy(ytmSignInVerifying = true, ytmSignInError = null) }
            try {
                val result = withTimeout(25_000L) {
                    ytmAuthManager.completeWebViewSignIn(cookies, visitorData, dataSyncId)
                }
                result.fold(
                    onSuccess = { profile ->
                        _uiState.update {
                            it.copy(
                                ytmSignInOpen = false,
                                ytmSignInVerifying = false,
                                ytmSignInError = null,
                                user = AuthUser(
                                    uid = profile.handle ?: profile.email ?: "ytm-user",
                                    displayName = profile.displayName,
                                    email = profile.email,
                                    photoUrl = profile.avatarUrl,
                                    isGuest = false,
                                ),
                            )
                        }
                        showNotice("Signed in as ${profile.displayName}")
                        syncYtmLibrary()
                        loadYtmShelves()
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                ytmSignInVerifying = false,
                                ytmSignInError = err.message ?: "Could not verify YouTube Music sign-in.",
                            )
                        }
                    },
                )
            } catch (_: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(
                        ytmSignInVerifying = false,
                        ytmSignInError = "Session verification timed out. Please tap Done to try again.",
                    )
                }
            } finally {
                _uiState.update { it.copy(ytmSignInVerifying = false) }
                ytmSignInJob = null
            }
        }
    }

    fun verifyYtmSession() {
        viewModelScope.launch {
            val ok = ytmAuthManager.verifySession()
            if (ok) {
                showNotice("YouTube Music session verified.")
                syncYtmLibrary()
            } else {
                showNotice("Session expired or unreachable. Sign in again if needed.")
            }
        }
    }

    fun signOutYtm() {
        viewModelScope.launch {
            ytmAuthManager.signOut()
            _uiState.update {
                it.copy(
                    ytmLibrary = YtmLibraryData(),
                    user = AuthUser(uid = "guest-user", displayName = "Listener", isGuest = true),
                    streamCacheCount = 0,
                )
            }
            showNotice("Signed out of YouTube Music.")
            loadYtmShelves()
        }
    }

    fun syncYtmLibrary() {
        if (!ytmAuthManager.isAuthenticated()) return
        viewModelScope.launch {
            _uiState.update { it.copy(ytmLibrarySyncing = true) }
            val data = ytmClient.fetchLibrary()
            _uiState.update { it.copy(ytmLibrary = data, ytmLibrarySyncing = false) }
            if (data.authExpired) {
                showNotice("YouTube Music session expired. Sign in again.")
            } else if (!data.error.isNullOrBlank()) {
                showNotice(data.error)
            } else {
                if (data.likedSongs.isNotEmpty()) {
                    persistStore { st ->
                        val mergedIds = (data.likedSongs.map { it.id } + st.likedTrackIds).distinct()
                        val mergedTracks = (data.likedSongs + st.likedTracks).distinctBy { it.id }
                        st.copy(likedTrackIds = mergedIds, likedTracks = mergedTracks)
                    }
                    // If the Liked Songs smart playlist is currently open, refresh it live.
                    val openPl = _uiState.value.selectedPlaylist
                    if (openPl?.id == "smart-liked") {
                        val updatedLiked = SmartPlaylists.build(_uiState.value.allTracks, _uiState.value.store)
                            .firstOrNull { it.id == "smart-liked" }
                        if (updatedLiked != null) {
                            _uiState.update { it.copy(selectedPlaylist = updatedLiked, playlistModalTracks = updatedLiked.tracks) }
                        }
                    }
                }
            }
        }
    }

    // ---------- YouTube Music Browse (Artists / Albums / Playlists) ----------

    fun openYtmBrowse(browseId: String) = openYtmBrowse(browseId, hintName = null, hintArtworkUrl = null)

    fun openYtmBrowse(browseId: String, hintName: String? = null, hintArtworkUrl: String? = null) {
        browseJob?.cancel()
        val isArtistTarget = browseId.startsWith("UC") || browseId.startsWith("MPLAUC")
        val normalizedId = if (browseId.startsWith("MPLAUC")) browseId.removePrefix("MPLA") else browseId
        val current = _uiState.value
        if (!isArtistTarget && current.ytmBrowseOpen && current.ytmBrowseIsArtist && current.ytmBrowseDetail?.kind == "artist") {
            previousArtistDetail = current.ytmBrowseDetail
        } else if (isArtistTarget) {
            previousArtistDetail = null
        }
        val initialStub = if (isArtistTarget && !hintName.isNullOrBlank()) {
            YtmBrowseDetail(
                browseId = normalizedId,
                title = hintName,
                artworkUrl = hintArtworkUrl,
                kind = "artist",
            )
        } else null

        _uiState.update {
            it.copy(
                ytmBrowseOpen = true,
                ytmBrowseIsArtist = isArtistTarget,
                ytmBrowseLoading = true,
                ytmBrowseDetail = initialStub,
                ytmBrowseError = null,
            )
        }
        browseJob = viewModelScope.launch {
            val res = ytmClient.fetchBrowseDetail(normalizedId)
            res.fold(
                onSuccess = { detail ->
                    var mergedDetail = detail.copy(
                        title = detail.title.takeUnless { it == "YouTube Music" } ?: hintName ?: detail.title,
                        artworkUrl = detail.artworkUrl ?: hintArtworkUrl,
                        kind = if (isArtistTarget) "artist" else detail.kind,
                    )
                    // If a subscribed artist profile came back empty, search by name for the public UC channel
                    // and fall back to matching known tracks so the artist page is populated.
                    val emptyArtist = (mergedDetail.kind == "artist" || isArtistTarget) &&
                        mergedDetail.tracks.isEmpty() &&
                        mergedDetail.albums.isEmpty() &&
                        mergedDetail.singles.isEmpty()
                    if (emptyArtist) {
                        val lookupName = hintName?.takeIf { it.isNotBlank() }
                            ?: mergedDetail.title.takeUnless { it == "YouTube Music" }
                        if (!lookupName.isNullOrBlank()) {
                            val searchRes = ytmClient.search(lookupName, YtmSearchFilter.ARTISTS)
                            val candidate = searchRes.artists.firstOrNull {
                                it.name.equals(lookupName, ignoreCase = true)
                            } ?: searchRes.artists.firstOrNull()
                            if (candidate != null) {
                                val candId = if (candidate.browseId.startsWith("MPLAUC")) {
                                    candidate.browseId.removePrefix("MPLA")
                                } else candidate.browseId
                                ytmClient.fetchBrowseDetail(candId).onSuccess { fetched ->
                                    if (fetched.tracks.isNotEmpty() || fetched.albums.isNotEmpty() || fetched.singles.isNotEmpty()) {
                                        mergedDetail = fetched.copy(
                                            title = fetched.title.takeUnless { it == "YouTube Music" } ?: lookupName,
                                            artworkUrl = fetched.artworkUrl ?: candidate.artworkUrl ?: mergedDetail.artworkUrl,
                                            kind = "artist",
                                        )
                                    }
                                }
                            }
                            if (mergedDetail.tracks.isEmpty()) {
                                val localMatches = _uiState.value.allTracks.filter {
                                    it.artist.contains(lookupName, ignoreCase = true)
                                }
                                if (localMatches.isNotEmpty()) {
                                    mergedDetail = mergedDetail.copy(tracks = localMatches)
                                }
                            }
                        }
                    }
                    _uiState.update {
                        it.copy(
                            ytmBrowseLoading = false,
                            ytmBrowseIsArtist = mergedDetail.kind == "artist" || isArtistTarget,
                            ytmBrowseDetail = mergedDetail,
                        )
                    }
                },
                onFailure = { err ->
                    val lookupName = hintName?.takeIf { it.isNotBlank() }
                    if (isArtistTarget && !lookupName.isNullOrBlank()) {
                        val searchRes = ytmClient.search(lookupName, YtmSearchFilter.ARTISTS)
                        val candidate = searchRes.artists.firstOrNull {
                            it.name.equals(lookupName, ignoreCase = true)
                        } ?: searchRes.artists.firstOrNull()
                        if (candidate != null) {
                            val candId = if (candidate.browseId.startsWith("MPLAUC")) {
                                candidate.browseId.removePrefix("MPLA")
                            } else candidate.browseId
                            val retry = ytmClient.fetchBrowseDetail(candId)
                            if (retry.isSuccess) {
                                val fetched = retry.getOrThrow()
                                _uiState.update {
                                    it.copy(
                                        ytmBrowseLoading = false,
                                        ytmBrowseIsArtist = true,
                                        ytmBrowseDetail = fetched.copy(
                                            artworkUrl = fetched.artworkUrl ?: candidate.artworkUrl ?: hintArtworkUrl,
                                            kind = "artist",
                                        ),
                                        ytmBrowseError = null,
                                    )
                                }
                                return@launch
                            }
                        }
                    }
                    _uiState.update {
                        it.copy(
                            ytmBrowseLoading = false,
                            ytmBrowseError = err.message ?: "Could not load YouTube Music details.",
                        )
                    }
                },
            )
        }
    }

    fun openArtist(browseIdOrId: String, name: String, artworkUrl: String? = null) {
        if (browseIdOrId.startsWith("UC") || browseIdOrId.startsWith("MPLAUC")) {
            openYtmBrowse(browseIdOrId, hintName = name, hintArtworkUrl = artworkUrl)
            return
        }
        browseJob?.cancel()
        previousArtistDetail = null
        val matchingTracks = _uiState.value.allTracks.filter {
            it.artist.contains(name, ignoreCase = true)
        }
        val stub = YtmBrowseDetail(
            browseId = browseIdOrId,
            title = name,
            artworkUrl = artworkUrl ?: matchingTracks.firstOrNull()?.artworkUrl,
            tracks = matchingTracks,
            kind = "artist",
        )
        _uiState.update {
            it.copy(
                ytmBrowseOpen = true,
                ytmBrowseIsArtist = true,
                ytmBrowseLoading = true,
                ytmBrowseDetail = stub,
                ytmBrowseError = null,
            )
        }
        browseJob = viewModelScope.launch {
            val results = ytmClient.search(name, YtmSearchFilter.ARTISTS)
            val matchedArtist = results.artists.firstOrNull {
                it.name.equals(name, ignoreCase = true)
            } ?: results.artists.firstOrNull()
            if (matchedArtist != null && (matchedArtist.browseId.startsWith("UC") || matchedArtist.browseId.startsWith("MPLAUC"))) {
                val res = ytmClient.fetchBrowseDetail(matchedArtist.browseId)
                res.fold(
                    onSuccess = { detail ->
                        val resolved = detail.copy(
                            artworkUrl = detail.artworkUrl ?: matchedArtist.artworkUrl ?: stub.artworkUrl,
                            tracks = detail.tracks.ifEmpty { matchingTracks },
                            kind = "artist",
                        )
                        _uiState.update {
                            it.copy(ytmBrowseLoading = false, ytmBrowseDetail = resolved, ytmBrowseError = null)
                        }
                    },
                    onFailure = {
                        _uiState.update { it.copy(ytmBrowseLoading = false) }
                    },
                )
            } else {
                _uiState.update { it.copy(ytmBrowseLoading = false) }
            }
        }
    }

    fun closeYtmBrowse(forceCloseAll: Boolean = false) {
        browseJob?.cancel()
        val prev = if (!forceCloseAll) previousArtistDetail else null
        if (prev != null) {
            previousArtistDetail = null
            _uiState.update {
                it.copy(
                    ytmBrowseOpen = true,
                    ytmBrowseIsArtist = true,
                    ytmBrowseLoading = false,
                    ytmBrowseDetail = prev,
                    ytmBrowseError = null,
                )
            }
            return
        }
        previousArtistDetail = null
        _uiState.update {
            it.copy(
                ytmBrowseOpen = false,
                ytmBrowseIsArtist = false,
                ytmBrowseDetail = null,
                ytmBrowseError = null,
            )
        }
    }

    fun toggleBookmarkArtist(browseId: String, name: String, artworkUrl: String?) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        var saved = false
        persistStore { st ->
            val exists = st.bookmarkedArtists.any {
                it.id == browseId || it.name.equals(cleanName, ignoreCase = true)
            }
            saved = !exists
            val next = if (exists) {
                st.bookmarkedArtists.filterNot {
                    it.id == browseId || it.name.equals(cleanName, ignoreCase = true)
                }
            } else {
                listOf(
                    ArtistSummary(
                        id = browseId.ifBlank { "artist-${cleanName.lowercase().replace(Regex("\\s+"), "-")}" },
                        name = cleanName,
                        artworkUrl = artworkUrl,
                    ),
                ) + st.bookmarkedArtists
            }
            st.copy(bookmarkedArtists = next)
        }
        showNotice(if (saved) "Saved $cleanName to bookmarks." else "Removed $cleanName from bookmarks.")
    }

    fun shuffleArtistTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) {
            showNotice("No songs available to shuffle.")
            return
        }
        val pool = tracks.shuffled()
        _uiState.update { it.copy(shuffle = true) }
        playTrack(pool.first(), pool)
    }

    fun startArtistRadio(detail: YtmBrowseDetail, fallbackLibraryTracks: List<Track>) {
        val seed = (detail.tracks + fallbackLibraryTracks).firstOrNull { !it.youtubeVideoId.isNullOrBlank() }
        if (seed != null) {
            startRadio(seed)
            return
        }
        val pool = (detail.tracks + fallbackLibraryTracks).distinctBy { it.id }
        if (pool.isNotEmpty()) {
            shuffleArtistTracks(pool)
        } else {
            showNotice("No tracks available for artist radio.")
        }
    }

    fun startCollectionRadio(tracks: List<Track>) {
        val seed = tracks.firstOrNull { !it.youtubeVideoId.isNullOrBlank() }
        if (seed != null) {
            startRadio(seed)
            return
        }
        if (tracks.isNotEmpty()) {
            shuffleArtistTracks(tracks)
        } else {
            showNotice("No tracks available for radio.")
        }
    }

    fun refreshHome() {
        if (OfflineMode.enabled) {
            _uiState.update { it.copy(isHomeRefreshing = false) }
            loadMusicFeed()
            showNotice("Offline mode enabled — refreshed saved music.")
            return
        }
        homeMoodCache.clear()
        similarToCache.clear()
        val state = _uiState.value
        val activeMood = state.homeSelectedMoodLabel
        val activeYtmMood = state.ytmSelectedMood
        _uiState.update { it.copy(isHomeRefreshing = true) }
        loadYtmShelves(isPullRefresh = true)
        if (!activeMood.equals("All", ignoreCase = true)) {
            selectHomeMood(activeMood, forceRefresh = true)
        }
        if (activeYtmMood != null) {
            selectYtmMood(activeYtmMood, forceRefresh = true)
        }
    }

    fun loadYtmShelves(isPullRefresh: Boolean = false) {
        if (OfflineMode.enabled) {
            _uiState.update {
                it.copy(
                    ytmHomeLoading = false,
                    ytmExploreLoading = false,
                    isLoadingMusic = false,
                    isHomeRefreshing = false,
                )
            }
            return
        }
        ytmFeedJob?.cancel()
        val countryCode = _uiState.value.store.settings.exploreCountryCode
        ytmFeedJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    ytmHomeLoading = true,
                    ytmExploreLoading = true,
                    isLoadingMusic = !isPullRefresh && it.feedTracks.isEmpty(),
                    loadError = null,
                )
            }
            try {
                val homeDef = async { ytmClient.fetchHome() }
                val exploreDef = async { ytmClient.fetchExplore(countryCode) }
                val libraryDef = if (ytmAuthManager.isAuthenticated()) {
                    async { runCatching { ytmClient.fetchLibrary() }.getOrNull() }
                } else null
                val home = homeDef.await()
                val explore = exploreDef.await()
                val library = libraryDef?.await()
                rawHome = home
                rawExplore = explore
                rawGuestFeed = MusicApi.buildGuestMusicFeed(home, explore)
                offlinePool = emptyList()
                if (library != null && !library.authExpired && library.error.isNullOrBlank()) {
                    _uiState.update { it.copy(ytmLibrary = library) }
                    if (library.likedSongs.isNotEmpty()) {
                        persistStore { st ->
                            val mergedIds = (library.likedSongs.map { it.id } + st.likedTrackIds).distinct()
                            val mergedTracks = (library.likedSongs + st.likedTracks).distinctBy { it.id }
                            st.copy(likedTrackIds = mergedIds, likedTracks = mergedTracks)
                        }
                    }
                }
                applyContentFilters()
                _uiState.update { state ->
                    val filteredTracks = state.feedTracks
                    state.copy(
                        ytmHome = rawHome.copy(
                            quickPicks = ContentFilter.apply(rawHome.quickPicks, state.store),
                            trending = ContentFilter.apply(rawHome.trending, state.store),
                            shelves = filterShelves(rawHome.shelves, state.store),
                        ),
                        ytmExplore = rawExplore.copy(
                            tracks = ContentFilter.apply(rawExplore.tracks, state.store),
                            shelves = filterShelves(rawExplore.shelves, state.store),
                            chartShelves = filterShelves(rawExplore.chartShelves, state.store),
                        ),
                        loadError = if (filteredTracks.isEmpty()) {
                            "Could not load live music charts. Check your connection and retry."
                        } else null,
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(
                        ytmHomeLoading = false,
                        ytmExploreLoading = false,
                        isLoadingMusic = false,
                        isHomeRefreshing = false,
                    )
                }
            }
        }
    }

    fun refreshTimeOfDayMix() {
        val st = _uiState.value
        val candidatePool = (st.allTracks + st.ytmHome.shelves.flatMap { it.tracks } + st.ytmExplore.tracks)
            .distinctBy { it.youtubeVideoId ?: it.id }
        val mix = DiscoveryMixBuilder.buildTimeOfDayMix(
            store = st.store,
            candidatePool = candidatePool,
        )
        _uiState.update { cur -> cur.copy(timeOfDayMix = mix.takeIf { it.tracks.isNotEmpty() }) }
    }

    fun playTimeOfDayMix(shuffleFirst: Boolean = false) {
        val mixTracks = _uiState.value.timeOfDayMix?.tracks.orEmpty()
        if (mixTracks.isEmpty()) return
        val ordered = if (shuffleFirst) mixTracks.shuffled() else mixTracks
        playTrack(ordered.first(), ordered)
    }

    fun refreshSimilarToShelves(
        forceRefresh: Boolean = false,
        explicitSeed: SimilarToSeed? = null,
    ) {
        val st = _uiState.value
        val fallbackPool = (st.allTracks + st.ytmHome.shelves.flatMap { it.tracks })
            .distinctBy { it.youtubeVideoId ?: it.id }
        val candidates = DiscoveryMixBuilder.buildSimilarToSeeds(
            currentTrack = st.currentTrack,
            store = st.store,
            fallbackTracks = fallbackPool,
        )
        if (candidates.isEmpty()) {
            _uiState.update {
                it.copy(
                    similarToState = SimilarToShelfState(candidates = emptyList(), shelves = emptyList(), loading = false),
                )
            }
            return
        }
        val chosenSeed = explicitSeed
            ?: st.similarToState.seed?.let { cur -> candidates.firstOrNull { it.videoId == cur.videoId } }
            ?: candidates.first()

        if (!forceRefresh) {
            val cached = similarToCache[chosenSeed.videoId]
            if (!cached.isNullOrEmpty()) {
                _uiState.update { cur ->
                    cur.copy(
                        similarToState = SimilarToShelfState(
                            seed = chosenSeed,
                            candidates = candidates,
                            shelves = filterShelves(cached, cur.store),
                            loading = false,
                            error = null,
                        ),
                    )
                }
                return
            }
        }
        if (OfflineMode.enabled) {
            _uiState.update { cur ->
                cur.copy(
                    similarToState = cur.similarToState.copy(
                        seed = chosenSeed,
                        candidates = candidates,
                        loading = false,
                    ),
                )
            }
            return
        }

        similarToJob?.cancel()
        _uiState.update { cur ->
            cur.copy(
                similarToState = cur.similarToState.copy(
                    seed = chosenSeed,
                    candidates = candidates,
                    loading = true,
                    error = null,
                ),
            )
        }
        similarToJob = viewModelScope.launch {
            val result = ytmClient.fetchRelatedShelves(
                videoId = chosenSeed.videoId,
                seedTitle = chosenSeed.subtitle.removePrefix("Based on ").trim(),
                seedArtist = chosenSeed.artistName,
            )
            result.fold(
                onSuccess = { fetched ->
                    similarToCache[chosenSeed.videoId] = fetched
                    _uiState.update { cur ->
                        cur.copy(
                            similarToState = SimilarToShelfState(
                                seed = chosenSeed,
                                candidates = candidates,
                                shelves = filterShelves(fetched, cur.store),
                                loading = false,
                                error = null,
                            ),
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { cur ->
                        cur.copy(
                            similarToState = cur.similarToState.copy(
                                seed = chosenSeed,
                                candidates = candidates,
                                loading = false,
                                error = err.message ?: "Could not load similar recommendations.",
                            ),
                        )
                    }
                },
            )
        }
    }

    fun cycleSimilarToSeed() {
        val st = _uiState.value.similarToState
        val candidates = st.candidates
        if (candidates.size <= 1) {
            refreshSimilarToShelves(forceRefresh = true)
            return
        }
        val currentIdx = candidates.indexOfFirst { it.videoId == st.seed?.videoId }
        val nextSeed = candidates[(currentIdx + 1) % candidates.size]
        refreshSimilarToShelves(forceRefresh = false, explicitSeed = nextSeed)
    }

    fun selectYtmMood(category: YtmMoodCategory, forceRefresh: Boolean = false) {
        if (!forceRefresh && _uiState.value.ytmSelectedMood?.label == category.label) {
            clearYtmMood()
            return
        }
        ytmMoodJob?.cancel()
        _uiState.update {
            it.copy(
                ytmSelectedMood = category,
                ytmMoodShelves = if (forceRefresh) it.ytmMoodShelves else emptyList(),
                ytmMoodLoading = true,
                ytmMoodError = null,
            )
        }
        ytmMoodJob = viewModelScope.launch {
            val res = ytmClient.fetchMoodShelves(category.browseId, category.params)
            res.fold(
                onSuccess = { shelves ->
                    val store = _uiState.value.store
                    _uiState.update {
                        it.copy(
                            ytmMoodShelves = filterShelves(shelves, store),
                            ytmMoodLoading = false,
                            ytmMoodError = if (shelves.isEmpty()) "No YouTube Music shelves returned for ${category.label}." else null,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            ytmMoodLoading = false,
                            ytmMoodError = err.message ?: "Could not load ${category.label} shelves from YouTube Music.",
                        )
                    }
                },
            )
        }
    }

    fun clearYtmMood() {
        ytmMoodJob?.cancel()
        _uiState.update {
            it.copy(
                ytmSelectedMood = null,
                ytmMoodShelves = emptyList(),
                ytmMoodLoading = false,
                ytmMoodError = null,
            )
        }
    }

    fun selectHomeMood(label: String, forceRefresh: Boolean = false) {
        val cleanLabel = label.trim()
        if (cleanLabel.isEmpty() || cleanLabel.equals("All", ignoreCase = true)) {
            clearHomeMood()
            return
        }
        val cacheKey = cleanLabel.lowercase()
        if (!forceRefresh) {
            val cached = homeMoodCache[cacheKey]
            if (!cached.isNullOrEmpty()) {
                homeMoodJob?.cancel()
                _uiState.update { st ->
                    st.copy(
                        homeSelectedMoodLabel = cleanLabel,
                        homeMoodShelves = filterShelves(cached, st.store),
                        homeMoodLoading = false,
                        homeMoodError = null,
                    )
                }
                return
            }
        }
        homeMoodJob?.cancel()
        _uiState.update {
            it.copy(
                homeSelectedMoodLabel = cleanLabel,
                homeMoodShelves = if (forceRefresh) it.homeMoodShelves else emptyList(),
                homeMoodLoading = true,
                homeMoodError = null,
            )
        }
        homeMoodJob = viewModelScope.launch {
            val synonyms = homeMoodSynonyms(cleanLabel)
            var categories = rawExplore.moodCategories
            if (categories.isEmpty()) {
                val explored = runCatching { ytmClient.fetchExplore() }.getOrNull()
                if (explored != null && explored.moodCategories.isNotEmpty()) {
                    rawExplore = explored
                    categories = explored.moodCategories
                }
            }
            val matchedCategory = categories.firstOrNull { cat ->
                val catLower = cat.label.lowercase()
                synonyms.any { syn -> catLower == syn || catLower.contains(syn) || syn.contains(catLower) }
            }
            var fetchedShelves: List<YtmShelf> = emptyList()
            var lastError: String? = null
            if (matchedCategory != null) {
                ytmClient.fetchMoodShelves(matchedCategory.browseId, matchedCategory.params)
                    .onSuccess { shelves -> fetchedShelves = shelves }
                    .onFailure { err -> lastError = err.message }
            }
            // Fallback to live YouTube Music search shelves if this region has no exact mood tile or it returned empty
            if (fetchedShelves.isEmpty()) {
                val searchRes = ytmClient.search("$cleanLabel music", YtmSearchFilter.ALL)
                val synthesized = buildList {
                    if (searchRes.songs.isNotEmpty()) {
                        add(
                            YtmShelf(
                                id = "hmood_songs_$cacheKey",
                                title = "$cleanLabel songs",
                                tracks = searchRes.songs,
                            ),
                        )
                    }
                    if (searchRes.playlists.isNotEmpty()) {
                        add(
                            YtmShelf(
                                id = "hmood_playlists_$cacheKey",
                                title = "$cleanLabel playlists",
                                playlists = searchRes.playlists,
                            ),
                        )
                    }
                    if (searchRes.albums.isNotEmpty()) {
                        add(
                            YtmShelf(
                                id = "hmood_albums_$cacheKey",
                                title = "$cleanLabel albums",
                                albums = searchRes.albums,
                            ),
                        )
                    }
                    if (searchRes.videos.isNotEmpty()) {
                        add(
                            YtmShelf(
                                id = "hmood_videos_$cacheKey",
                                title = "$cleanLabel videos",
                                tracks = searchRes.videos,
                            ),
                        )
                    }
                }
                if (synthesized.isNotEmpty()) {
                    fetchedShelves = synthesized
                } else if (!searchRes.error.isNullOrBlank()) {
                    lastError = searchRes.error
                }
            }
            if (fetchedShelves.isNotEmpty()) {
                homeMoodCache[cacheKey] = fetchedShelves
            }
            _uiState.update { st ->
                if (!st.homeSelectedMoodLabel.equals(cleanLabel, ignoreCase = true)) return@update st
                st.copy(
                    homeMoodShelves = filterShelves(fetchedShelves, st.store),
                    homeMoodLoading = false,
                    homeMoodError = if (fetchedShelves.isEmpty()) {
                        lastError ?: "Could not load $cleanLabel shelves from YouTube Music."
                    } else null,
                )
            }
        }
    }

    fun clearHomeMood() {
        homeMoodJob?.cancel()
        _uiState.update {
            it.copy(
                homeSelectedMoodLabel = "All",
                homeMoodShelves = emptyList(),
                homeMoodLoading = false,
                homeMoodError = null,
            )
        }
    }

    private fun homeMoodSynonyms(label: String): List<String> = when (label.lowercase()) {
        "relax" -> listOf("relax", "chill", "calm", "mellow")
        "sleep" -> listOf("sleep", "night", "lullaby", "ambient")
        "sad" -> listOf("sad", "heartbreak", "melancholy", "blue")
        "feel good" -> listOf("feel good", "happy", "good vibes", "upbeat")
        "energize" -> listOf("energize", "energy", "hype", "boost")
        "party" -> listOf("party", "club", "dance")
        "commute" -> listOf("commute", "drive", "driving", "road trip")
        "romance" -> listOf("romance", "romantic", "love")
        "focus" -> listOf("focus", "study", "concentration", "work")
        "workout" -> listOf("workout", "gym", "fitness", "training")
        else -> listOf(label.lowercase())
    }

    fun loadMusicFeed() {
        if (OfflineMode.enabled) {
            // Offline-first: build the feed from downloads, cache, and local imports.
            rawGuestFeed = null
            offlinePool = (audioCache.downloadedTracks() + audioCache.cachedTracks() + _uiState.value.store.localTracks)
                .distinctBy { it.id }
            val pool = ContentFilter.apply(offlinePool, _uiState.value.store)
            _uiState.update { state ->
                state.copy(
                    feedTracks = pool.take(30),
                    isLoadingMusic = false,
                    loadError = null,
                )
            }
            return
        }
        loadYtmShelves()
    }

    private fun innerAudioQuality(): AudioQuality =
        when (_uiState.value.store.settings.audioQuality) {
            AudioQualityPreference.AUTO -> AudioQuality.AUTO
            AudioQualityPreference.HIGH -> AudioQuality.HIGH
            AudioQualityPreference.LOW -> AudioQuality.LOW
        }

    private fun filterShelves(shelves: List<YtmShelf>, store: StoredState): List<YtmShelf> =
        shelves.mapNotNull { shelf ->
            val filteredTracks = ContentFilter.apply(shelf.tracks, store)
            val emptied = shelf.tracks.isNotEmpty() && filteredTracks.isEmpty() &&
                shelf.playlists.isEmpty() && shelf.albums.isEmpty() && shelf.artists.isEmpty()
            if (emptied) null else shelf.copy(tracks = filteredTracks)
        }

    /**
     * Recomputes all filtered views of the raw YTM feed, search results and offline pool
     * after content filters or blocklists change.
     */
    private fun applyContentFilters() {
        val store = _uiState.value.store
        val feed = rawGuestFeed
        val filteredFeed = feed?.let { f ->
            f.copy(
                tracks = ContentFilter.apply(f.tracks, store),
                quickPicks = ContentFilter.apply(f.quickPicks, store),
                trending = ContentFilter.apply(f.trending, store),
                artists = f.artists.filter { artist ->
                    store.blockedArtists.none { it.equals(artist.name.trim(), ignoreCase = true) }
                },
            )
        }
        val filteredHome = rawHome.copy(
            quickPicks = ContentFilter.apply(rawHome.quickPicks, store),
            trending = ContentFilter.apply(rawHome.trending, store),
            shelves = filterShelves(rawHome.shelves, store),
        )
        val filteredExplore = rawExplore.copy(
            tracks = ContentFilter.apply(rawExplore.tracks, store),
            shelves = filterShelves(rawExplore.shelves, store),
            chartShelves = filterShelves(rawExplore.chartShelves, store),
        )
        val filteredOfflinePool = ContentFilter.apply(offlinePool, store)
        val filteredSearchSongs = ContentFilter.apply(rawSearchSongs, store)
        val filteredSearchVideos = ContentFilter.apply(rawSearchVideos, store)
        _uiState.update { state ->
            state.copy(
                ytmHome = filteredHome,
                ytmExplore = filteredExplore,
                feedTracks = when {
                    filteredFeed != null -> filteredFeed.tracks
                    offlinePool.isNotEmpty() -> filteredOfflinePool.take(30)
                    else -> state.feedTracks
                },
                guestQuickPicks = filteredFeed?.quickPicks ?: state.guestQuickPicks,
                guestTrending = filteredFeed?.trending ?: state.guestTrending,
                guestPlaylists = filteredFeed?.playlists ?: state.guestPlaylists,
                subscribedArtists = filteredFeed?.artists ?: state.subscribedArtists,
                searchYtmResults = state.searchYtmResults.copy(
                    songs = filteredSearchSongs,
                    videos = filteredSearchVideos,
                ),
                searchLocalResults = ContentFilter.apply(state.searchLocalResults, store),
            )
        }
    }

    fun refreshLyrics() {
        val current = _uiState.value.currentTrack ?: return
        fetchLyricsFor(current, force = true)
    }

    private fun fetchLyricsFor(track: Track, force: Boolean = false) {
        lyricsJob?.cancel()
        lyricsTransformJob?.cancel()
        val knownOffset = lyricsRepository.getOffset(track.id)
        _uiState.update {
            it.copy(
                lyrics = emptyList(),
                lyricsAgents = emptyMap(),
                loadingLyrics = true,
                lyricOffsetMs = knownOffset,
                lyricsProvider = null,
                lyricsWordSynced = false,
                lyricTranslations = emptyList(),
                lyricRomanizations = emptyList(),
                lyricsTranslating = false,
            )
        }
        lyricsJob = viewModelScope.launch {
            val videoId = track.youtubeVideoId
            val result = lyricsRepository.fetch(
                track = track,
                force = force,
                subtitleLyricsDocument = videoId?.takeIf { it.isNotBlank() }?.let { id ->
                    suspend { ytmClient.fetchSubtitleLyricsDocument(id).getOrNull() }
                },
                officialLyricsDocument = videoId?.takeIf { it.isNotBlank() }?.let { id ->
                    suspend { ytmClient.fetchYtmLyricsDocument(id, track.durationMs).getOrNull() }
                },
                onInterimResult = { interim ->
                    _uiState.update { st ->
                        if (st.currentTrack?.id == track.id && interim.lines.isNotEmpty()) {
                            st.copy(
                                lyrics = interim.lines,
                                lyricsAgents = interim.agents,
                                loadingLyrics = false,
                                lyricsProvider = interim.provider.takeIf { it.isNotBlank() },
                                lyricsWordSynced = interim.wordSynced,
                                lyricOffsetMs = interim.offsetMs,
                            )
                        } else st
                    }
                },
            )
            _uiState.update { st ->
                if (st.currentTrack?.id == track.id) {
                    st.copy(
                        lyrics = result.lines,
                        lyricsAgents = result.agents,
                        loadingLyrics = false,
                        lyricsProvider = result.provider.takeIf { it.isNotBlank() },
                        lyricsWordSynced = result.wordSynced,
                        lyricOffsetMs = result.offsetMs,
                        lyricsCacheCount = lyricsRepository.count(),
                    )
                } else st
            }
            if (_uiState.value.currentTrack?.id == track.id) {
                refreshLyricsTransforms()
            }
        }
    }

    /** Downloads translated and/or romanized lyrics according to current settings. */
    private fun refreshLyricsTransforms() {
        lyricsTransformJob?.cancel()
        val st = _uiState.value
        val settings = st.store.settings
        val lines = st.lyrics.map { it.text }
        val wantTranslation = settings.lyricsTranslationLanguage.isNotBlank()
        val wantRomanization = settings.lyricsRomanize
        if (lines.isEmpty() || (!wantTranslation && !wantRomanization) || OfflineMode.enabled) {
            _uiState.update {
                it.copy(
                    lyricTranslations = emptyList(),
                    lyricRomanizations = emptyList(),
                    lyricsTranslating = false,
                )
            }
            return
        }
        val trackId = st.currentTrack?.id
        _uiState.update { it.copy(lyricsTranslating = true) }
        lyricsTransformJob = viewModelScope.launch {
            val translations = if (wantTranslation) {
                LyricsTranslation.translate(lines, settings.lyricsTranslationLanguage).orEmpty()
            } else emptyList()
            val romanizations = if (wantRomanization) {
                LyricsTranslation.romanize(lines).orEmpty()
            } else emptyList()
            _uiState.update { current ->
                if (current.currentTrack?.id == trackId && current.lyrics == st.lyrics) {
                    current.copy(
                        lyricTranslations = translations,
                        lyricRomanizations = romanizations,
                        lyricsTranslating = false,
                    )
                } else current
            }
        }
    }

    fun selectSection(section: RailSection) {
        _uiState.update { state ->
            when (section) {
                RailSection.QUICK_PICKS -> state.copy(activeTab = NavTab.HOME)
                RailSection.SEARCH -> state.copy(activeTab = NavTab.SEARCH)
                RailSection.SETTINGS -> state.copy(
                    lastTabBeforeSettings = if (state.activeTab != NavTab.SETTINGS) state.activeTab else state.lastTabBeforeSettings,
                    activeTab = NavTab.SETTINGS,
                )
                RailSection.PLAYLISTS -> state.copy(libraryTab = LibTab.PLAYLISTS, activeTab = NavTab.LIBRARY)
                RailSection.ARTISTS -> state.copy(libraryTab = LibTab.ARTISTS, activeTab = NavTab.LIBRARY)
                RailSection.LIBRARY -> state.copy(libraryTab = LibTab.SONGS, activeTab = NavTab.LIBRARY)
            }
        }
    }

    fun setLibraryTab(tab: LibTab) {
        _uiState.update { it.copy(libraryTab = tab) }
    }

    fun navigateBackFromSettings() {
        _uiState.update { st ->
            val target = if (st.lastTabBeforeSettings == NavTab.SETTINGS) NavTab.HOME else st.lastTabBeforeSettings
            st.copy(activeTab = target)
        }
    }

    private fun prepareQueue(track: Track, nextQueue: List<Track>?, st: UsicUiState): List<Track> {
        val base = nextQueue?.takeIf { it.isNotEmpty() } ?: st.queue
        if (!(st.shuffle && st.store.settings.spreadShuffle)) return base
        val withTrack = if (base.any { it.id == track.id }) base else listOf(track) + base
        return if (withTrack.size > 2) SpreadShuffle.spread(withTrack, track.id) else withTrack
    }

    fun playTrack(track: Track, nextQueue: List<Track>? = null, useCrossfade: Boolean = false) {
        similarFetchJob?.cancel()
        similarFetchJob = null
        streamRenewalJob?.cancel()
        activeStream = null
        if (nextQueue != null) {
            _uiState.update { it.copy(autoFetchedQueueIds = emptySet()) }
        }
        ensurePlaybackService()
        userExplicitlyPaused = false
        val st = _uiState.value
        val resolvedFx = st.store.trackFx[track.id]
            ?: if (st.store.settings.audioFxChain) st.store.globalFx else AudioFx()
        val crossfadeMs = st.store.settings.crossfadeMs
        val shouldCrossfade = useCrossfade && crossfadeMs > 0 && audioEngine.isPlaying()
        val crossfadeCurve = st.store.settings.crossfadeCurve
        if (!shouldCrossfade) {
            audioEngine.applyFx(resolvedFx)
        }
        audioEngine.resetRecoveryBudget()
        consecutiveAutoSkips = 0
        stallRecoveries = 0
        stallRecoveriesFor = track.id
        crossfadeStartedFor = null
        scrobbleFiredFor = null
        scrobbleStartedAtMs = System.currentTimeMillis()
        sponsorSkippedKey = null
        val preparedQueue = prepareQueue(track, nextQueue, st).takeIf { it.isNotEmpty() }

        // Cache-first: a downloaded or previously cached copy plays instantly, even offline.
        if (track.source != TrackSource.LOCAL) {
            audioCache.findFile(track.id)?.let { file ->
                playFromCachedFile(track, file, preparedQueue, resolvedFx, shouldCrossfade, crossfadeMs.toLong(), crossfadeCurve)
                return
            }
        }

        if (OfflineMode.enabled) {
            showNotice("\"${track.title}\" is not available offline. Download it or disable offline mode.")
            if (st.store.settings.autoSkipOnError) {
                consecutiveAutoSkips++
                autoSkipOffline(track, preparedQueue ?: st.queue)
            }
            return
        }

        recordPlayHistory(track)

        if (track.source == TrackSource.YOUTUBE && !track.youtubeVideoId.isNullOrBlank()) {
            resolveAndPlayYouTubeTrack(
                track = track,
                nextQueue = preparedQueue,
                startMs = 0L,
                forceRefresh = false,
                isRefresh = false,
                useCrossfade = shouldCrossfade,
                crossfadeDurationMs = crossfadeMs.toLong(),
                crossfadeCurve = crossfadeCurve,
            )
            return
        }

        streamResolveJob?.cancel()
        if (shouldCrossfade) {
            audioEngine.crossfadeToTrack(
                track = track,
                crossfadeDurationMs = crossfadeMs.toLong(),
                curve = crossfadeCurve,
                startMs = 0L,
            )
            audioEngine.applyFx(resolvedFx)
        } else {
            audioEngine.loadTrack(track, autoPlay = true, startMs = 0L)
        }
        val actuallyPlaying = if (shouldCrossfade) true else audioEngine.isPlaying()
        _uiState.update {
            it.copy(
                currentTrack = track,
                queue = preparedQueue ?: it.queue,
                isPlaying = actuallyPlaying,
                isBuffering = !actuallyPlaying,
                activeFx = resolvedFx,
                positionMs = 0L,
                durationMs = track.durationMs,
                playerNotice = null,
            )
        }
        fetchLyricsFor(track)
        refreshTrackExtras(track)
        updateNowPlayingScrobble(track)
        savePlaybackSnapshot(playingOverride = true)
    }

    /** Plays a cached/downloaded file directly without touching the network. */
    private fun playFromCachedFile(
        track: Track,
        file: File,
        nextQueue: List<Track>?,
        resolvedFx: AudioFx,
        useCrossfade: Boolean = false,
        crossfadeDurationMs: Long = 0L,
        crossfadeCurve: com.usic.player.model.CrossfadeCurve = com.usic.player.model.CrossfadeCurve.EQUAL_POWER,
    ) {
        streamResolveJob?.cancel()
        streamRenewalJob?.cancel()
        activeStream = null
        val updated = track.copy(audioUrl = Uri.fromFile(file).toString())
        recordPlayHistory(track)
        if (useCrossfade && crossfadeDurationMs > 0L) {
            audioEngine.crossfadeToTrack(
                track = updated,
                crossfadeDurationMs = crossfadeDurationMs,
                curve = crossfadeCurve,
                startMs = 0L,
                overrideUrl = Uri.fromFile(file).toString(),
            )
            audioEngine.applyFx(resolvedFx)
        } else {
            audioEngine.loadTrack(updated, autoPlay = true, startMs = 0L, overrideUrl = Uri.fromFile(file).toString())
        }
        val isCrossfadeStart = useCrossfade && crossfadeDurationMs > 0L
        val actuallyPlaying = if (isCrossfadeStart) true else audioEngine.isPlaying()
        _uiState.update {
            it.copy(
                currentTrack = updated,
                queue = if (!nextQueue.isNullOrEmpty()) nextQueue else it.queue,
                isPlaying = actuallyPlaying,
                isBuffering = !actuallyPlaying,
                activeFx = resolvedFx,
                positionMs = 0L,
                durationMs = track.durationMs,
                playerNotice = null,
            )
        }
        fetchLyricsFor(track)
        refreshTrackExtras(track)
        updateNowPlayingScrobble(track)
    }

    /** Offline auto-skip: jumps to the next track that actually has a local copy. */
    private fun autoSkipOffline(track: Track, queue: List<Track>) {
        val candidates = queue.filter { it.id != track.id && it.source == TrackSource.LOCAL }
            .ifEmpty { queue.filter { it.id != track.id } }
        val next = candidates.firstOrNull { candidate ->
            candidate.source == TrackSource.LOCAL || audioCache.findFile(candidate.id) != null
        } ?: queue.firstOrNull { it.id != track.id && it.source == TrackSource.LOCAL }
        if (next != null) {
            playTrack(next, queue)
        } else {
            showNotice("Nothing else is available offline.")
        }
    }

    private fun updateNowPlayingScrobble(track: Track) {
        val targets = scrobbleTargets()
        if (targets.any) {
            viewModelScope.launch {
                scrobbleManager.updateNowPlaying(track, targets)
            }
        }
    }

    /** Fetches Return YouTube Dislike votes and SponsorBlock segments for [track]. */
    private fun refreshTrackExtras(track: Track) {
        extrasJob?.cancel()
        sponsorSkippedKey = null
        if (_uiState.value.rydVotes != null || _uiState.value.sponsorSegments.isNotEmpty()) {
            _uiState.update { it.copy(rydVotes = null, sponsorSegments = emptyList()) }
        }
        val videoId = track.youtubeVideoId?.takeIf { it.isNotBlank() } ?: return
        if (OfflineMode.enabled) return
        val settings = _uiState.value.store.settings
        val loadRyd = settings.rydEnabled
        val sponsorCategories = if (settings.sponsorBlockEnabled) settings.sponsorBlockCategories else emptyList()
        if (!loadRyd && sponsorCategories.isEmpty()) return
        extrasJob = viewModelScope.launch {
            if (sponsorCategories.isNotEmpty()) {
                val segments = SponsorBlock.segments(videoId, sponsorCategories)
                if (_uiState.value.currentTrack?.youtubeVideoId == videoId) {
                    _uiState.update { it.copy(sponsorSegments = segments) }
                }
            }
            if (loadRyd) {
                val votes = ReturnYouTubeDislike.votes(videoId)
                if (_uiState.value.currentTrack?.youtubeVideoId == videoId) {
                    _uiState.update { it.copy(rydVotes = votes) }
                }
            }
        }
    }

    private fun resolveAndPlayYouTubeTrack(
        track: Track,
        nextQueue: List<Track>?,
        startMs: Long,
        forceRefresh: Boolean,
        isRefresh: Boolean,
        invalidateAttestation: Boolean = false,
        autoPlay: Boolean = true,
        useCrossfade: Boolean = false,
        crossfadeDurationMs: Long = 0L,
        crossfadeCurve: com.usic.player.model.CrossfadeCurve = com.usic.player.model.CrossfadeCurve.EQUAL_POWER,
        excludeProfiles: Set<String> = emptySet(),
        preferHlsFallback: Boolean = false,
    ) {
        val videoId = track.youtubeVideoId ?: return
        if (!isRefresh && videoId != failedStreamVideoId) {
            failedStreamProfiles.clear()
            failedStreamVideoId = null
            this.preferHlsFallback = false
        }
        streamResolveJob?.cancel()
        streamRenewalJob?.cancel()
        activeStream = null
        val st = _uiState.value
        val previousTrackId = st.currentTrack?.id
        val resolvedFx = st.store.trackFx[track.id]
            ?: if (st.store.settings.audioFxChain) st.store.globalFx else AudioFx()

        if (!isRefresh && preloadedStream?.first == videoId &&
            preloadedSessionKey != PlaybackSessionFingerprint.currentKey()
        ) {
            preloadedStream = null
            preloadedSessionKey = null
        }
        val cachedPreload = if (
            !forceRefresh && !isRefresh &&
            preloadedStream?.first == videoId &&
            preloadedSessionKey == PlaybackSessionFingerprint.currentKey()
        ) {
            preloadedStream?.second
        } else null
        if (cachedPreload != null) {
            preloadedStream = null
            preloadedSessionKey = null
        }

        fun startWithStream(stream: com.usic.player.data.ytm.ResolvedStream) {
            val updatedTrack = track.copy(
                durationMs = if (stream.durationMs > 0L) stream.durationMs else track.durationMs,
                qualityLabel = stream.qualityLabel,
            )
            val loadedOk = if (useCrossfade && crossfadeDurationMs > 0L && autoPlay) {
                audioEngine.crossfadeToTrack(
                    track = updatedTrack,
                    crossfadeDurationMs = crossfadeDurationMs,
                    curve = crossfadeCurve,
                    startMs = startMs,
                    overrideUrl = stream.audioUrl,
                    requestHeaders = stream.requestHeaders,
                    rangeChunkBytes = stream.rangeChunkBytes,
                    contentLength = stream.contentLength,
                    transport = stream.transport,
                    mimeType = stream.mimeType,
                    sabr = stream.sabr,
                    profileId = stream.profileId,
                    clientUsed = stream.clientUsed,
                )
                audioEngine.applyFx(resolvedFx)
                true
            } else {
                audioEngine.loadTrack(
                    track = updatedTrack,
                    autoPlay = autoPlay,
                    startMs = startMs,
                    overrideUrl = stream.audioUrl,
                    requestHeaders = stream.requestHeaders,
                    isRefresh = isRefresh,
                    rangeChunkBytes = stream.rangeChunkBytes,
                    contentLength = stream.contentLength,
                    transport = stream.transport,
                    mimeType = stream.mimeType,
                    sabr = stream.sabr,
                    profileId = stream.profileId,
                    clientUsed = stream.clientUsed,
                )
            }
            if (!loadedOk) {
                _uiState.update { state ->
                    if (state.currentTrack?.id == track.id) {
                        state.copy(isBuffering = false, isPlaying = false)
                    } else state
                }
                return
            }
            activeStream = stream
            val actuallyPlaying = if (useCrossfade && crossfadeDurationMs > 0L && autoPlay) true else audioEngine.isPlaying()
            _uiState.update { state ->
                if (state.currentTrack?.id == track.id || useCrossfade) {
                    state.copy(
                        currentTrack = updatedTrack,
                        queue = if (!nextQueue.isNullOrEmpty()) nextQueue else state.queue,
                        durationMs = updatedTrack.durationMs,
                        positionMs = startMs,
                        activeFx = resolvedFx,
                        isBuffering = autoPlay && !actuallyPlaying,
                        isPlaying = if (autoPlay) actuallyPlaying else false,
                        streamCacheCount = ytmClient.getStreamCacheSize(),
                        playerNotice = null,
                    )
                } else state
            }
            if (useCrossfade) {
                fetchLyricsFor(updatedTrack)
                refreshTrackExtras(updatedTrack)
                updateNowPlayingScrobble(updatedTrack)
            }
            if (autoPlay && st.store.settings.audioCacheEnabled) {
                cacheStreamInBackground(updatedTrack, stream)
            }
        }

        if (cachedPreload != null && useCrossfade) {
            startWithStream(cachedPreload)
            return
        }

        if (!useCrossfade) {
            // Stop previous track deck immediately when switching to a new track so stale audio
            // and positions never bleed into the loading track's lyrics.
            if (!isRefresh && previousTrackId != track.id) {
                audioEngine.stopForLoading()
            }
            _uiState.update {
                it.copy(
                    currentTrack = track,
                    queue = if (!nextQueue.isNullOrEmpty()) nextQueue else it.queue,
                    isBuffering = true,
                    isPlaying = false,
                    activeFx = resolvedFx,
                    positionMs = startMs,
                    durationMs = track.durationMs,
                    playerNotice = null,
                )
            }
            if (!isRefresh) {
                fetchLyricsFor(track)
            }
            if (!isRefresh || previousTrackId != track.id) {
                refreshTrackExtras(track)
            }
        }

        streamResolveJob = viewModelScope.launch {
            if (invalidateAttestation) {
                runCatching { ytmClient.invalidatePoTokenAttestation() }
            }
            val result = if (cachedPreload != null) {
                StreamResolutionResult.Success(cachedPreload)
            } else {
                ytmClient.resolveAudioStream(
                    videoId = videoId,
                    forceRefresh = forceRefresh,
                    quality = innerAudioQuality(),
                    excludeProfiles = excludeProfiles,
                    preferHlsFallback = preferHlsFallback,
                )
            }
            when (result) {
                is StreamResolutionResult.Success -> startWithStream(result.stream)
                is StreamResolutionResult.Error -> {
                    if (!useCrossfade) {
                        _uiState.update { state ->
                            if (state.currentTrack?.id == track.id) {
                                state.copy(isBuffering = false, isPlaying = false)
                            } else state
                        }
                    }
                    val outcome = handleTrackResolutionError(
                        error = result,
                        autoSkipOnError = st.store.settings.autoSkipOnError,
                        isRefresh = isRefresh,
                        consecutiveAutoSkips = consecutiveAutoSkips,
                    )
                    showNotice(outcome.notice)
                    if (outcome.shouldAutoSkip) {
                        consecutiveAutoSkips++
                        handleNext()
                    }
                }
            }
        }
    }

    private fun handlePlaybackStreamFailure(
        track: Track,
        resumePosMs: Long,
        failure: com.usic.player.audio.StreamFailureContext,
        forceAttestation: Boolean = false,
    ) {
        val videoId = track.youtubeVideoId
        val category = failure.category
        val isTokenIssue = category == PlaybackFailureCategory.TOKEN ||
            category == PlaybackFailureCategory.SABR_ATTESTATION
        val isForbidden = failure.httpStatusCode in setOf(401, 403, 410) ||
            category == PlaybackFailureCategory.CDN_FORBIDDEN ||
            category == PlaybackFailureCategory.URL_EXPIRED
        ytmClient.recordStreamFailure(failure.profileId, failure.clientUsed, isForbidden = isForbidden)
        if (isTokenIssue) WebPoTokenHealth.recordRejection()
        if (failedStreamVideoId != videoId) {
            failedStreamProfiles.clear()
            failedStreamVideoId = videoId
            preferHlsFallback = false
        }
        failure.profileId?.takeIf { it.isNotBlank() }?.let { profile ->
            failedStreamProfiles += profile
            val baseProfile = profile.substringBefore("__")
            if (baseProfile.isNotBlank()) failedStreamProfiles += baseProfile
        }
        failure.clientUsed?.takeIf { it.isNotBlank() }?.let { failedStreamProfiles += it }
        if ((failure.httpStatusCode == 403 || category == PlaybackFailureCategory.CDN_FORBIDDEN) &&
            failure.transport == com.usic.player.data.ytm.StreamTransport.PROGRESSIVE
        ) {
            preferHlsFallback = true
        }
        val shouldInvalidateAttestation = forceAttestation || isTokenIssue ||
            (
                failure.refreshAttempt >= 2 &&
                    (failure.httpStatusCode == 403 || category == PlaybackFailureCategory.CDN_FORBIDDEN)
            )
        showNotice(
            when {
                isTokenIssue -> "Switching to a tokenless stream…"
                shouldInvalidateAttestation -> "Refreshing stream authorization…"
                else -> "Trying another stream…"
            },
        )
        resolveAndPlayYouTubeTrack(
            track = track,
            nextQueue = null,
            startMs = resumePosMs,
            forceRefresh = true,
            isRefresh = true,
            invalidateAttestation = shouldInvalidateAttestation,
            excludeProfiles = failedStreamProfiles.toSet(),
            preferHlsFallback = preferHlsFallback,
        )
    }

    private fun maybeRenewCurrentStream(
        st: UsicUiState,
        track: Track,
        pos: Long,
        dur: Long,
    ) {
        if (track.source != TrackSource.YOUTUBE || OfflineMode.enabled) return
        val stream = activeStream ?: return
        if (stream.videoId != track.youtubeVideoId) return
        if (!TokenlessStreamRenewal.canRenewNow(stream, pos, dur, st.isPlaying)) return
        if (streamRenewalJob?.isActive == true) return
        val streamKey = "${stream.videoId}|${stream.profileId}|${stream.audioUrl}"
        if (renewalAttemptedKey != streamKey) {
            renewalAttemptedKey = streamKey
            renewalNextAttemptAtMs = 0L
            renewalAttempts = 0
        }
        val now = System.currentTimeMillis()
        if (renewalAttempts >= TokenlessStreamRenewal.MAX_ATTEMPTS) return
        if (now < renewalNextAttemptAtMs) return
        renewalAttempts++
        renewalNextAttemptAtMs = now + TokenlessStreamRenewal.RETRY_DELAY_MS
        val videoId = track.youtubeVideoId ?: return
        streamRenewalJob = viewModelScope.launch {
            val result =
                withTimeoutOrNull(TokenlessStreamRenewal.RESOLVE_TIMEOUT_MS) {
                    runCatching {
                        ytmClient.resolveAudioStream(
                            videoId = videoId,
                            forceRefresh = true,
                            quality = innerAudioQuality(),
                            excludeProfiles = TokenlessStreamRenewal.renewalExclusions(stream),
                        )
                    }.getOrNull()
                }
            val fresh = (result as? StreamResolutionResult.Success)?.stream ?: return@launch
            if (fresh.videoId != videoId) return@launch
            if (TokenlessStreamRenewal.needsRenewal(fresh)) return@launch
            val latest = _uiState.value
            if (latest.currentTrack?.id != track.id) return@launch
            val current = activeStream
            if (current == null || current.profileId != stream.profileId || current.audioUrl != stream.audioUrl) {
                return@launch
            }
            val resumeMs = audioEngine.getPositionMs().coerceAtLeast(0L)
            val updatedTrack = track.copy(
                durationMs = if (fresh.durationMs > 0L) fresh.durationMs else track.durationMs,
                qualityLabel = fresh.qualityLabel,
            )
            val ok = audioEngine.loadTrack(
                track = updatedTrack,
                autoPlay = true,
                startMs = resumeMs,
                overrideUrl = fresh.audioUrl,
                requestHeaders = fresh.requestHeaders,
                isRefresh = true,
                rangeChunkBytes = fresh.rangeChunkBytes,
                contentLength = fresh.contentLength,
                transport = fresh.transport,
                mimeType = fresh.mimeType,
                sabr = fresh.sabr,
                profileId = fresh.profileId,
                clientUsed = fresh.clientUsed,
            )
            if (!ok) return@launch
            activeStream = fresh
            _uiState.update { state ->
                if (state.currentTrack?.id == track.id) {
                    state.copy(
                        currentTrack = updatedTrack,
                        durationMs = updatedTrack.durationMs,
                        positionMs = resumeMs,
                        streamCacheCount = ytmClient.getStreamCacheSize(),
                    )
                } else state
            }
        }
    }

    /** Read-through audio cache: mirrors the resolved stream into the on-device cache. */
    private fun cacheStreamInBackground(track: Track, stream: com.usic.player.data.ytm.ResolvedStream) {
        if (!inFlightCaches.add(track.id)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                audioCache.downloadStream(
                    track = track,
                    stream = stream,
                    downloaded = false,
                    provider = stream.clientUsed.ifBlank { "YouTube Music" },
                )
            } catch (_: Exception) {
                // Cache write failures never interrupt playback.
            } finally {
                inFlightCaches.remove(track.id)
                refreshCacheStats()
            }
        }
    }

    fun togglePlayPause() {
        val st = _uiState.value
        val currentTrack = st.currentTrack ?: return
        if (st.isPlaying) {
            userExplicitlyPaused = true
            audioEngine.pause()
            _uiState.update { it.copy(isPlaying = false) }
            savePlaybackSnapshot(playingOverride = false)
        } else {
            userExplicitlyPaused = false
            ensurePlaybackService()
            if (audioEngine.currentTrackId() != currentTrack.id || !audioEngine.hasLoadedTrack()) {
                if (streamResolveJob?.isActive == true) {
                    _uiState.update { it.copy(isBuffering = true) }
                } else {
                    playTrack(currentTrack)
                }
                return
            }
            audioEngine.play()
            audioEngine.cancelVolumeFadeAndRestore()
            val actuallyPlaying = audioEngine.isPlaying()
            _uiState.update { it.copy(isPlaying = actuallyPlaying, isBuffering = !actuallyPlaying) }
            savePlaybackSnapshot(playingOverride = true)
        }
    }

    /** Stops playback completely and clears the active track so nothing is playing. */
    fun stopPlayback() {
        userExplicitlyPaused = true
        streamResolveJob?.cancel()
        streamResolveJob = null
        lyricsJob?.cancel()
        lyricsJob = null
        lyricsTransformJob?.cancel()
        lyricsTransformJob = null
        preloadJob?.cancel()
        preloadJob = null
        similarFetchJob?.cancel()
        similarFetchJob = null
        streamRenewalJob?.cancel()
        streamRenewalJob = null
        extrasJob?.cancel()
        extrasJob = null
        activeStream = null
        preloadedVideoId = null
        preloadedStream = null
        preloadedSessionKey = null
        crossfadeStartedFor = null
        stallSinceMs = 0L
        stallRecoveries = 0
        stallRecoveriesFor = null
        consecutiveAutoSkips = 0
        sponsorSkippedKey = null

        _uiState.update {
            it.copy(
                currentTrack = null,
                queue = emptyList(),
                autoFetchedQueueIds = emptySet(),
                isPlaying = false,
                isBuffering = false,
                isCrossfading = false,
                positionMs = 0L,
                durationMs = 0L,
                playerExpanded = false,
                effectsOpen = false,
                eqOpen = false,
                lyrics = emptyList(),
                lyricsAgents = emptyMap(),
                loadingLyrics = false,
                lyricOffsetMs = 0L,
                lyricsProvider = null,
                lyricsWordSynced = false,
                lyricTranslations = emptyList(),
                lyricRomanizations = emptyList(),
                lyricsTranslating = false,
                sleepTimer = SleepTimerState(),
                rydVotes = null,
                sponsorSegments = emptyList(),
            )
        }

        audioEngine.stopPlayback()
        stopPlaybackService()
        viewModelScope.launch(Dispatchers.IO) {
            playbackStore.clear()
        }
    }

    fun handleNext() {
        val st = _uiState.value
        val q = st.queue
        val cur = st.currentTrack ?: return
        if (q.isEmpty()) return
        if (st.repeat == RepeatMode.ONE) {
            audioEngine.seekTo(0L)
            audioEngine.play()
            _uiState.update { it.copy(positionMs = 0L, isPlaying = true) }
            return
        }
        val useCrossfade = st.store.settings.crossfadeOnSkip && st.store.settings.crossfadeMs > 0
        val idx = q.indexOfFirst { it.id == cur.id }
        val atEndOfQueue = idx == -1 || idx >= q.lastIndex || q.size <= 1
        if (atEndOfQueue &&
            st.repeat == RepeatMode.OFF &&
            (!st.shuffle || q.size <= 1) &&
            !OfflineMode.enabled &&
            !cur.youtubeVideoId.isNullOrBlank()
        ) {
            fetchSimilarAndAdvance(cur, useCrossfade)
            return
        }
        val nextIdx = if (st.shuffle && q.size > 1 && !st.store.settings.spreadShuffle) {
            var r = idx
            while (r == idx) r = (0 until q.size).random()
            r
        } else {
            (idx + 1) % q.size
        }
        playTrack(
            q[nextIdx],
            useCrossfade = useCrossfade,
        )
    }

    private fun fetchSimilarAndAdvance(seedTrack: Track, useCrossfade: Boolean) {
        val videoId = seedTrack.youtubeVideoId?.takeIf { it.isNotBlank() } ?: return
        if (similarFetchJob?.isActive == true) return
        _uiState.update { it.copy(radioLoading = true) }
        similarFetchJob = viewModelScope.launch {
            val result = ytmClient.fetchRadio(videoId)
            similarFetchJob = null
            _uiState.update { it.copy(radioLoading = false) }
            val latest = _uiState.value
            if (latest.currentTrack?.id != seedTrack.id) return@launch
            val existingQueue = latest.queue
            val existingIds = existingQueue.mapTo(HashSet()) { it.id }
            val similar = result.getOrNull().orEmpty()
                .let { ContentFilter.apply(it, latest.store) }
                .filter { it.id != seedTrack.id }
            val fresh = similar.filter { it.id !in existingIds }
            val pickPool = fresh.ifEmpty { similar }
            if (pickPool.isNotEmpty()) {
                val mergedQueue = (existingQueue + fresh).distinctBy { it.id }
                val nextAutoIds = latest.autoFetchedQueueIds + fresh.map { it.id }
                playTrack(
                    track = pickPool.first(),
                    nextQueue = mergedQueue,
                    useCrossfade = useCrossfade,
                )
                _uiState.update { it.copy(autoFetchedQueueIds = nextAutoIds) }
            } else if (existingQueue.size > 1) {
                val idx = existingQueue.indexOfFirst { it.id == seedTrack.id }.coerceAtLeast(0)
                val nextIdx = (idx + 1) % existingQueue.size
                playTrack(existingQueue[nextIdx], useCrossfade = useCrossfade)
            } else {
                audioEngine.pause()
                _uiState.update { it.copy(isPlaying = false) }
                showNotice("No similar songs found right now.")
            }
        }
    }

    fun handlePrev() {
        val st = _uiState.value
        val cur = st.currentTrack ?: return
        if (audioEngine.getPositionMs() > 4000L) {
            audioEngine.seekTo(0L)
            _uiState.update { it.copy(positionMs = 0L) }
            return
        }
        val q = st.queue
        if (q.isEmpty()) return
        val idx = q.indexOfFirst { it.id == cur.id }.coerceAtLeast(0)
        val prevIdx = (idx - 1 + q.size) % q.size
        playTrack(
            q[prevIdx],
            useCrossfade = st.store.settings.crossfadeOnSkip && st.store.settings.crossfadeMs > 0,
        )
    }

    fun seekToFraction(fraction: Float) {
        val dur = _uiState.value.durationMs
        if (dur <= 0L) return
        val targetMs = (fraction.coerceIn(0f, 1f) * dur).toLong()
        audioEngine.seekTo(targetMs)
        _uiState.update { it.copy(positionMs = targetMs) }
        savePlaybackSnapshot()
    }

    fun toggleShuffle() {
        val st = _uiState.value
        val next = !st.shuffle
        val cur = st.currentTrack
        val nextQueue = if (next && st.store.settings.spreadShuffle && cur != null && st.queue.size > 2) {
            SpreadShuffle.spread(st.queue, cur.id)
        } else {
            st.queue
        }
        _uiState.update { it.copy(shuffle = next, queue = nextQueue) }
    }

    fun cycleRepeat() {
        _uiState.update {
            val next = when (it.repeat) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            it.copy(repeat = next)
        }
        audioEngine.onSessionStateChanged?.invoke()
    }

    fun cyclePlaybackMode() {
        val st = _uiState.value
        when {
            !st.shuffle && st.repeat == RepeatMode.OFF -> {
                val cur = st.currentTrack
                val nextQueue = if (st.store.settings.spreadShuffle && cur != null && st.queue.size > 2) {
                    SpreadShuffle.spread(st.queue, cur.id)
                } else {
                    st.queue
                }
                _uiState.update { it.copy(shuffle = true, repeat = RepeatMode.OFF, queue = nextQueue) }
                showNotice("Shuffle on")
            }
            st.shuffle -> {
                _uiState.update { it.copy(shuffle = false, repeat = RepeatMode.ALL) }
                showNotice("Repeat all")
            }
            st.repeat == RepeatMode.ALL -> {
                _uiState.update { it.copy(shuffle = false, repeat = RepeatMode.ONE) }
                showNotice("Repeat one")
            }
            else -> {
                _uiState.update { it.copy(shuffle = false, repeat = RepeatMode.OFF) }
                showNotice("Repeat & shuffle off")
            }
        }
    }

    fun setVolume(v: Float) {
        val clamped = v.coerceIn(0f, 1f)
        audioEngine.setVolume(clamped)
        _uiState.update { it.copy(volume = clamped) }
    }

    fun setPlayerExpanded(expanded: Boolean) {
        _uiState.update { it.copy(playerExpanded = expanded) }
    }

    fun setEffectsOpen(open: Boolean) {
        _uiState.update { it.copy(effectsOpen = open) }
    }

    fun setEqOpen(open: Boolean) {
        _uiState.update { it.copy(eqOpen = open) }
    }

    fun adjustLyricOffset(deltaMs: Long) {
        val trackId = _uiState.value.currentTrack?.id ?: return
        val next = if (deltaMs == 0L) 0L else _uiState.value.lyricOffsetMs + deltaMs
        _uiState.update { it.copy(lyricOffsetMs = next) }
        viewModelScope.launch(Dispatchers.IO) {
            lyricsRepository.setOffset(trackId, next)
        }
    }

    private fun resolveTrackById(trackId: String): Track? {
        val st = _uiState.value
        if (st.currentTrack?.id == trackId) return st.currentTrack
        st.allTracks.firstOrNull { it.id == trackId }?.let { return it }
        st.ytmBrowseDetail?.tracks?.firstOrNull { it.id == trackId }?.let { return it }
        st.playlistModalTracks.firstOrNull { it.id == trackId }?.let { return it }
        st.queue.firstOrNull { it.id == trackId }?.let { return it }
        st.searchYtmResults.songs.firstOrNull { it.id == trackId }?.let { return it }
        st.searchYtmResults.videos.firstOrNull { it.id == trackId }?.let { return it }
        st.searchLocalResults.firstOrNull { it.id == trackId }?.let { return it }
        st.ytmHome.shelves.forEach { shelf -> shelf.tracks.firstOrNull { it.id == trackId }?.let { return it } }
        st.ytmExplore.shelves.forEach { shelf -> shelf.tracks.firstOrNull { it.id == trackId }?.let { return it } }
        st.ytmMoodShelves.forEach { shelf -> shelf.tracks.firstOrNull { it.id == trackId }?.let { return it } }
        st.homeMoodShelves.forEach { shelf -> shelf.tracks.firstOrNull { it.id == trackId }?.let { return it } }
        return st.store.playHistory.firstOrNull { it.track.id == trackId }?.track
    }

    fun toggleLike(trackId: String) {
        val resolvedTrack = resolveTrackById(trackId)
        persistStore { st ->
            val removing = trackId in st.likedTrackIds
            val nextIds = if (removing) {
                st.likedTrackIds.filterNot { it == trackId }
            } else {
                listOf(trackId) + st.likedTrackIds
            }
            val nextTracks = if (removing) {
                st.likedTracks.filterNot { it.id == trackId }
            } else if (resolvedTrack != null) {
                (listOf(resolvedTrack) + st.likedTracks).distinctBy { it.id }
            } else {
                st.likedTracks
            }
            st.copy(likedTrackIds = nextIds, likedTracks = nextTracks)
        }
        // Keep the open Liked Songs playlist view live.
        val openPl = _uiState.value.selectedPlaylist
        if (openPl?.id == "smart-liked") {
            val updatedLiked = SmartPlaylists.build(_uiState.value.allTracks, _uiState.value.store)
                .firstOrNull { it.id == "smart-liked" }
            if (updatedLiked != null) {
                _uiState.update { it.copy(selectedPlaylist = updatedLiked, playlistModalTracks = updatedLiked.tracks) }
            }
        }
        if (trackId == _uiState.value.currentTrack?.id) {
            audioEngine.onSessionStateChanged?.invoke()
        }
    }

    fun togglePin(trackId: String) {
        persistStore { st ->
            val next = if (trackId in st.speedDialIds) {
                st.speedDialIds.filterNot { it == trackId }
            } else {
                listOf(trackId) + st.speedDialIds
            }
            st.copy(speedDialIds = next)
        }
    }

    fun feelingLucky() {
        val pool = _uiState.value.allTracks
        if (pool.isEmpty()) return
        val curId = _uiState.value.currentTrack?.id
        val candidates = pool.filterNot { it.id == curId }.ifEmpty { pool }
        val picked = candidates.random()
        _uiState.update { it.copy(shuffle = true) }
        playTrack(picked, pool)
    }

    fun openPlaylist(playlist: Playlist) {
        if (playlist.source.startsWith("youtube:")) {
            val browseId = playlist.source.removePrefix("youtube:")
            openYtmBrowse(browseId)
            return
        }
        val all = _uiState.value.allTracks
        val resolved = if (playlist.tracks.isNotEmpty()) {
            playlist.tracks
        } else {
            playlist.trackIds.mapNotNull { id -> all.find { it.id == id } }
        }
        _uiState.update { it.copy(selectedPlaylist = playlist, playlistModalTracks = resolved) }
    }

    fun closePlaylist() {
        _uiState.update { it.copy(selectedPlaylist = null, playlistModalTracks = emptyList()) }
    }

    fun playPlaylist(playlist: Playlist) {
        if (playlist.source.startsWith("youtube:") && playlist.tracks.isEmpty()) {
            val browseId = playlist.source.removePrefix("youtube:")
            viewModelScope.launch {
                val res = ytmClient.fetchBrowseDetail(browseId)
                res.onSuccess { detail ->
                    if (detail.tracks.isNotEmpty()) {
                        playTrack(detail.tracks.first(), detail.tracks)
                    } else {
                        showNotice("No playable tracks found in this YouTube Music playlist.")
                    }
                }.onFailure {
                    showNotice("Could not load YouTube Music playlist.")
                }
            }
            return
        }
        val all = _uiState.value.allTracks
        val resolved = if (playlist.tracks.isNotEmpty()) {
            playlist.tracks
        } else {
            playlist.trackIds.mapNotNull { id -> all.find { it.id == id } }
        }
        if (resolved.isNotEmpty()) {
            playTrack(resolved.first(), resolved)
        } else {
            showNotice("No playable tracks in this playlist.")
        }
    }

    fun createPlaylist(name: String, description: String) {
        val st = _uiState.value
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val newPl = Playlist(
            id = "pl-${System.currentTimeMillis()}",
            name = cleanName,
            description = description.trim().ifEmpty { "Custom Utmusic playlist" },
            trackIds = listOfNotNull(st.currentTrack?.id),
            accent = st.effectiveAccentHex,
            accentSecondary = st.currentTrack?.accentSecondary ?: "#6366f1",
            source = "local",
        )
        persistStore { it.copy(playlists = listOf(newPl) + it.playlists) }
        showNotice("Playlist \"$cleanName\" created.")
    }

    fun deletePlaylist(playlistId: String) {
        persistStore { it.copy(playlists = it.playlists.filterNot { p -> p.id == playlistId }) }
    }

    fun playNextInQueue(track: Track) {
        val st = _uiState.value
        val cur = st.currentTrack
        if (cur == null) {
            playTrack(track, listOf(track))
            return
        }
        val without = st.queue.filterNot { it.id == track.id }.toMutableList()
        val curIdx = without.indexOfFirst { it.id == cur.id }
        val insertIdx = if (curIdx >= 0) curIdx + 1 else 0
        without.add(insertIdx.coerceIn(0, without.size), track)
        _uiState.update {
            it.copy(
                queue = without,
                autoFetchedQueueIds = it.autoFetchedQueueIds - track.id,
            )
        }
        showNotice("Playing \"${track.title}\" next.")
    }

    fun addToQueueEnd(track: Track) {
        val st = _uiState.value
        if (st.currentTrack == null) {
            playTrack(track, listOf(track))
            return
        }
        val alreadyQueued = st.queue.any { it.id == track.id }
        val nextQueue = if (alreadyQueued) st.queue else st.queue + track
        _uiState.update {
            it.copy(
                queue = nextQueue,
                autoFetchedQueueIds = it.autoFetchedQueueIds - track.id,
            )
        }
        showNotice(if (alreadyQueued) "\"${track.title}\" is already in queue." else "Added \"${track.title}\" to queue.")
    }

    fun createPlaylistWithTrack(name: String, track: Track) {
        val trimmed = name.trim().ifBlank { "My Playlist" }
        val newPl = Playlist(
            id = "pl-${System.currentTimeMillis()}",
            name = trimmed,
            description = "Custom playlist",
            trackIds = listOf(track.id),
            tracks = listOf(track),
        )
        persistStore { st ->
            st.copy(playlists = listOf(newPl) + st.playlists)
        }
        showNotice("Created \"$trimmed\" with \"${track.title}\".")
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        val resolvedTrack = resolveTrackById(trackId)
        persistStore { st ->
            st.copy(
                playlists = st.playlists.map { p ->
                    if (p.id == playlistId && trackId !in p.trackIds) {
                        val nextTracks = if (resolvedTrack != null) {
                            (p.tracks + resolvedTrack).distinctBy { it.id }
                        } else p.tracks
                        p.copy(trackIds = p.trackIds + trackId, tracks = nextTracks)
                    } else p
                },
            )
        }
        showNotice("Added to playlist.")
    }

    fun reorderPlaylistTracks(playlistId: String, fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        val currentModal = _uiState.value.playlistModalTracks
        var updatedTracks: List<Track>? = null
        var updatedPlaylist: Playlist? = null
        persistStore { st ->
            st.copy(
                playlists = st.playlists.map { p ->
                    if (p.id != playlistId) return@map p
                    val baseTracks = if (_uiState.value.selectedPlaylist?.id == playlistId && currentModal.isNotEmpty()) {
                        currentModal
                    } else if (p.tracks.isNotEmpty()) {
                        p.tracks
                    } else {
                        p.trackIds.mapNotNull { id -> resolveTrackById(id) }
                    }
                    if (baseTracks.isNotEmpty() && fromIndex in baseTracks.indices && toIndex in baseTracks.indices) {
                        val list = baseTracks.toMutableList()
                        val moved = list.removeAt(fromIndex)
                        list.add(toIndex, moved)
                        val nextPl = p.copy(
                            trackIds = list.map { it.id },
                            tracks = list,
                        )
                        updatedTracks = list
                        updatedPlaylist = nextPl
                        nextPl
                    } else if (fromIndex in p.trackIds.indices && toIndex in p.trackIds.indices) {
                        val ids = p.trackIds.toMutableList()
                        val movedId = ids.removeAt(fromIndex)
                        ids.add(toIndex, movedId)
                        val nextPl = p.copy(trackIds = ids)
                        updatedPlaylist = nextPl
                        nextPl
                    } else {
                        p
                    }
                },
            )
        }
        if (updatedPlaylist != null && _uiState.value.selectedPlaylist?.id == playlistId) {
            _uiState.update { st ->
                st.copy(
                    selectedPlaylist = updatedPlaylist,
                    playlistModalTracks = updatedTracks ?: st.playlistModalTracks,
                )
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        var updatedTracks: List<Track>? = null
        var updatedPlaylist: Playlist? = null
        persistStore { st ->
            st.copy(
                playlists = st.playlists.map { p ->
                    if (p.id != playlistId) return@map p
                    val nextIds = p.trackIds.filterNot { it == trackId }
                    val nextTracks = p.tracks.filterNot { it.id == trackId }
                    val nextPl = p.copy(trackIds = nextIds, tracks = nextTracks)
                    updatedPlaylist = nextPl
                    updatedTracks = if (_uiState.value.selectedPlaylist?.id == playlistId) {
                        _uiState.value.playlistModalTracks.filterNot { it.id == trackId }
                    } else {
                        nextTracks
                    }
                    nextPl
                },
            )
        }
        if (updatedPlaylist != null && _uiState.value.selectedPlaylist?.id == playlistId) {
            _uiState.update { st ->
                st.copy(
                    selectedPlaylist = updatedPlaylist,
                    playlistModalTracks = updatedTracks ?: st.playlistModalTracks.filterNot { it.id == trackId },
                )
            }
        }
        showNotice("Removed from playlist.")
    }

    fun reorderQueue(fromIndex: Int, toIndex: Int) {
        _uiState.update { st ->
            if (fromIndex !in st.queue.indices || toIndex !in st.queue.indices || fromIndex == toIndex) {
                return@update st
            }
            val list = st.queue.toMutableList()
            val moved = list.removeAt(fromIndex)
            list.add(toIndex, moved)
            st.copy(queue = list)
        }
    }

    fun removeFromQueue(index: Int) {
        _uiState.update { st ->
            if (index !in st.queue.indices) return@update st
            val removed = st.queue[index]
            val next = st.queue.filterIndexed { i, _ -> i != index }
            val nextAutoIds = st.autoFetchedQueueIds - removed.id
            if (st.currentTrack?.id == removed.id) {
                val fallback = next.getOrNull(index.coerceAtMost(next.lastIndex.coerceAtLeast(0)))
                if (fallback != null) {
                    audioEngine.loadTrack(fallback, autoPlay = st.isPlaying, startMs = 0L)
                    fetchLyricsFor(fallback)
                } else {
                    audioEngine.pause()
                }
                st.copy(
                    queue = next,
                    autoFetchedQueueIds = nextAutoIds,
                    currentTrack = fallback,
                    isPlaying = fallback != null && st.isPlaying,
                )
            } else {
                st.copy(queue = next, autoFetchedQueueIds = nextAutoIds)
            }
        }
    }

    fun clearQueue() {
        _uiState.update { st ->
            val cur = st.currentTrack
            st.copy(
                queue = if (cur != null) listOf(cur) else emptyList(),
                autoFetchedQueueIds = emptySet(),
            )
        }
        showNotice("Upcoming queue cleared.")
    }

    fun updateFx(nextFx: AudioFx) {
        audioEngine.applyFx(nextFx)
        _uiState.update { it.copy(activeFx = nextFx) }
        val trackId = _uiState.value.currentTrack?.id ?: return
        persistStore { st ->
            val locked = st.trackFx.containsKey(trackId)
            st.copy(
                globalFx = if (st.settings.audioFxChain || !locked) nextFx else st.globalFx,
                trackFx = if (locked) st.trackFx + (trackId to nextFx) else st.trackFx,
            )
        }
    }

    fun toggleFxLock() {
        val trackId = _uiState.value.currentTrack?.id ?: return
        val fx = _uiState.value.activeFx
        persistStore { st ->
            val nextMap = if (st.trackFx.containsKey(trackId)) {
                st.trackFx - trackId
            } else {
                st.trackFx + (trackId to fx)
            }
            st.copy(trackFx = nextMap)
        }
    }

    fun updateEq(nextEq: EqSettings) {
        audioEngine.applyEq(nextEq)
        persistStore { it.copy(eq = nextEq) }
    }

    fun getSpectrumLevels(): FloatArray = audioEngine.getSpectrumLevels()

    fun updateSettings(transform: (AppSettingsState) -> AppSettingsState) {
        val before = _uiState.value.store.settings
        persistStore { it.copy(settings = transform(it.settings)) }
        val after = _uiState.value.store.settings
        if (before.offlineMode != after.offlineMode) {
            OfflineMode.setEnabled(after.offlineMode)
            if (after.offlineMode) {
                _uiState.update {
                    it.copy(searchSuggestions = emptyList(), searchYtmResults = YtmSearchResults())
                }
            } else {
                loadMusicFeed()
            }
        }
        if (before.volumeNormalization != after.volumeNormalization) {
            audioEngine.setNormalizationEnabled(after.volumeNormalization)
        }
        if (before.skipSilence != after.skipSilence) {
            audioEngine.setSkipSilenceEnabled(after.skipSilence)
        }
        if (before.gaplessPlayback != after.gaplessPlayback) {
            audioEngine.setGaplessPlaybackEnabled(after.gaplessPlayback)
        }
        if (before.audioCacheLimitMb != after.audioCacheLimitMb) {
            audioCache.setCacheLimitMb(after.audioCacheLimitMb)
            refreshCacheStats()
        }
        if (before.scrobbleEnabled != after.scrobbleEnabled ||
            before.listenBrainzEnabled != after.listenBrainzEnabled
        ) {
            viewModelScope.launch {
                scrobbleManager.flushQueue(scrobbleTargets())
                updateScrobbleQueueCount()
            }
        }
        if (before.audioQuality != after.audioQuality) {
            ytmClient.clearStreamCache()
            preloadedVideoId = null
            preloadedStream = null
            _uiState.update { it.copy(streamCacheCount = 0) }
            showNotice("Audio quality set to ${after.audioQuality.label}.")
        }
        if (before.pauseOnMute != after.pauseOnMute) {
            if (after.pauseOnMute) {
                val muted = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)?.let { it == 0 } ?: false
                pauseOnMute.reset(muted)
            } else {
                pauseOnMute.reset(null)
            }
        }
        if (before.contentFilterExplicit != after.contentFilterExplicit ||
            before.contentFilterShort != after.contentFilterShort ||
            before.contentFilterMinDurationSec != after.contentFilterMinDurationSec
        ) {
            applyContentFilters()
        }
        if (before.sponsorBlockEnabled != after.sponsorBlockEnabled ||
            before.sponsorBlockCategories != after.sponsorBlockCategories ||
            before.rydEnabled != after.rydEnabled
        ) {
            _uiState.value.currentTrack?.let { refreshTrackExtras(it) }
        }
        if (before.lyricsRomanize != after.lyricsRomanize ||
            before.lyricsTranslationLanguage != after.lyricsTranslationLanguage
        ) {
            refreshLyricsTransforms()
        }
    }

    fun blockTrack(trackId: String) {
        persistStore { st ->
            st.copy(blockedTrackIds = (st.blockedTrackIds + trackId).distinct())
        }
        applyContentFilters()
        val cur = _uiState.value.currentTrack
        if (cur?.id == trackId) {
            audioEngine.pause()
            _uiState.update { it.copy(isPlaying = false) }
            showNotice("\"${cur.title}\" blocked.")
            if (_uiState.value.store.settings.autoSkipOnError) handleNext()
        } else {
            showNotice("Track blocked from feeds and recommendations.")
        }
    }

    fun blockArtist(artist: String) {
        val clean = artist.trim()
        if (clean.isEmpty()) return
        persistStore { st ->
            st.copy(blockedArtists = (st.blockedArtists + clean).distinct())
        }
        applyContentFilters()
        val cur = _uiState.value.currentTrack
        if (cur != null && cur.artist.trim().equals(clean, ignoreCase = true)) {
            audioEngine.pause()
            _uiState.update { it.copy(isPlaying = false) }
            showNotice("$clean blocked.")
            if (_uiState.value.store.settings.autoSkipOnError) handleNext()
        } else {
            showNotice("$clean blocked from feeds and recommendations.")
        }
    }

    fun clearBlockedContent() {
        persistStore { st -> st.copy(blockedTrackIds = emptyList(), blockedArtists = emptyList()) }
        applyContentFilters()
        showNotice("Blocked tracks and artists cleared.")
    }

    fun applyQuickTheme(preset: QuickThemeId) {
        persistStore { it.copy(settings = applyQuickThemePreset(it.settings, preset)) }
    }

    fun clearSearchHistory() {
        persistStore { it.copy(searchHistory = emptyList()) }
    }

    fun resetSpeedDial() {
        persistStore { it.copy(speedDialIds = emptyList()) }
    }

    fun clearLyricsCache() {
        val count = lyricsRepository.clear()
        _uiState.update { it.copy(lyricsCacheCount = 0) }
        showNotice(if (count > 0) "Cleared $count cached lyric entries." else "Lyrics cache is already empty.")
    }

    fun clearStreamCache() {
        val count = ytmClient.clearStreamCache()
        _uiState.update { it.copy(streamCacheCount = 0) }
        showNotice(if (count > 0) "Cleared $count cached stream URLs." else "Stream URL cache is already empty.")
    }

    fun updateSearchQuery(query: String) {
        if (query.isBlank()) {
            rawSearchSongs = emptyList()
            rawSearchVideos = emptyList()
        }
        _uiState.update {
            if (query.isBlank()) {
                it.copy(
                    searchQuery = query,
                    searchYtmResults = YtmSearchResults(),
                    searchLocalResults = emptyList(),
                    searchSuggestions = emptyList(),
                    searchError = null,
                )
            } else {
                it.copy(searchQuery = query)
            }
        }
        suggestionJob?.cancel()
        if (query.isBlank() || OfflineMode.enabled) return
        val clean = query.trim()
        suggestionJob = viewModelScope.launch {
            delay(180L)
            val suggestions = runCatching { ytmClient.fetchSearchSuggestions(clean) }
                .getOrDefault(emptyList())
            if (_uiState.value.searchQuery.trim() == clean) {
                _uiState.update { it.copy(searchSuggestions = suggestions) }
            }
        }
    }

    fun setYtmSearchFilter(filter: YtmSearchFilter) {
        _uiState.update { it.copy(searchYtmFilter = filter) }
        val q = _uiState.value.searchQuery.trim()
        if (q.isNotEmpty()) {
            runSearch(q)
        }
    }

    fun runSearch(term: String) {
        val clean = term.trim()
        if (clean.isEmpty()) return
        searchJob?.cancel()
        persistStore { st ->
            st.copy(searchHistory = (listOf(clean) + st.searchHistory.filterNot { it == clean }).take(8))
        }
        if (OfflineMode.enabled) {
            // Offline search scans the on-device pool: downloads, imports, and liked songs.
            rawSearchSongs = emptyList()
            rawSearchVideos = emptyList()
            val allTracks = _uiState.value.allTracks
            val byId = allTracks.associateBy { it.id }
            val matches = RustCoreBridge.rankTracksFuzzy(
                query = clean,
                entries = allTracks.map {
                    SearchEntryNative(
                        id = it.id,
                        title = it.title,
                        artist = it.artist,
                        album = it.album,
                    )
                },
                limit = 30,
            )
            val local = matches.mapNotNull { byId[it.id] }
            _uiState.update {
                it.copy(
                    searchQuery = clean,
                    searchLoading = false,
                    searchYtmResults = YtmSearchResults(),
                    searchLocalResults = local,
                    searchError = if (local.isEmpty()) {
                        "Offline — no on-device matches. Connect to search the web."
                    } else null,
                )
            }
            return
        }
        val activeFilter = _uiState.value.searchYtmFilter
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(searchQuery = clean, searchLoading = true, searchError = null) }
            try {
                val ytm = ytmClient.search(clean, activeFilter)
                rawSearchSongs = ytm.songs
                rawSearchVideos = ytm.videos
                val filteredSongs = ContentFilter.apply(ytm.songs, _uiState.value.store)
                val filteredVideos = ContentFilter.apply(ytm.videos, _uiState.value.store)
                _uiState.update {
                    it.copy(
                        searchYtmResults = ytm.copy(songs = filteredSongs, videos = filteredVideos),
                        searchLocalResults = emptyList(),
                        searchLoading = false,
                        searchError = if (ytm.isEmpty()) ytm.error else null,
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        searchLoading = false,
                        searchError = "Search failed. Check your connection and try again.",
                    )
                }
            }
        }
    }

    fun importLocalAudio(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                val dir = File(appContext.filesDir, "local_audio").apply { mkdirs() }
                uris.mapIndexedNotNull { idx, uri ->
                    runCatching {
                        val cr = appContext.contentResolver
                        var displayName = "Local Track ${idx + 1}"
                        var sizeBytes = 0L
                        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                            if (c.moveToFirst()) {
                                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                                if (nameIdx >= 0) c.getString(nameIdx)?.let { displayName = it }
                                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                            }
                        }
                        val ext = displayName.substringAfterLast('.', "mp3").take(6)
                        val dest = File(dir, "utmusic_${System.currentTimeMillis()}_${idx}.$ext")
                        cr.openInputStream(uri)?.use { input ->
                            dest.outputStream().use { output -> input.copyTo(output) }
                        } ?: return@mapIndexedNotNull null
                        if (sizeBytes <= 0L) sizeBytes = dest.length()

                        val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { displayName }
                        val meta = LocalMetadataReader.read(appContext, dest, fallbackTitle)
                        val title = meta.title ?: fallbackTitle
                        val (c1, c2) = pickPalette(title + idx)
                        Track(
                            id = "local-${UUID.randomUUID()}",
                            title = title,
                            artist = meta.artist ?: "Local File",
                            album = meta.album ?: "Device Library",
                            year = 2026,
                            durationMs = meta.durationMs ?: 180_000L,
                            accent = c1,
                            accentSecondary = c2,
                            artworkUrl = meta.artworkFile?.let { Uri.fromFile(it).toString() },
                            audioUrl = Uri.fromFile(dest).toString(),
                            source = TrackSource.LOCAL,
                            isLocal = true,
                            qualityLabel = if (ext.equals("flac", true)) "Lossless FLAC" else "Local Audio",
                            sizeBytes = sizeBytes,
                        )
                    }.getOrNull()
                }
            }
            if (imported.isNotEmpty()) {
                persistStore { st -> st.copy(localTracks = imported + st.localTracks) }
                playTrack(imported.first(), imported + _uiState.value.allTracks)
                showNotice("Imported ${imported.size} local ${if (imported.size == 1) "song" else "songs"}.")
            } else {
                showNotice("Could not import the selected audio files.")
            }
        }
    }

    fun deleteLocalTrack(trackId: String) {
        val target = _uiState.value.store.localTracks.find { it.id == trackId }
        target?.audioUrl?.let { url ->
            if (url.startsWith("file://")) {
                runCatching { File(Uri.parse(url).path ?: "").delete() }
            }
        }
        persistStore { st -> st.copy(localTracks = st.localTracks.filterNot { it.id == trackId }) }
        _uiState.update { st ->
            val nextQ = st.queue.filterNot { it.id == trackId }
            if (st.currentTrack?.id == trackId) {
                audioEngine.pause()
                val fallback = nextQ.firstOrNull()
                if (fallback != null) audioEngine.loadTrack(fallback, false, 0L)
                st.copy(queue = nextQ, currentTrack = fallback, isPlaying = false)
            } else {
                st.copy(queue = nextQ)
            }
        }
    }

    fun clearAllLocalAudio() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(appContext.filesDir, "local_audio").deleteRecursively() }
        }
        persistStore { st -> st.copy(localTracks = emptyList()) }
        _uiState.update { st ->
            val nextQ = st.queue.filterNot { it.isLocal }
            if (st.currentTrack?.isLocal == true) {
                audioEngine.pause()
                val fallback = nextQ.firstOrNull()
                if (fallback != null) audioEngine.loadTrack(fallback, false, 0L)
                st.copy(queue = nextQ, currentTrack = fallback, isPlaying = false)
            } else {
                st.copy(queue = nextQ)
            }
        }
    }

    fun exportBackupJson(): String {
        // Never export scrobble credentials: they live in a dedicated private file.
        return storage.exportJson(_uiState.value.store)
    }

    fun importBackupJson(raw: String): Boolean {
        val parsed = storage.importJson(raw, _uiState.value.store) ?: return false
        persistStore { parsed }
        audioEngine.applyEq(parsed.eq)
        audioEngine.applyFx(parsed.globalFx)
        audioEngine.setNormalizationEnabled(parsed.settings.volumeNormalization)
        audioEngine.setSkipSilenceEnabled(parsed.settings.skipSilence)
        audioEngine.setGaplessPlaybackEnabled(parsed.settings.gaplessPlayback)
        OfflineMode.setEnabled(parsed.settings.offlineMode)
        audioCache.setCacheLimitMb(parsed.settings.audioCacheLimitMb)
        pauseOnMute.reset(null)
        applyContentFilters()
        _uiState.update { it.copy(activeFx = parsed.globalFx) }
        refreshLyricsTransforms()
        _uiState.value.currentTrack?.let { refreshTrackExtras(it) }
        return true
    }

    /**
     * Imports a picked M3U/M3U8 or plain-text playlist by matching each entry to
     * YouTube Music (or resolving direct YouTube links), then saves it locally.
     */
    fun importPlaylistText(raw: String, name: String? = null) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            showNotice("Playlist file is empty.")
            return
        }
        val parsed = PlaylistImporter.parse(trimmed)
        if (parsed.entries.isEmpty()) {
            showNotice("No tracks found in the playlist file.")
            return
        }
        viewModelScope.launch {
            showNotice("Importing ${parsed.entries.size} playlist entries…")
            val resolved = withContext(Dispatchers.IO) {
                val out = mutableListOf<Track>()
                for (entry in parsed.entries) {
                    val directId = entry.url?.let { MusicLinkResolver.youtubeVideoId(it) }
                    if (directId != null) {
                        MusicLinkResolver.fetchYouTubeTrack(directId)?.let { out.add(it) }
                        continue
                    }
                    val query = if (entry.artist.isNotBlank()) {
                        "${entry.artist} ${entry.title}".trim()
                    } else {
                        entry.title.trim()
                    }
                    if (query.isBlank()) continue
                    if (OfflineMode.enabled) {
                        val localMatch = _uiState.value.allTracks.firstOrNull { t ->
                            t.title.contains(entry.title, ignoreCase = true) &&
                                (entry.artist.isBlank() || t.artist.contains(entry.artist, ignoreCase = true))
                        }
                        if (localMatch != null) out.add(localMatch)
                        continue
                    }
                    val results = try {
                        ytmClient.search(query, YtmSearchFilter.SONGS)
                    } catch (_: Exception) {
                        null
                    }
                    val best = results?.songs?.firstOrNull()
                        ?: (entry.url?.let { url -> runCatching { MusicLinkResolver.resolveQuery(url) }.getOrNull() }
                            ?.takeIf { it.isNotBlank() }
                            ?.let { fallbackQuery ->
                                try {
                                    ytmClient.search(fallbackQuery, YtmSearchFilter.SONGS).songs.firstOrNull()
                                } catch (_: Exception) {
                                    null
                                }
                            })
                    if (best != null) {
                        out.add(
                            if (entry.durationMs > 0L && best.durationMs <= 0L) {
                                best.copy(durationMs = entry.durationMs)
                            } else best,
                        )
                    }
                }
                out.distinctBy { it.id }
            }
            if (resolved.isEmpty()) {
                showNotice("Couldn't match any playlist entries on YouTube Music.")
                return@launch
            }
            val cleanName = name?.trim()?.takeIf { it.isNotEmpty() }
                ?: parsed.name?.takeIf { it.isNotEmpty() }
                ?: "Imported Playlist"
            val (c1, c2) = pickPalette(cleanName + System.currentTimeMillis())
            val playlist = Playlist(
                id = "pl-${System.currentTimeMillis()}",
                name = cleanName,
                description = "Imported playlist · ${resolved.size} tracks",
                trackIds = resolved.map { it.id },
                tracks = resolved,
                itemCount = resolved.size,
                artworkUrl = resolved.firstOrNull()?.artworkUrl,
                accent = c1,
                accentSecondary = c2,
                source = "local",
            )
            persistStore { st -> st.copy(playlists = listOf(playlist) + st.playlists) }
            showNotice("Imported \"$cleanName\" with ${resolved.size} tracks.")
        }
    }

    /**
     * Handles ACTION_VIEW / ACTION_SEND links: YouTube videos play directly, YouTube
     * playlists open in browse, and Spotify/Apple/YouTube search links become searches.
     */
    fun handleIncomingLink(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val videoId = MusicLinkResolver.youtubeVideoId(text)
        if (videoId != null) {
            showNotice("Opening shared YouTube track…")
            viewModelScope.launch {
                val track = MusicLinkResolver.fetchYouTubeTrack(videoId)
                if (track != null) {
                    playTrack(track, listOf(track))
                } else {
                    showNotice("Couldn't open that YouTube link.")
                }
            }
            return
        }
        val playlistId = MusicLinkResolver.youtubePlaylistId(text)
        if (playlistId != null) {
            openYtmBrowse("VL$playlistId")
            return
        }
        viewModelScope.launch {
            val query = MusicLinkResolver.resolveQuery(text)
            if (query.isNullOrBlank()) {
                showNotice("Couldn't recognise that music link.")
                return@launch
            }
            _uiState.update { it.copy(activeTab = NavTab.SEARCH) }
            updateSearchQuery(query)
            runSearch(query)
        }
    }

    /** Checks GitHub releases for a newer version. */
    fun checkForUpdates(silent: Boolean = false) {
        if (OfflineMode.enabled && silent) return
        updateJob?.cancel()
        if (!silent) {
            _uiState.update { it.copy(updateChecking = true, updateError = null) }
        }
        updateJob = viewModelScope.launch {
            UpdateChecker.check(BuildConfig.VERSION_NAME).fold(
                onSuccess = { info ->
                    _uiState.update {
                        it.copy(
                            updateChecking = false,
                            updateInfo = info,
                            updateError = null,
                        )
                    }
                    if (!silent) {
                        showNotice(
                            if (info != null) "Update ${info.version} is available." else "You're up to date.",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            updateChecking = false,
                            updateError = err.message ?: "Update check failed.",
                        )
                    }
                    if (!silent) showNotice("Update check failed. Check your connection.")
                },
            )
        }
    }

    // ---------- Phase A: sleep timer ----------

    fun setSleepTimerMinutes(minutes: Int?) {
        val next = minutes?.let { SleepTimerController.forMinutes(it) } ?: SleepTimerState()
        _uiState.update { it.copy(sleepTimer = next) }
        showNotice(
            if (minutes != null) {
                "Sleep timer set for $minutes min · ${SleepTimerController.formatRemaining(next.remainingMs(System.currentTimeMillis()))} left."
            } else {
                "Sleep timer off."
            },
        )
    }

    fun setSleepTimerEndOfTrack() {
        _uiState.update { it.copy(sleepTimer = SleepTimerController.atEndOfTrack()) }
        showNotice("Sleep timer will pause at the end of this track.")
    }

    // ---------- Phase B: radio, voting, scrobble login ----------

    /** Starts a YouTube Music radio mix seeded by [track] and replaces the queue with it. */
    fun startRadio(track: Track) {
        val videoId = track.youtubeVideoId
        if (videoId.isNullOrBlank()) {
            showNotice("Radio needs a YouTube Music track.")
            return
        }
        if (OfflineMode.enabled) {
            showNotice("Radio needs an internet connection.")
            return
        }
        _uiState.update { it.copy(radioLoading = true) }
        viewModelScope.launch {
            ytmClient.fetchRadio(videoId).fold(
                onSuccess = { radioTracks ->
                    _uiState.update { it.copy(radioLoading = false) }
                    if (radioTracks.isEmpty()) {
                        showNotice("YouTube Music returned no radio tracks.")
                        return@launch
                    }
                    val queue = (listOf(track) + radioTracks.filterNot { it.id == track.id }).distinctBy { it.id }
                    playTrack(track, queue)
                    showNotice("Radio started · ${queue.size} tracks queued.")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(radioLoading = false) }
                    showNotice(err.message ?: "Could not start radio.")
                },
            )
        }
    }

    /** Rates the current track on YouTube Music: like / dislike / remove rating. */
    fun voteCurrentTrack(like: Boolean?) {
        val track = _uiState.value.currentTrack
        val videoId = track?.youtubeVideoId
        if (track == null || videoId.isNullOrBlank()) {
            showNotice("Only YouTube Music tracks can be rated.")
            return
        }
        viewModelScope.launch {
            ytmClient.voteTrack(videoId, like).fold(
                onSuccess = {
                    _uiState.update { st ->
                        st.copy(
                            ytmVoteLikedIds = (st.ytmVoteLikedIds - track.id).let {
                                if (like == true) it + track.id else it
                            },
                            ytmVoteDislikedIds = (st.ytmVoteDislikedIds - track.id).let {
                                if (like == false) it + track.id else it
                            },
                        )
                    }
                    showNotice(
                        when (like) {
                            true -> "Liked on YouTube Music."
                            false -> "Disliked on YouTube Music."
                            null -> "Rating removed on YouTube Music."
                        },
                    )
                },
                onFailure = { showNotice(it.message ?: "YouTube Music rating failed.") },
            )
        }
    }

    fun loginLastFm(username: String, password: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            scrobbleManager.loginLastFm(username, password).fold(
                onSuccess = { key ->
                    updateSettings { it.copy(scrobbleEnabled = true, lastFmUsername = username) }
                    onDone(true, "Signed in to Last.fm.")
                },
                onFailure = { onDone(false, it.message ?: "Last.fm sign-in failed.") },
            )
        }
    }

    fun loginListenBrainz(token: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            scrobbleManager.loginListenBrainz(token).fold(
                onSuccess = { name ->
                    updateSettings { it.copy(listenBrainzEnabled = true) }
                    onDone(true, if (name.isBlank()) "ListenBrainz connected." else "Signed in as $name.")
                },
                onFailure = { onDone(false, it.message ?: "ListenBrainz connection failed.") },
            )
        }
    }

    fun signOutScrobble() {
        scrobbleManager.clearCredentials()
        updateSettings { it.copy(scrobbleEnabled = false, listenBrainzEnabled = false, lastFmUsername = "") }
        updateScrobbleQueueCount()
        showNotice("Scrobbling disconnected.")
    }

    fun scrobbleCredentialsStatus(): ScrobbleManagerCredentialsStatus {
        val creds = scrobbleManager.credentials
        return ScrobbleManagerCredentialsStatus(
            lastFm = creds.hasLastFm,
            lastFmUsername = creds.lastFmUsername,
            listenBrainz = creds.hasListenBrainz,
        )
    }

    // ---------- Phase C: downloads + cache management ----------

    fun enqueueDownload(track: Track) {
        if (OfflineMode.enabled) {
            showNotice("Turn off offline mode before downloading.")
            return
        }
        val queued = downloadManager.enqueue(track)
        showNotice(
            if (queued) "Queued \"${track.title}\" for download." else "\"${track.title}\" is already downloaded or queued.",
        )
        refreshCacheStats()
    }

    fun enqueueDownloads(tracks: List<Track>) {
        if (OfflineMode.enabled) {
            showNotice("Turn off offline mode before downloading.")
            return
        }
        if (tracks.isEmpty()) {
            showNotice("No tracks available to download.")
            return
        }
        var queuedCount = 0
        tracks.forEach { track ->
            if (downloadManager.enqueue(track)) queuedCount++
        }
        refreshCacheStats()
        showNotice(
            if (queuedCount > 0) "Queued $queuedCount ${if (queuedCount == 1) "song" else "songs"} for download."
            else "All songs are already downloaded or queued.",
        )
    }

    fun removeDownloadedTrack(trackId: String) {
        val removed = audioCache.remove(trackId)
        downloadManager.refreshAfterDelete()
        refreshCacheStats()
        showNotice(if (removed) "Download removed." else "No download found for this track.")
    }

    fun clearDownloadQueue() {
        downloadManager.clearQueue()
        showNotice("Pending downloads cancelled.")
    }

    fun clearAudioCache() {
        val count = audioCache.clearCache()
        refreshCacheStats()
        showNotice(if (count > 0) "Cleared $count cached streams." else "Audio cache is already empty.")
    }

    fun clearDownloads() {
        val count = audioCache.clearDownloads()
        downloadManager.refreshAfterDelete()
        refreshCacheStats()
        showNotice(if (count > 0) "Removed $count downloads." else "No downloads yet.")
    }

    fun clearAllAudioStorage() {
        audioCache.clearAll()
        downloadManager.refreshAfterDelete()
        refreshCacheStats()
        showNotice("Cleared all cached audio and downloads.")
    }

    // ---------- Phase A: history management ----------

    fun clearPlayHistory() {
        persistStore { it.copy(playHistory = emptyList(), playCounts = emptyMap()) }
        showNotice("Play history cleared.")
    }

    override fun onCleared() {
        super.onCleared()
        savePlaybackSnapshot()
        clockJob?.cancel()
        lyricsJob?.cancel()
        streamResolveJob?.cancel()
        searchJob?.cancel()
        browseJob?.cancel()
        ytmFeedJob?.cancel()
        ytmMoodJob?.cancel()
        homeMoodJob?.cancel()
        similarToJob?.cancel()
        suggestionJob?.cancel()
        preloadJob?.cancel()
        similarFetchJob?.cancel()
        extrasJob?.cancel()
        lyricsTransformJob?.cancel()
        updateJob?.cancel()
        audioEngine.onCrossfadeStateChange = null
        // Shared audioEngine stays alive inside UtmusicApplication / UtmusicPlaybackService for background playback.
    }
}

data class ScrobbleManagerCredentialsStatus(
    val lastFm: Boolean,
    val lastFmUsername: String,
    val listenBrainz: Boolean,
)
