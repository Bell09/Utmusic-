package com.usic.player.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.usic.player.UtmusicApplication
import com.usic.player.data.AppleTrackMatcher
import com.usic.player.data.MusicApi
import com.usic.player.data.UsicStorage
import com.usic.player.data.ytm.StreamResolutionResult
import com.usic.player.data.ytm.YtmAuthStatus
import com.usic.player.data.ytm.YtmBrowseDetail
import com.usic.player.data.ytm.YtmExploreData
import com.usic.player.data.ytm.YtmHomeData
import com.usic.player.data.ytm.YtmLibraryData
import com.usic.player.data.ytm.YtmMoodCategory
import com.usic.player.data.ytm.YtmSearchFilter
import com.usic.player.data.ytm.YtmSearchResults
import com.usic.player.data.ytm.YtmShelf
import com.usic.player.audio.UtmusicPlaybackService
import com.usic.player.model.AppSettingsState
import com.usic.player.model.ArtistSummary
import com.usic.player.model.AudioFx
import com.usic.player.model.AuthUser
import com.usic.player.model.EqSettings
import com.usic.player.model.LibTab
import com.usic.player.model.LyricLine
import com.usic.player.model.NavTab
import com.usic.player.model.Playlist
import com.usic.player.model.QuickThemeId
import com.usic.player.model.RailSection
import com.usic.player.model.RepeatMode
import com.usic.player.model.StoredState
import com.usic.player.model.Track
import com.usic.player.model.TrackSource
import com.usic.player.model.applyQuickThemePreset
import com.usic.player.model.pickPalette
import com.usic.player.util.observeOnlineStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class UsicUiState(
    val isCheckingAuth: Boolean = false,
    val needsAuth: Boolean = false,
    val user: AuthUser? = AuthUser(uid = "guest-user", displayName = "Listener", isGuest = true),
    val authNotice: String? = null,
    val isOnline: Boolean = true,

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
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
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
    val loadingLyrics: Boolean = false,
    val lyricOffsetMs: Long = 0L,

    val searchQuery: String = "",
    val searchLoading: Boolean = false,
    val searchYtmFilter: YtmSearchFilter = YtmSearchFilter.ALL,
    val searchYtmResults: YtmSearchResults = YtmSearchResults(),
    val searchAudiusResults: List<Track> = emptyList(),
    val searchItunesResults: List<Track> = emptyList(),
    val searchError: String? = null,

    val ytmAuthStatus: YtmAuthStatus = YtmAuthStatus.SignedOut,
    val ytmSignInOpen: Boolean = false,
    val ytmSignInError: String? = null,
    val ytmLibrary: YtmLibraryData = YtmLibraryData(),
    val ytmLibrarySyncing: Boolean = false,

    val ytmBrowseOpen: Boolean = false,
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

    val lyricsCacheCount: Int = 0,
    val streamCacheCount: Int = 0,
    val storageBytes: Long = 0L,
) {
    val activeSection: RailSection
        get() = when (activeTab) {
            NavTab.HOME -> RailSection.QUICK_PICKS
            NavTab.EXPLORE -> RailSection.EXPLORE
            NavTab.SEARCH -> RailSection.SEARCH
            NavTab.SETTINGS -> RailSection.SETTINGS
            NavTab.LIBRARY -> if (libraryTab == LibTab.PLAYLISTS) RailSection.PLAYLISTS else RailSection.LIBRARY
        }

    val allTracks: List<Track>
        get() = (store.localTracks + ytmLibrary.likedSongs + feedTracks).distinctBy { it.id }

    val allPlaylists: List<Playlist>
        get() = (ytmLibrary.playlists + guestPlaylists + store.playlists).distinctBy { it.id }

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
        get() = if (store.settings.ambientFollowsArtwork && currentTrack != null) {
            currentTrack.accent
        } else {
            store.settings.accentColor
        }
}

class UsicViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as UtmusicApplication
    private val appContext = application.applicationContext
    private val storage = UsicStorage(appContext)
    val ytmAuthManager = app.ytmAuthManager
    private val ytmClient = ytmAuthManager.client
    val audioEngine = app.audioEngine

    private val _uiState = MutableStateFlow(UsicUiState())
    val uiState: StateFlow<UsicUiState> = _uiState.asStateFlow()

    private var clockJob: Job? = null
    private var noticeJob: Job? = null
    private var lyricsJob: Job? = null
    private var streamResolveJob: Job? = null
    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var ytmFeedJob: Job? = null
    private var ytmMoodJob: Job? = null
    private var playbackServiceStarted = false

    init {
        audioEngine.onEnded = { handleNext() }
        audioEngine.onNextCommand = { handleNext() }
        audioEngine.onPrevCommand = { handlePrev() }
        audioEngine.onPlayStateChange = { playing ->
            _uiState.update { it.copy(isPlaying = playing) }
        }
        audioEngine.onBufferingChange = { buffering ->
            _uiState.update { it.copy(isBuffering = buffering) }
        }
        audioEngine.onError = { msg ->
            showNotice(msg)
        }
        audioEngine.onStreamRefreshNeeded = { track, resumePosMs ->
            showNotice("Refreshing stream URL…")
            resolveAndPlayYouTubeTrack(track, nextQueue = null, startMs = resumePosMs, forceRefresh = true, isRefresh = true)
        }
        audioEngine.onAttestationRefreshNeeded = { track, resumePosMs ->
            showNotice("Refreshing stream authorization…")
            resolveAndPlayYouTubeTrack(
                track,
                nextQueue = null,
                startMs = resumePosMs,
                forceRefresh = true,
                isRefresh = true,
                invalidateAttestation = true,
            )
        }

        viewModelScope.launch {
            observeOnlineStatus(appContext).collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }

        viewModelScope.launch {
            ytmAuthManager.authStatus.collect { status ->
                _uiState.update { it.copy(ytmAuthStatus = status) }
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
            launch { ytmAuthManager.restoreSession() }
            loadMusicFeed()
        }

        startClockLoop()
    }

    private fun ensurePlaybackService() {
        if (playbackServiceStarted) return
        playbackServiceStarted = true
        runCatching {
            val intent = Intent(appContext, UtmusicPlaybackService::class.java)
            appContext.startService(intent)
        }
    }

    private fun startClockLoop() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (true) {
                val st = _uiState.value
                if (st.currentTrack != null) {
                    val pos = audioEngine.getPositionMs()
                    val dur = audioEngine.getDurationMs(st.currentTrack.durationMs)
                    if (pos != st.positionMs || dur != st.durationMs) {
                        _uiState.update { it.copy(positionMs = pos, durationMs = dur) }
                    }
                }
                delay(if (st.isPlaying && st.playerExpanded) 80L else 400L)
            }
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
        _uiState.update { it.copy(ytmSignInOpen = true, ytmSignInError = null) }
    }

    fun closeYtmSignIn() {
        _uiState.update { it.copy(ytmSignInOpen = false, ytmSignInError = null) }
    }

    fun completeYtmSignIn(cookies: String, visitorData: String?, dataSyncId: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(ytmSignInError = null) }
            val result = ytmAuthManager.completeWebViewSignIn(cookies, visitorData, dataSyncId)
            result.fold(
                onSuccess = { profile ->
                    _uiState.update {
                        it.copy(
                            ytmSignInOpen = false,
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
                        it.copy(ytmSignInError = err.message ?: "Could not verify YouTube Music sign-in.")
                    }
                },
            )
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
                ytmAuthManager.markExpired(data.error ?: "Your YouTube Music session expired.")
                showNotice("YouTube Music session expired. Sign in again.")
            } else if (!data.error.isNullOrBlank()) {
                showNotice(data.error)
            } else {
                showNotice("Synced YouTube Music library.")
            }
        }
    }

    // ---------- YouTube Music Browse (Artists / Albums / Playlists) ----------

    fun openYtmBrowse(browseId: String) {
        browseJob?.cancel()
        _uiState.update {
            it.copy(
                ytmBrowseOpen = true,
                ytmBrowseLoading = true,
                ytmBrowseDetail = null,
                ytmBrowseError = null,
            )
        }
        browseJob = viewModelScope.launch {
            val res = ytmClient.fetchBrowseDetail(browseId)
            res.fold(
                onSuccess = { detail ->
                    _uiState.update {
                        it.copy(ytmBrowseLoading = false, ytmBrowseDetail = detail)
                    }
                },
                onFailure = { err ->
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

    fun closeYtmBrowse() {
        browseJob?.cancel()
        _uiState.update { it.copy(ytmBrowseOpen = false, ytmBrowseDetail = null, ytmBrowseError = null) }
    }

    fun loadYtmShelves() {
        ytmFeedJob?.cancel()
        ytmFeedJob = viewModelScope.launch {
            _uiState.update { it.copy(ytmHomeLoading = true, ytmExploreLoading = true) }
            val homeDef = async { ytmClient.fetchHome() }
            val exploreDef = async { ytmClient.fetchExplore() }
            val home = homeDef.await()
            val explore = exploreDef.await()
            _uiState.update {
                it.copy(
                    ytmHome = home,
                    ytmHomeLoading = false,
                    ytmExplore = explore,
                    ytmExploreLoading = false,
                )
            }
        }
    }

    fun selectYtmMood(category: YtmMoodCategory) {
        if (_uiState.value.ytmSelectedMood?.label == category.label) {
            clearYtmMood()
            return
        }
        ytmMoodJob?.cancel()
        _uiState.update {
            it.copy(
                ytmSelectedMood = category,
                ytmMoodShelves = emptyList(),
                ytmMoodLoading = true,
                ytmMoodError = null,
            )
        }
        ytmMoodJob = viewModelScope.launch {
            val res = ytmClient.fetchMoodShelves(category.browseId, category.params)
            res.fold(
                onSuccess = { shelves ->
                    _uiState.update {
                        it.copy(
                            ytmMoodShelves = shelves,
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

    fun loadMusicFeed() {
        loadYtmShelves()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMusic = true, loadError = null) }
            val feed = MusicApi.fetchGuestMusicFeed()
            _uiState.update { state ->
                val hasCurrent = state.currentTrack != null
                val nextQueue = if (hasCurrent) state.queue else feed.tracks
                val nextTrack = if (hasCurrent) state.currentTrack else feed.tracks.firstOrNull()
                if (!hasCurrent && nextTrack != null) {
                    // A preview entry is resolved to the full song when play is pressed.
                    if (nextTrack.source != TrackSource.ITUNES) audioEngine.loadTrack(nextTrack, autoPlay = false, startMs = 0L)
                    fetchLyricsFor(nextTrack)
                }
                state.copy(
                    feedTracks = feed.tracks,
                    guestQuickPicks = feed.quickPicks,
                    guestTrending = feed.trending,
                    guestPlaylists = feed.playlists,
                    subscribedArtists = feed.artists,
                    queue = nextQueue,
                    currentTrack = nextTrack,
                    durationMs = nextTrack?.durationMs ?: state.durationMs,
                    isLoadingMusic = false,
                    loadError = if (feed.tracks.isEmpty()) {
                        "Could not load live music charts. Check your connection and retry."
                    } else null,
                )
            }
        }
    }

    private fun fetchLyricsFor(track: Track) {
        lyricsJob?.cancel()
        _uiState.update { it.copy(lyrics = emptyList(), loadingLyrics = true, lyricOffsetMs = 0L) }
        lyricsJob = viewModelScope.launch {
            val lines = MusicApi.fetchSyncedLyrics(track.title, track.artist, track.durationMs)
            _uiState.update { st ->
                if (st.currentTrack?.id == track.id) {
                    st.copy(
                        lyrics = lines,
                        loadingLyrics = false,
                        lyricsCacheCount = MusicApi.getLyricsCacheCount(),
                    )
                } else st
            }
        }
    }

    fun selectSection(section: RailSection) {
        _uiState.update { state ->
            when (section) {
                RailSection.QUICK_PICKS -> state.copy(activeTab = NavTab.HOME)
                RailSection.EXPLORE -> state.copy(activeTab = NavTab.EXPLORE)
                RailSection.SEARCH -> state.copy(activeTab = NavTab.SEARCH)
                RailSection.SETTINGS -> state.copy(
                    lastTabBeforeSettings = if (state.activeTab != NavTab.SETTINGS) state.activeTab else state.lastTabBeforeSettings,
                    activeTab = NavTab.SETTINGS,
                )
                RailSection.PLAYLISTS -> state.copy(libraryTab = LibTab.PLAYLISTS, activeTab = NavTab.LIBRARY)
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

    fun playTrack(track: Track, nextQueue: List<Track>? = null) {
        ensurePlaybackService()
        val st = _uiState.value
        val resolvedFx = st.store.trackFx[track.id]
            ?: if (st.store.settings.audioFxChain) st.store.globalFx else AudioFx()
        audioEngine.applyFx(resolvedFx)

        if (track.source == TrackSource.ITUNES) {
            playFullVersion(track, nextQueue)
            return
        }

        if (track.source == TrackSource.YOUTUBE && !track.youtubeVideoId.isNullOrBlank()) {
            resolveAndPlayYouTubeTrack(track, nextQueue = nextQueue, startMs = 0L, forceRefresh = false, isRefresh = false)
            return
        }

        streamResolveJob?.cancel()
        audioEngine.loadTrack(track, autoPlay = true, startMs = 0L)
        _uiState.update {
            it.copy(
                currentTrack = track,
                queue = if (!nextQueue.isNullOrEmpty()) nextQueue else it.queue,
                isPlaying = true,
                isBuffering = false,
                activeFx = resolvedFx,
                positionMs = 0L,
                durationMs = track.durationMs,
                playerNotice = null,
            )
        }
        fetchLyricsFor(track)
    }

    /** Apple chart entries only carry a 30s preview, so play the full YouTube Music song instead. */
    private fun playFullVersion(preview: Track, nextQueue: List<Track>?) {
        streamResolveJob?.cancel()
        streamResolveJob = viewModelScope.launch {
            val seenVideoIds = HashSet<String>()
            var selected: Track? = null
            for (query in AppleTrackMatcher.queryVariants(preview.title, preview.artist)) {
                val results = ytmClient.search(query, YtmSearchFilter.SONGS).songs
                val candidates = results.filter { song ->
                    val videoId = song.youtubeVideoId
                    !videoId.isNullOrBlank() && seenVideoIds.add(videoId)
                }
                val best = AppleTrackMatcher.selectBest(preview, candidates)
                if (best != null) {
                    selected = best.track
                    break
                }
            }
            val match = selected
            if (match == null) {
                showNotice("Couldn't find a matching full song on YouTube Music.")
                return@launch
            }
            // Keep the preview's id so queue position, likes and pins still line up.
            val full = preview.copy(
                youtubeVideoId = match.youtubeVideoId,
                durationMs = match.durationMs,
                audioUrl = null,
                source = TrackSource.YOUTUBE,
                qualityLabel = "YouTube Music",
            )
            val queue = (nextQueue?.takeIf { it.isNotEmpty() } ?: _uiState.value.queue)
                .map { if (it.id == full.id) full else it }
            playTrack(full, queue)
        }
    }

    private fun resolveAndPlayYouTubeTrack(
        track: Track,
        nextQueue: List<Track>?,
        startMs: Long,
        forceRefresh: Boolean,
        isRefresh: Boolean,
        invalidateAttestation: Boolean = false,
    ) {
        val videoId = track.youtubeVideoId ?: return
        streamResolveJob?.cancel()
        val st = _uiState.value
        val resolvedFx = st.store.trackFx[track.id]
            ?: if (st.store.settings.audioFxChain) st.store.globalFx else AudioFx()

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

        streamResolveJob = viewModelScope.launch {
            if (invalidateAttestation) {
                runCatching { ytmClient.invalidatePoTokenAttestation() }
            }
            when (val res = ytmClient.resolveAudioStream(videoId, forceRefresh = forceRefresh)) {
                is StreamResolutionResult.Success -> {
                    val stream = res.stream
                    val updatedTrack = track.copy(
                        durationMs = if (stream.durationMs > 0L) stream.durationMs else track.durationMs,
                        qualityLabel = stream.qualityLabel,
                    )
                    audioEngine.loadTrack(
                        track = updatedTrack,
                        autoPlay = true,
                        startMs = startMs,
                        overrideUrl = stream.audioUrl,
                        requestHeaders = stream.requestHeaders,
                        isRefresh = isRefresh,
                        rangeChunkBytes = stream.rangeChunkBytes,
                        contentLength = stream.contentLength,
                        transport = stream.transport,
                        mimeType = stream.mimeType,
                        sabr = stream.sabr,
                    )
                    _uiState.update { state ->
                        if (state.currentTrack?.id == track.id) {
                            state.copy(
                                currentTrack = updatedTrack,
                                durationMs = updatedTrack.durationMs,
                                isPlaying = true,
                                streamCacheCount = ytmClient.getStreamCacheSize(),
                            )
                        } else state
                    }
                }
                is StreamResolutionResult.Error -> {
                    _uiState.update { state ->
                        if (state.currentTrack?.id == track.id) {
                            state.copy(isBuffering = false, isPlaying = false)
                        } else state
                    }
                    showNotice(res.userMessage)
                    if (res.requiresAuth) {
                        ytmAuthManager.markExpired(res.userMessage)
                    }
                }
            }
        }
    }

    fun togglePlayPause() {
        val st = _uiState.value
        if (st.currentTrack == null) return
        if (!st.isPlaying && st.currentTrack.source == TrackSource.ITUNES) {
            playTrack(st.currentTrack)
            return
        }
        if (st.isPlaying) {
            audioEngine.pause()
            _uiState.update { it.copy(isPlaying = false) }
        } else {
            audioEngine.play()
            _uiState.update { it.copy(isPlaying = true) }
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
        val idx = q.indexOfFirst { it.id == cur.id }
        val nextIdx = if (st.shuffle && q.size > 1) {
            var r = idx
            while (r == idx) r = (0 until q.size).random()
            r
        } else {
            (idx + 1) % q.size
        }
        playTrack(q[nextIdx])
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
        playTrack(q[prevIdx])
    }

    fun seekToFraction(fraction: Float) {
        val dur = _uiState.value.durationMs
        if (dur <= 0L) return
        val targetMs = (fraction.coerceIn(0f, 1f) * dur).toLong()
        audioEngine.seekTo(targetMs)
        _uiState.update { it.copy(positionMs = targetMs) }
    }

    fun toggleShuffle() {
        _uiState.update { it.copy(shuffle = !it.shuffle) }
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
        _uiState.update { it.copy(lyricOffsetMs = if (deltaMs == 0L) 0L else it.lyricOffsetMs + deltaMs) }
    }

    fun toggleLike(trackId: String) {
        persistStore { st ->
            val next = if (trackId in st.likedTrackIds) {
                st.likedTrackIds.filterNot { it == trackId }
            } else {
                listOf(trackId) + st.likedTrackIds
            }
            st.copy(likedTrackIds = next)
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

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        persistStore { st ->
            st.copy(
                playlists = st.playlists.map { p ->
                    if (p.id == playlistId && trackId !in p.trackIds) {
                        p.copy(trackIds = p.trackIds + trackId)
                    } else p
                },
            )
        }
        showNotice("Added to playlist.")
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
            if (st.currentTrack?.id == removed.id) {
                val fallback = next.getOrNull(index.coerceAtMost(next.lastIndex.coerceAtLeast(0)))
                if (fallback != null) {
                    audioEngine.loadTrack(fallback, autoPlay = st.isPlaying, startMs = 0L)
                    fetchLyricsFor(fallback)
                } else {
                    audioEngine.pause()
                }
                st.copy(queue = next, currentTrack = fallback, isPlaying = fallback != null && st.isPlaying)
            } else {
                st.copy(queue = next)
            }
        }
    }

    fun clearQueue() {
        _uiState.update { st ->
            val cur = st.currentTrack
            st.copy(queue = if (cur != null) listOf(cur) else emptyList())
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
        persistStore { it.copy(settings = transform(it.settings)) }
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
        val count = MusicApi.clearLyricsCache()
        _uiState.update { it.copy(lyricsCacheCount = 0) }
        showNotice(if (count > 0) "Cleared $count cached lyric entries." else "Lyrics cache is already empty.")
    }

    fun clearStreamCache() {
        val count = ytmClient.clearStreamCache()
        _uiState.update { it.copy(streamCacheCount = 0) }
        showNotice(if (count > 0) "Cleared $count cached stream URLs." else "Stream URL cache is already empty.")
    }

    fun updateSearchQuery(query: String) {
        _uiState.update {
            if (query.isBlank()) {
                it.copy(
                    searchQuery = query,
                    searchYtmResults = YtmSearchResults(),
                    searchAudiusResults = emptyList(),
                    searchItunesResults = emptyList(),
                    searchError = null,
                )
            } else {
                it.copy(searchQuery = query)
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
        val activeFilter = _uiState.value.searchYtmFilter
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(searchQuery = clean, searchLoading = true, searchError = null) }
            try {
                val ytmDef = async { ytmClient.search(clean, activeFilter) }
                val audDef = async { MusicApi.searchAudiusTracks(clean) }
                val itnDef = async { MusicApi.searchItunesTracks(clean) }
                val ytm = ytmDef.await()
                val aud = audDef.await()
                val itn = itnDef.await()
                _uiState.update {
                    it.copy(
                        searchYtmResults = ytm,
                        searchAudiusResults = aud,
                        searchItunesResults = itn,
                        searchLoading = false,
                        searchError = if (ytm.isEmpty() && aud.isEmpty() && itn.isEmpty()) ytm.error else null,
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

                        val cleanTitle = displayName.substringBeforeLast('.').ifBlank { displayName }
                        val (c1, c2) = pickPalette(cleanTitle + idx)
                        Track(
                            id = "local-${UUID.randomUUID()}",
                            title = cleanTitle,
                            artist = "Local File",
                            album = "Device Library",
                            year = 2026,
                            durationMs = 180_000L,
                            accent = c1,
                            accentSecondary = c2,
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

    fun exportBackupJson(): String = storage.exportJson(_uiState.value.store)

    fun importBackupJson(raw: String): Boolean {
        val parsed = storage.importJson(raw, _uiState.value.store) ?: return false
        persistStore { parsed }
        audioEngine.applyEq(parsed.eq)
        audioEngine.applyFx(parsed.globalFx)
        _uiState.update { it.copy(activeFx = parsed.globalFx) }
        return true
    }

    override fun onCleared() {
        super.onCleared()
        clockJob?.cancel()
        lyricsJob?.cancel()
        streamResolveJob?.cancel()
        searchJob?.cancel()
        browseJob?.cancel()
        ytmFeedJob?.cancel()
        ytmMoodJob?.cancel()
        // Shared audioEngine stays alive inside UtmusicApplication / UtmusicPlaybackService for background playback.
    }
}
