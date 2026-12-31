package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.EXPLORE_CHART_COUNTRIES
import com.usic.player.data.ytm.YtmMoodCategory
import com.usic.player.data.ytm.YtmShelf
import com.usic.player.data.ytm.findExploreCountry
import com.usic.player.model.DialTileStyle
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.HomeLoadingSkeleton
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtQuickTween
import com.usic.player.ui.components.YtmShelfSection
import com.usic.player.ui.components.headingGlowShadow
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
    val trending: List<Track>,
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
    onSelectCountry: (String) -> Unit = {},
    onSelectYtmMood: (YtmMoodCategory) -> Unit = {},
    onClearYtmMood: () -> Unit = {},
) {
    val tokens = LocalUsicTokens.current
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    var showCountrySheet by remember { mutableStateOf(false) }
    val selectedMood = uiState.homeSelectedMoodLabel.ifBlank { "All" }
    val isMoodFiltered = !selectedMood.equals("All", ignoreCase = true)
    val activeCountryCode = uiState.ytmExplore.countryCode.ifBlank { uiState.store.settings.exploreCountryCode }
    val activeCountry = remember(activeCountryCode) { findExploreCountry(activeCountryCode) }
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

    val tileCorner = when (uiState.store.settings.dialTileStyle) {
        DialTileStyle.EDGE -> 12.dp
        DialTileStyle.GLASS -> 16.dp
        DialTileStyle.NONE -> 0.dp
    }
    val isGlass = uiState.store.settings.dialTileStyle == DialTileStyle.GLASS

    val sections = remember(
        uiState.allTracks,
        uiState.quickPickTracks,
        uiState.trendingTracks,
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
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = uiState.isHomeRefreshing,
                containerColor = if (tokens.isLight) Color.White else Color(0xFF1C1E26),
                color = accent,
                modifier = Modifier.align(Alignment.TopCenter),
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
                            .padding(start = 16.dp, end = 24.dp, top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .tapScale(pressedScale = 0.94f)
                                .clip(CircleShape)
                                .clickable { showCountrySheet = true }
                                .testTag("home_country_picker"),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (tokens.isLight) Color.Black.copy(alpha = 0.06f)
                                        else Color.White.copy(alpha = 0.10f),
                                    )
                                    .border(
                                        0.85.dp,
                                        if (tokens.isLight) Color.Black.copy(alpha = 0.10f)
                                        else Color.White.copy(alpha = 0.18f),
                                        CircleShape,
                                    )
                                    .padding(start = 11.dp, end = 9.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(accent.copy(alpha = 0.18f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = activeCountry.badge,
                                        color = accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp,
                                    )
                                }
                                Text(
                                    text = activeCountry.name,
                                    color = tokens.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Change charts country or region",
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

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
                        )
                    }

                    // Clean text-only mood filters using dynamic background theme colors (no pills/circles)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(
                            items = HomeMoodLabels,
                            key = { "mood_${it.lowercase()}" },
                        ) { moodLabel ->
                            val selected = selectedMood.equals(moodLabel, ignoreCase = true)
                            val textColor by animateColorAsState(
                                targetValue = if (selected) tokens.textHeading else tokens.textMuted.copy(alpha = 0.78f),
                                animationSpec = UtColorTween,
                                label = "mood_text_$moodLabel",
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
                        modifier = Modifier.fillMaxWidth(),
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
                    )
                }
            }

            // 4. Trending songs for you (4-row vertical column pager)
            if (sections.trending.isNotEmpty()) {
                item(key = "home_trending_songs") {
                    HomeCompactSongsPagerSection(
                        title = "Trending songs for you",
                        tracks = sections.trending,
                        currentTrackId = uiState.currentTrack?.id,
                        isPlaying = uiState.isPlaying,
                        likedSet = likedSet,
                        pinnedSet = pinnedSet,
                        downloadedSet = downloadedTrackIds,
                        userPlaylists = uiState.allPlaylists,
                        accent = accent,
                        sectionTag = "home_trending_section",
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

            // 4.5 Moods & genres grid (live YouTube Music categories)
            if (hasYtmMoods) {
                item(key = "home_ytm_moods") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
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
                            CircularProgressIndicator(color = accent)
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

            // 4.6 Live Regional Charts (Charts · GL Global / country + Video charts, Top artists, etc.)
            if (uiState.ytmExplore.chartShelves.isNotEmpty() && uiState.ytmSelectedMood == null) {
                item(key = "home_charts_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .testTag("home_charts_region_header"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Charts · ${activeCountry.badge} ${activeCountry.name}",
                                style = TextStyle(
                                    color = tokens.textHeading,
                                    fontFamily = LocalAlloFontFamily.current,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp,
                                    shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (uiState.ytmExploreLoading) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                items(
                    items = uiState.ytmExplore.chartShelves,
                    key = { "hchart_${activeCountry.code}_${it.id}" },
                    contentType = { "ytm_chart_shelf" },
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

        // 5. Albums & singles (square rounded artwork carousel)
        if (sections.albumsAndSingles.isNotEmpty()) {
            item(key = "home_albums_singles") {
                HomeAlbumsAndSinglesSection(
                    items = sections.albumsAndSingles,
                    accent = accent,
                    onOpenAlbum = onOpenYtmBrowse,
                    onOpenPlaylist = onOpenPlaylist,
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
                )
            }
        }
            } // end else (!isMoodFiltered)
    }
    }

    if (showCountrySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCountrySheet = false },
            sheetState = sheetState,
            containerColor = if (tokens.isLight) Color(0xFFF6F6F9) else Color(0xFF15161D),
            contentColor = tokens.text,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Charts & discovery region",
                        color = tokens.textHeading,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "Choose Global or a country to load live YouTube Music charts and trending releases",
                        color = tokens.textMuted,
                        fontSize = 12.5.sp,
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .testTag("home_country_sheet_list"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        items = EXPLORE_CHART_COUNTRIES,
                        key = { it.code },
                    ) { country ->
                        val selected = country.code.equals(activeCountry.code, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) accent.copy(alpha = 0.14f) else Color.Transparent,
                                )
                                .clickable {
                                    showCountrySheet = false
                                    onSelectCountry(country.code)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("home_country_${country.code.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (selected) accent.copy(alpha = 0.20f)
                                        else tokens.text.copy(alpha = 0.08f),
                                    )
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = country.badge,
                                    color = if (selected) accent else tokens.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.4.sp,
                                )
                            }
                            Text(
                                text = country.name,
                                color = if (selected) accent else tokens.text,
                                fontSize = 15.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = country.code,
                                color = tokens.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected region",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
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
    val trendingShelf = matchTrackShelf { it.contains("trending") }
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

    val trendingPool = (trendingShelf?.tracks.orEmpty() + uiState.trendingTracks + allTracks.drop(4))
        .distinctBy { it.id }
    val trending = trendingPool.take(16)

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
        .filter { it.id !in consumedIds }
        .distinctBy { it.id }

    return ResolvedHomeSections(
        speedDial = speedDial,
        quickPicks = quickPicks,
        trending = trending,
        dailyDiscover = discover,
        musicVideos = musicVideos,
        livePerformances = livePerformances,
        albumsAndSingles = albumItems,
        remainingShelves = remainingShelves,
    )
}
