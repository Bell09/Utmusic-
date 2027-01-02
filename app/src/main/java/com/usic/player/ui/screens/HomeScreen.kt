package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmMoodCategory
import com.usic.player.data.ytm.YtmShelf
import com.usic.player.model.DialTileStyle
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ContainedExpressiveLoadingIndicator
import com.usic.player.ui.components.ExpressiveRefreshIndicator
import com.usic.player.ui.components.HomeLoadingSkeleton
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtQuickTween
import com.usic.player.ui.components.YtmShelfSection
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.staggeredEntrance
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicUiState

private val HomeMoodLabels = listOf(
    "All",
    "Relax",
    "Sleep",
    "Sad",
    "Feel good",
    "Energize",
    "Party",
    "Commute",
    "Romance",
    "Focus",
    "Workout",
)

private data class ResolvedHomeSections(
    val speedDial: List<Track>,
    val quickPicks: List<Track>,
    val dailyDiscover: List<Track>,
    val musicVideos: List<Track>,
    val livePerformances: List<Track>,
    val albumsAndSingles: List<HomeReleaseItem>,
    val remainingShelves: List<YtmShelf>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: UsicUiState,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onShuffleMix: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onViewAllPlaylists: () -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
    onRetryLoad: () -> Unit,
    onRetryYtmShelves: () -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    downloadedTrackIds: Set<String> = emptySet(),
    onRefreshHome: () -> Unit = onRetryYtmShelves,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onSelectMood: (String) -> Unit = {},
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    onSelectYtmMood: (YtmMoodCategory) -> Unit = {},
    onClearYtmMood: () -> Unit = {},
    refreshIndicatorColor: Color = accent,
    refreshWaveColors: List<Color> = emptyList(),
    isDarkSurface: Boolean = !LocalUsicTokens.current.isLight,
) {
    val tokens = LocalUsicTokens.current
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    val selectedMood = uiState.homeSelectedMoodLabel.ifBlank { "All" }
    val isMoodFiltered = !selectedMood.equals("All", ignoreCase = true)
    val hasYtmMoods = uiState.ytmExplore.moodCategories.isNotEmpty()

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            onScrollDirectionChanged(true)
        } else {
            kotlinx.coroutines.delay(220L)
            onScrollDirectionChanged(false)
        }
    }

    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
    val pinnedSet = remember(uiState.store.speedDialIds) { uiState.store.speedDialIds.toSet() }

    val tileCorner = tokens.thumbnailCornerDp
    val isGlass = uiState.store.settings.dialTileStyle == DialTileStyle.GLASS

    val sections = remember(
        uiState.allTracks,
        uiState.quickPickTracks,
        uiState.store.speedDialIds,
        uiState.ytmHome.shelves,
        uiState.ytmExplore.shelves,
        uiState.ytmExplore.albums,
        uiState.guestPlaylists,
        uiState.allPlaylists,
    ) {
        resolveHomeSections(uiState)
    }

    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp

    PullToRefreshBox(
        isRefreshing = uiState.isHomeRefreshing,
        onRefresh = onRefreshHome,
        state = pullState,
        indicator = {
            ExpressiveRefreshIndicator(
                state = pullState,
                isRefreshing = uiState.isHomeRefreshing,
                containerColor = Color.Transparent,
                color = refreshIndicatorColor,
                elevation = 0.dp,
                glowColors = refreshWaveColors,
                glowEnabled = false,
                isDarkSurface = isDarkSurface,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
            )
        },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_screen"),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item(key = "home_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Home",
                            style = TextStyle(
                                color = tokens.textHeading,
                                fontFamily = LocalAlloFontFamily.current,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.8).sp,
                                textAlign = TextAlign.End,
                                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 14f, alpha = 0.30f),
                            ),
                            modifier = Modifier.staggeredEntrance(key = "home_title", index = 0, offsetYDp = 12f, initialScale = 0.92f),
                        )
                    }

                    // Clean text-only mood filters using dynamic background theme colors (no pills/circles)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = HomeMoodLabels,
                            key = { _, label -> "mood_${label.lowercase()}" },
                        ) { idx, moodLabel ->
                            val selected = selectedMood.equals(moodLabel, ignoreCase = true)
                            val textColor by animateColorAsState(
                                targetValue = if (selected) tokens.textHeading else tokens.textMuted.copy(alpha = 0.78f),
                                animationSpec = UtColorTween,
                                label = "mood_text_$moodLabel",
                            )
                            val moodScale by animateFloatAsState(
                                targetValue = if (selected) 1.08f else 0.96f,
                                animationSpec = spring(dampingRatio = 0.56f, stiffness = 420f),
                                label = "mood_scale_$moodLabel",
                            )
                            Text(
                                text = moodLabel,
                                style = TextStyle(
                                    color = textColor,
                                    fontFamily = LocalAlloFontFamily.current,
                                    fontSize = if (selected) 15.5.sp else 14.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    letterSpacing = if (selected) (-0.2).sp else 0.sp,
                                    shadow = if (selected) {
                                        headingGlowShadow(
                                            accent,
                                            isLight = tokens.isLight,
                                            blurRadius = 12f,
                                            alpha = 0.42f,
                                        )
                                    } else null,
                                ),
                                modifier = Modifier
                                    .staggeredEntrance(key = "mood_enter_$moodLabel", index = idx, delayStepMs = 24L, offsetYDp = 8f)
                                    .graphicsLayer {
                                        scaleX = moodScale
                                        scaleY = moodScale
                                    }
                                    .tapScale(pressedScale = 0.90f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onSelectMood(moodLabel) }
                                    .padding(vertical = 8.dp, horizontal = 2.dp)
                                    .testTag("home_mood_${moodLabel.lowercase().replace(" ", "_")}"),
                            )
                        }
                    }
                }
            }

            if (!uiState.loadError.isNullOrBlank()) {
                item(key = "home_load_error") {
                    ApiWarningBanner(
                        message = uiState.loadError,
                        onRetry = onRetryLoad,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }

            if (isMoodFiltered) {
                if (uiState.homeMoodLoading && uiState.homeMoodShelves.isEmpty()) {
                    item(key = "home_mood_loading") {
                        HomeLoadingSkeleton(accent = accent)
                    }
                } else if (!uiState.homeMoodError.isNullOrBlank() && uiState.homeMoodShelves.isEmpty()) {
                    item(key = "home_mood_error") {
                        ApiWarningBanner(
                            message = uiState.homeMoodError,
                            onRetry = { onSelectMood(selectedMood) },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                } else {
                    items(
                        items = uiState.homeMoodShelves,
                        key = { "hmood_${selectedMood.lowercase()}_${it.id}" },
                    ) { shelf ->
                        val isVideoShelf = shelf.title.contains("video", ignoreCase = true) &&
                            shelf.tracks.isNotEmpty() &&
                            shelf.albums.isEmpty() &&
                            shelf.playlists.isEmpty()
                        val isSongsOnly = shelf.tracks.isNotEmpty() &&
                            shelf.albums.isEmpty() &&
                            shelf.playlists.isEmpty() &&
                            shelf.artists.isEmpty()
                        when {
                            isVideoShelf -> HomeVideoCarouselSection(
                                title = shelf.title,
                                tracks = shelf.tracks,
                                currentTrackId = uiState.currentTrack?.id,
                                isPlaying = uiState.isPlaying,
                                accent = accent,
                                sectionTag = "hmood_video_${shelf.id}",
                                onPlayTrack = onPlayTrack,
                                modifier = Modifier.animateItem(),
                            )
                            isSongsOnly -> HomeCompactSongsPagerSection(
                                title = shelf.title,
                                tracks = shelf.tracks,
                                currentTrackId = uiState.currentTrack?.id,
                                isPlaying = uiState.isPlaying,
                                likedSet = likedSet,
                                pinnedSet = pinnedSet,
                                downloadedSet = downloadedTrackIds,
                                userPlaylists = uiState.allPlaylists,
                                accent = accent,
                                sectionTag = "hmood_songs_${shelf.id}",
                                onPlayTrack = onPlayTrack,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onToggleLike = onToggleLike,
                                onTogglePin = onTogglePin,
                                onAddToPlaylist = onAddToPlaylist,
                                onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                onGoToArtist = onGoToArtist,
                                onStartRadio = onStartRadio,
                                onDownload = onDownload,
                                onRemoveDownload = onRemoveDownload,
                                modifier = Modifier.animateItem(),
                            )
                            else -> YtmShelfSection(
                                shelf = shelf,
                                currentTrackId = uiState.currentTrack?.id,
                                isPlaying = uiState.isPlaying,
                                likedSet = likedSet,
                                accent = accent,
                                onPlayTrack = onPlayTrack,
                                onToggleLike = onToggleLike,
                                onOpenPlaylist = onOpenPlaylist,
                                onOpenYtmBrowse = onOpenYtmBrowse,
                                pinnedSet = pinnedSet,
                                downloadedSet = downloadedTrackIds,
                                userPlaylists = uiState.allPlaylists,
                                onTogglePin = onTogglePin,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onAddToPlaylist = onAddToPlaylist,
                                onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                onGoToArtist = onGoToArtist,
                                onStartRadio = onStartRadio,
                                onDownload = onDownload,
                                onRemoveDownload = onRemoveDownload,
                                horizontalPadding = 12.dp,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            } else {
            // 1 & 2. Speed dial + Quick picks grouped tightly so dots sit cleanly right above Quick picks
            if (sections.speedDial.isNotEmpty() || sections.quickPicks.isNotEmpty()) {
                item(key = "home_speed_dial_and_quick_picks") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .staggeredEntrance(key = "home_top_group", index = 1),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (sections.speedDial.isNotEmpty()) {
                            HomeSpeedDialSection(
                                tracks = sections.speedDial,
                                currentTrackId = uiState.currentTrack?.id,
                                isPlaying = uiState.isPlaying,
                                pinnedSet = pinnedSet,
                                accent = accent,
                                tileCorner = tileCorner,
                                isGlass = isGlass,
                                onPlayTrack = onPlayTrack,
                                onTogglePin = onTogglePin,
                                onShuffleMix = onShuffleMix,
                            )
                        }
                        if (sections.quickPicks.isNotEmpty()) {
                            HomeCompactSongsPagerSection(
                                title = "Quick picks",
                                tracks = sections.quickPicks,
                                currentTrackId = uiState.currentTrack?.id,
                                isPlaying = uiState.isPlaying,
                                likedSet = likedSet,
                                pinnedSet = pinnedSet,
                                downloadedSet = downloadedTrackIds,
                                userPlaylists = uiState.allPlaylists,
                                accent = accent,
                                sectionTag = "home_quick_picks_section",
                                onPlayTrack = onPlayTrack,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onToggleLike = onToggleLike,
                                onTogglePin = onTogglePin,
                                onAddToPlaylist = onAddToPlaylist,
                                onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                onGoToArtist = onGoToArtist,
                                onStartRadio = onStartRadio,
                                onDownload = onDownload,
                                onRemoveDownload = onRemoveDownload,
                            )
                        }
                    }
                }
            }

            if (uiState.ytmHomeLoading && uiState.ytmHome.shelves.isEmpty()) {
                item(key = "home_ytm_loading") {
                    HomeLoadingSkeleton(accent = accent)
                }
            } else if (!uiState.ytmHome.error.isNullOrBlank() && uiState.ytmHome.shelves.isEmpty()) {
                item(key = "home_ytm_error") {
                    ApiWarningBanner(
                        message = uiState.ytmHome.error,
                        onRetry = onRetryYtmShelves,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }

            // 3. Your daily discover (hero discovery cards right below Quick picks to break up song rows)
            if (sections.dailyDiscover.isNotEmpty()) {
                item(key = "home_daily_discover") {
                    HomeDailyDiscoverSection(
                        tracks = sections.dailyDiscover,
                        currentTrackId = uiState.currentTrack?.id,
                        isPlaying = uiState.isPlaying,
                        accent = accent,
                        onPlayTrack = onPlayTrack,
                        modifier = Modifier
                            .animateItem()
                            .staggeredEntrance(key = "home_discover_enter", index = 2),
                    )
                }
            }

            // 4. Moods & genres grid (live YouTube Music categories)
            if (hasYtmMoods) {
                item(key = "home_ytm_moods") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .staggeredEntrance(key = "home_moods_enter", index = 3),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Moods & genres",
                                style = TextStyle(
                                    color = tokens.text,
                                    fontFamily = LocalAlloFontFamily.current,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.35).sp,
                                    shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                                ),
                            )
                            AnimatedVisibility(
                                visible = uiState.ytmSelectedMood != null,
                                enter = fadeIn(UtQuickTween) + scaleIn(initialScale = 0.85f),
                                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f),
                            ) {
                                TextButton(
                                    onClick = onClearYtmMood,
                                    modifier = Modifier.testTag("home_clear_ytm_mood_filter"),
                                ) {
                                    Text("Clear", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        val columns = remember(uiState.ytmExplore.moodCategories) {
                            uiState.ytmExplore.moodCategories.chunked(3)
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(
                                items = columns,
                                key = { idx, _ -> "home_ytm_mood_col_$idx" },
                                contentType = { _, _ -> "ytm_mood_col" },
                            ) { _, col ->
                                Column(
                                    modifier = Modifier.width(164.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    col.forEach { category ->
                                        val moodColor = parseHexColor(category.colorHex)
                                        val active = uiState.ytmSelectedMood?.label == category.label
                                        val tileBg by animateColorAsState(
                                            targetValue = if (active) moodColor.copy(alpha = 0.16f) else Color.Transparent,
                                            animationSpec = UtColorTween,
                                            label = "home_ytm_mood_bg_${category.label}",
                                        )
                                        val tileBorder by animateColorAsState(
                                            targetValue = if (active) moodColor.copy(alpha = 0.65f) else tokens.text.copy(alpha = 0.10f),
                                            animationSpec = UtColorTween,
                                            label = "home_ytm_mood_border_${category.label}",
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(tileBg)
                                                .border(1.dp, tileBorder, RoundedCornerShape(10.dp))
                                                .clickable { onSelectYtmMood(category) }
                                                .testTag("home_ytm_mood_${category.label.lowercase().replace(' ', '_')}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(5.dp)
                                                    .height(48.dp)
                                                    .background(moodColor),
                                            )
                                            Text(
                                                text = category.label,
                                                color = tokens.text,
                                                fontSize = 13.5.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected Moods & genres shelves
            if (uiState.ytmSelectedMood != null) {
                if (uiState.ytmMoodLoading) {
                    item(key = "home_ytm_mood_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ContainedExpressiveLoadingIndicator(
                                modifier = Modifier.size(48.dp),
                                color = accent,
                                containerColor = accent.copy(alpha = 0.16f),
                                contentDescription = "Loading mood",
                            )
                        }
                    }
                } else if (!uiState.ytmMoodError.isNullOrBlank()) {
                    item(key = "home_ytm_mood_error") {
                        ApiWarningBanner(
                            message = uiState.ytmMoodError,
                            onRetry = { onSelectYtmMood(uiState.ytmSelectedMood) },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                } else {
                    items(
                        items = uiState.ytmMoodShelves,
                        key = { "hm_ytm_${it.id}" },
                        contentType = { "ytm_shelf" },
                    ) { shelf ->
                        YtmShelfSection(
                            shelf = shelf,
                            currentTrackId = uiState.currentTrack?.id,
                            isPlaying = uiState.isPlaying,
                            likedSet = likedSet,
                            accent = accent,
                            onPlayTrack = onPlayTrack,
                            onToggleLike = onToggleLike,
                            onOpenPlaylist = onOpenPlaylist,
                            onOpenYtmBrowse = onOpenYtmBrowse,
                            pinnedSet = pinnedSet,
                            downloadedSet = downloadedTrackIds,
                            userPlaylists = uiState.allPlaylists,
                            onTogglePin = onTogglePin,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onAddToPlaylist = onAddToPlaylist,
                            onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                            onGoToArtist = onGoToArtist,
                            onStartRadio = onStartRadio,
                            onDownload = onDownload,
                            onRemoveDownload = onRemoveDownload,
                            horizontalPadding = 12.dp,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

        // 5. Albums & singles (square rounded artwork carousel)
        if (sections.albumsAndSingles.isNotEmpty()) {
            item(key = "home_albums_singles") {
                HomeAlbumsAndSinglesSection(
                    items = sections.albumsAndSingles,
                    accent = accent,
                    onOpenAlbum = onOpenYtmBrowse,
                    onOpenPlaylist = onOpenPlaylist,
                    modifier = Modifier
                        .animateItem()
                        .staggeredEntrance(key = "home_albums_enter", index = 4),
                )
            }
        }

        // 6. Music videos (16:9 wide rounded thumbnail carousel)
        if (sections.musicVideos.isNotEmpty()) {
            item(key = "home_music_videos") {
                HomeVideoCarouselSection(
                    title = "Music videos",
                    tracks = sections.musicVideos,
                    currentTrackId = uiState.currentTrack?.id,
                    isPlaying = uiState.isPlaying,
                    accent = accent,
                    sectionTag = "home_music_videos_section",
                    onPlayTrack = onPlayTrack,
                    modifier = Modifier
                        .animateItem()
                        .staggeredEntrance(key = "home_videos_enter", index = 5),
                )
            }
        }

        // 7. Remaining personalized YouTube Music shelves (Song mix, playlists, artists, albums)
        if (sections.remainingShelves.isNotEmpty()) {
            items(
                items = sections.remainingShelves,
                key = { "h_ytm_${it.id}" },
                contentType = { shelf ->
                    if (shelf.tracks.isNotEmpty() && shelf.albums.isEmpty() && shelf.playlists.isEmpty() && shelf.artists.isEmpty()) {
                        "home_compact_songs_shelf"
                    } else {
                        "ytm_shelf"
                    }
                },
            ) { shelf ->
                val isSongsOnlyShelf = shelf.tracks.isNotEmpty() &&
                    shelf.albums.isEmpty() &&
                    shelf.playlists.isEmpty() &&
                    shelf.artists.isEmpty()
                if (isSongsOnlyShelf) {
                    HomeCompactSongsPagerSection(
                        title = shelf.title,
                        tracks = shelf.tracks,
                        currentTrackId = uiState.currentTrack?.id,
                        isPlaying = uiState.isPlaying,
                        likedSet = likedSet,
                        pinnedSet = pinnedSet,
                        downloadedSet = downloadedTrackIds,
                        userPlaylists = uiState.allPlaylists,
                        accent = accent,
                        sectionTag = "h_ytm_${shelf.id}",
                        onPlayTrack = onPlayTrack,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onToggleLike = onToggleLike,
                        onTogglePin = onTogglePin,
                        onAddToPlaylist = onAddToPlaylist,
                        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                        onGoToArtist = onGoToArtist,
                        onStartRadio = onStartRadio,
                        onDownload = onDownload,
                        onRemoveDownload = onRemoveDownload,
                        rowsPerPage = if (shelf.title.contains("forgotten", ignoreCase = true)) 2 else 4,
                        modifier = Modifier.animateItem(),
                    )
                } else {
                    YtmShelfSection(
                        shelf = shelf,
                        currentTrackId = uiState.currentTrack?.id,
                        isPlaying = uiState.isPlaying,
                        likedSet = likedSet,
                        accent = accent,
                        onPlayTrack = onPlayTrack,
                        onToggleLike = onToggleLike,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenYtmBrowse = onOpenYtmBrowse,
                        pinnedSet = pinnedSet,
                        downloadedSet = downloadedTrackIds,
                        userPlaylists = uiState.allPlaylists,
                        onTogglePin = onTogglePin,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onAddToPlaylist = onAddToPlaylist,
                        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                        onGoToArtist = onGoToArtist,
                        onStartRadio = onStartRadio,
                        onDownload = onDownload,
                        onRemoveDownload = onRemoveDownload,
                        horizontalPadding = 12.dp,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

        // 8. Live performances (16:9 wide rounded thumbnail carousel anchored at the bottom)
        if (sections.livePerformances.isNotEmpty()) {
            item(key = "home_live_performances") {
                HomeVideoCarouselSection(
                    title = "Live performances",
                    tracks = sections.livePerformances,
                    currentTrackId = uiState.currentTrack?.id,
                    isPlaying = uiState.isPlaying,
                    accent = accent,
                    sectionTag = "home_live_performances_section",
                    onPlayTrack = onPlayTrack,
                    modifier = Modifier
                        .animateItem()
                        .staggeredEntrance(key = "home_live_enter", index = 6),
                )
            }
        }
            } // end else (!isMoodFiltered)
    }
    }
}

private fun resolveHomeSections(uiState: UsicUiState): ResolvedHomeSections {
    val allTracks = uiState.allTracks.distinctBy { it.id }
    val pinned = uiState.store.speedDialIds.mapNotNull { id -> allTracks.find { it.id == id } }
    val speedDialRest = allTracks.filter { track -> pinned.none { it.id == track.id } }
    val speedDial = (pinned + speedDialRest).take(26)

    val combinedShelves = (uiState.ytmHome.shelves + uiState.ytmExplore.shelves).distinctBy { it.id }
    val consumedIds = mutableSetOf<String>()

    fun matchTrackShelf(predicate: (String) -> Boolean): YtmShelf? {
        val found = combinedShelves.firstOrNull { shelf ->
            shelf.id !in consumedIds && shelf.tracks.isNotEmpty() && predicate(shelf.title.lowercase())
        }
        if (found != null) consumedIds.add(found.id)
        return found
    }

    val quickPickShelf = matchTrackShelf { it.contains("quick pick") }
    matchTrackShelf { it.contains("trending") }
    val discoverShelf = matchTrackShelf {
        it.contains("discover") || it.contains("daily") || it.contains("listen again") ||
            it.contains("mixed for you") || it.contains("forgotten")
    }
    val musicVideosShelf = matchTrackShelf {
        it.contains("music video") || (it.contains("video") && !it.contains("live"))
    }
    val liveShelf = matchTrackShelf {
        it.contains("live") || it.contains("performance") || it.contains("concert")
    }

    val albumShelf = combinedShelves.firstOrNull { shelf ->
        shelf.id !in consumedIds && shelf.albums.isNotEmpty() && shelf.title.lowercase().let { t ->
            t.contains("album") || t.contains("single") || t.contains("release")
        }
    }?.also { consumedIds.add(it.id) }

    val quickPicks = (quickPickShelf?.tracks.orEmpty() + uiState.quickPickTracks + allTracks)
        .distinctBy { it.id }
        .take(16)

    val shelfTracksPool = combinedShelves
        .filter { it.id !in consumedIds }
        .flatMap { it.tracks }
        .distinctBy { it.id }

    val quickPickTopIds = quickPicks.take(8).mapTo(HashSet()) { it.id }
    val discover = if (!discoverShelf?.tracks.isNullOrEmpty()) {
        discoverShelf!!.tracks.distinctBy { it.id }.take(10)
    } else {
        val preferred = (shelfTracksPool + allTracks)
            .distinctBy { it.id }
            .filter { it.id !in quickPickTopIds }
        (preferred.ifEmpty { allTracks }).take(10)
    }

    val videoKeywordTracks = allTracks.filter { track ->
        val hay = "${track.title} ${track.album}".lowercase()
        hay.contains("video") || hay.contains("official") || hay.contains("mv") || hay.contains("visualizer")
    }
    val discoverIds = discover.mapTo(HashSet()) { it.id }
    val musicVideos = if (!musicVideosShelf?.tracks.isNullOrEmpty()) {
        musicVideosShelf!!.tracks.distinctBy { it.id }.take(12)
    } else {
        val base = (videoKeywordTracks + shelfTracksPool + allTracks)
            .distinctBy { it.id }
        val nonDiscover = base.filter { it.id !in discoverIds }
        (if (nonDiscover.size >= 4) nonDiscover else base).take(12)
    }

    val musicVideoIds = musicVideos.mapTo(HashSet()) { it.id }
    val liveKeywordTracks = allTracks.filter { track ->
        val hay = "${track.title} ${track.album}".lowercase()
        hay.contains("live") || hay.contains("acoustic") || hay.contains("session") ||
            hay.contains("concert") || hay.contains("unplugged") || hay.contains("performance") ||
            hay.contains("tiny desk") || hay.contains("vevo")
    }
    val livePerformances = if (!liveShelf?.tracks.isNullOrEmpty()) {
        liveShelf!!.tracks.distinctBy { it.id }.take(12)
    } else {
        val base = (liveKeywordTracks + allTracks.reversed() + shelfTracksPool)
            .distinctBy { it.id }
        val distinct = base.filter { it.id !in musicVideoIds }
        (if (distinct.size >= 4) distinct else base).take(12)
    }

    val albumItems = buildList {
        val rawAlbums = (albumShelf?.albums.orEmpty() +
            uiState.ytmExplore.albums +
            combinedShelves.flatMap { it.albums })
            .distinctBy { it.browseId }

        rawAlbums.take(16).forEach { album ->
            val kind = if (album.artist.contains("single", ignoreCase = true) ||
                album.year.contains("single", ignoreCase = true)
            ) {
                "Single"
            } else {
                "Album"
            }
            val sub = listOfNotNull(
                kind,
                album.artist.takeIf { it.isNotBlank() },
            ).joinToString(" • ")
            add(
                HomeReleaseItem.Album(
                    browseId = album.browseId,
                    title = album.title,
                    subtitle = sub,
                    artworkUrl = album.artworkUrl,
                ),
            )
        }

        if (isEmpty()) {
            (uiState.guestPlaylists + uiState.allPlaylists)
                .distinctBy { it.id }
                .take(12)
                .forEach { pl ->
                    val sub = pl.description.ifBlank {
                        pl.itemCount?.let { "$it songs" } ?: "Playlist"
                    }
                    add(
                        HomeReleaseItem.PlaylistRelease(
                            playlist = pl,
                            title = pl.name,
                            subtitle = sub,
                            artworkUrl = pl.artworkUrl,
                            accentHex = pl.accent,
                            accentSecondaryHex = pl.accentSecondary,
                        ),
                    )
                }
        }
    }

    val remainingShelves = uiState.ytmHome.shelves
        .filter { it.id !in consumedIds && !it.title.contains("trending", ignoreCase = true) }
        .distinctBy { it.id }

    return ResolvedHomeSections(
        speedDial = speedDial,
        quickPicks = quickPicks,
        dailyDiscover = discover,
        musicVideos = musicVideos,
        livePerformances = livePerformances,
        albumsAndSingles = albumItems,
        remainingShelves = remainingShelves,
    )
}
