package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import com.usic.player.data.ytm.findExploreCountry
import com.usic.player.model.ArtistSummary
import com.usic.player.model.MoodId
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.HomeLoadingSkeleton
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtQuickTween
import com.usic.player.ui.components.YtmShelfSection
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicUiState

private val EXPLORE_MOODS = listOf(
    MoodId.WORKOUT,
    MoodId.ENERGIZE,
    MoodId.FEEL_GOOD,
    MoodId.RELAX,
)
private val EXPLORE_MOOD_ROWS = EXPLORE_MOODS.chunked(2)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    uiState: UsicUiState,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
    onSelectYtmMood: (YtmMoodCategory) -> Unit,
    onClearYtmMood: () -> Unit,
    onRetryYtmShelves: () -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    downloadedTrackIds: Set<String> = emptySet(),
    onRefreshExplore: () -> Unit = onRetryYtmShelves,
    onSelectCountry: (String) -> Unit = {},
    onTogglePin: ((String) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    onCycleSimilarSeed: () -> Unit = {},
    onRetrySimilarTo: () -> Unit = {},
) {
    val tokens = LocalUsicTokens.current
    var selectedLocalMood by remember { mutableStateOf<MoodId?>(null) }
    var showCountrySheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            onScrollDirectionChanged(true)
        } else {
            kotlinx.coroutines.delay(220L)
            onScrollDirectionChanged(false)
        }
    }

    val activeCountryCode = uiState.ytmExplore.countryCode.ifBlank { uiState.store.settings.exploreCountryCode }
    val activeCountry = remember(activeCountryCode) { findExploreCountry(activeCountryCode) }
    val filteredTracks = remember(uiState.allTracks, selectedLocalMood) {
        val all = uiState.allTracks
        if (selectedLocalMood == null) all
        else all.filter { selectedLocalMood in it.moods }.ifEmpty { all }
    }
    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
    val pinnedSet = remember(uiState.store.speedDialIds) { uiState.store.speedDialIds.toSet() }
    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp
    val hasYtmMoods = uiState.ytmExplore.moodCategories.isNotEmpty()
    val hasYtmExploreContent = uiState.ytmExplore.shelves.isNotEmpty() || uiState.ytmExplore.chartShelves.isNotEmpty() || hasYtmMoods

    PullToRefreshBox(
        isRefreshing = uiState.isExploreRefreshing,
        onRefresh = onRefreshExplore,
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = uiState.isExploreRefreshing,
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
                .testTag("explore_screen"),
            contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 8.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item(key = "explore_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 10.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Country / Region selector pill (>=48dp touch target)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tapScale(pressedScale = 0.94f)
                            .clip(CircleShape)
                            .clickable { showCountrySheet = true }
                            .testTag("explore_country_picker"),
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
                        text = "Explore",
                        style = TextStyle(
                            color = tokens.textHeading,
                            fontFamily = LocalAlloFontFamily.current,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.8).sp,
                            shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 14f, alpha = 0.30f),
                        ),
                    )
                }
            }

            // Initial shimmer / error feedback
            if (uiState.ytmExploreLoading && !hasYtmExploreContent) {
                item(key = "explore_loading_skeleton") {
                    HomeLoadingSkeleton(accent = accent)
                }
            } else if (!uiState.ytmExplore.error.isNullOrBlank() && !hasYtmExploreContent) {
                item(key = "explore_error_banner") {
                    ApiWarningBanner(
                        message = uiState.ytmExplore.error,
                        onRetry = onRetryYtmShelves,
                    )
                }
            }

            // Live YouTube Music Moods & genres (localized to active region)
            if (hasYtmMoods) {
                item(key = "explore_ytm_moods") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Moods & genres",
                                style = TextStyle(
                                    color = tokens.text,
                                    fontFamily = LocalAlloFontFamily.current,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp,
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
                                    modifier = Modifier.testTag("clear_mood_filter"),
                                ) {
                                    Text("Clear", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        val columns = remember(uiState.ytmExplore.moodCategories) {
                            uiState.ytmExplore.moodCategories.chunked(3)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(
                                items = columns,
                                key = { idx, _ -> "ytm_mood_col_$idx" },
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
                                            label = "ytm_mood_bg_${category.label}",
                                        )
                                        val tileBorder by animateColorAsState(
                                            targetValue = if (active) moodColor.copy(alpha = 0.65f) else tokens.text.copy(alpha = 0.10f),
                                            animationSpec = UtColorTween,
                                            label = "ytm_mood_border_${category.label}",
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(tileBg)
                                                .border(1.dp, tileBorder, RoundedCornerShape(10.dp))
                                                .clickable { onSelectYtmMood(category) }
                                                .testTag("ytm_mood_${category.label.lowercase().replace(' ', '_')}"),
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
            } else {
                item(key = "explore_local_moods") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Filter charts by mood",
                                style = TextStyle(
                                    color = tokens.text,
                                    fontFamily = LocalAlloFontFamily.current,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp,
                                    shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                                ),
                            )
                            AnimatedVisibility(
                                visible = selectedLocalMood != null,
                                enter = fadeIn(UtQuickTween) + scaleIn(initialScale = 0.85f),
                                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f),
                            ) {
                                TextButton(
                                    onClick = { selectedLocalMood = null },
                                    modifier = Modifier.testTag("clear_mood_filter"),
                                ) {
                                    Text("Clear", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EXPLORE_MOOD_ROWS.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    row.forEach { mood ->
                                        val moodColor = parseHexColor(mood.colorHex)
                                        val active = selectedLocalMood == mood
                                        val tileBg by animateColorAsState(
                                            targetValue = if (active) moodColor.copy(alpha = 0.14f) else Color.Transparent,
                                            animationSpec = UtColorTween,
                                            label = "mood_bg_${mood.name}",
                                        )
                                        val tileBorder by animateColorAsState(
                                            targetValue = if (active) moodColor.copy(alpha = 0.6f) else tokens.text.copy(alpha = 0.10f),
                                            animationSpec = UtColorTween,
                                            label = "mood_border_${mood.name}",
                                        )
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(52.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(tileBg)
                                                .border(1.dp, tileBorder, RoundedCornerShape(10.dp))
                                                .clickable {
                                                    selectedLocalMood = if (active) null else mood
                                                }
                                                .testTag("mood_tile_${mood.name.lowercase()}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(5.dp)
                                                    .height(52.dp)
                                                    .background(moodColor),
                                            )
                                            Text(
                                                text = mood.label,
                                                color = tokens.text,
                                                fontSize = 14.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected YouTube Music Mood Shelves
            if (uiState.ytmSelectedMood != null) {
                if (uiState.ytmMoodLoading) {
                    item(key = "explore_mood_loading") {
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
                    item(key = "explore_mood_error") {
                        ApiWarningBanner(
                            message = uiState.ytmMoodError,
                            onRetry = { onSelectYtmMood(uiState.ytmSelectedMood) },
                        )
                    }
                } else {
                    items(
                        items = uiState.ytmMoodShelves,
                        key = { "m_ytm_${it.id}" },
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
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            // Live Regional Charts (from FEmusic_charts for selected country)
            if (uiState.ytmExplore.chartShelves.isNotEmpty() && uiState.ytmSelectedMood == null) {
                item(key = "explore_charts_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("explore_charts_region_header"),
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
                    key = { "chart_ytm_${activeCountry.code}_${it.id}" },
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
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            // Live YouTube Music Explore shelves (New albums & singles, Trending, etc.)
            if (uiState.ytmExplore.shelves.isNotEmpty() && uiState.ytmSelectedMood == null) {
                items(
                    items = uiState.ytmExplore.shelves,
                    key = { "e_ytm_${activeCountry.code}_${it.id}" },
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
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            // "Similar to <Artist / Track>" live related discovery section
            if (uiState.ytmSelectedMood == null &&
                (uiState.similarToState.seed != null || uiState.similarToState.shelves.isNotEmpty() || uiState.similarToState.loading)
            ) {
                item(key = "explore_similar_to") {
                    SimilarToDiscoverySection(
                        state = uiState.similarToState,
                        currentTrackId = uiState.currentTrack?.id,
                        isPlaying = uiState.isPlaying,
                        likedSet = likedSet,
                        pinnedSet = pinnedSet,
                        downloadedSet = downloadedTrackIds,
                        userPlaylists = uiState.allPlaylists,
                        accent = accent,
                        sectionTag = "explore_similar_to_section",
                        onCycleSeed = onCycleSimilarSeed,
                        onRetry = onRetrySimilarTo,
                        onPlayTrack = onPlayTrack,
                        onToggleLike = onToggleLike,
                        onTogglePin = { id -> onTogglePin?.invoke(id) },
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenYtmBrowse = onOpenYtmBrowse,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onAddToPlaylist = onAddToPlaylist,
                        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                        onGoToArtist = onGoToArtist,
                        onStartRadio = onStartRadio,
                        onDownload = onDownload,
                        onRemoveDownload = onRemoveDownload,
                        horizontalPadding = 0.dp,
                    )
                }
            }

            // New releases horizontal shelf (from live catalog fallback)
            if (filteredTracks.isNotEmpty()) {
                item(key = "explore_new_releases") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AnimatedContent(
                            targetState = if (selectedLocalMood == null) "New releases" else "${selectedLocalMood!!.label} picks",
                            transitionSpec = {
                                (fadeIn(UtQuickTween) + slideInVertically { it / 3 }) togetherWith
                                    (fadeOut(tween(140)) + slideOutVertically { -it / 3 })
                            },
                            label = "explore_releases_heading",
                        ) { heading ->
                            Text(
                                text = heading,
                                style = TextStyle(
                                    color = tokens.text,
                                    fontFamily = LocalAlloFontFamily.current,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp,
                                    shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                                ),
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(
                                items = filteredTracks.take(12),
                                key = { "nr_${it.id}" },
                                contentType = { "new_release" },
                            ) { track ->
                                val active = uiState.currentTrack?.id == track.id
                                Column(
                                    modifier = Modifier
                                        .animateItem()
                                        .width(126.dp)
                                        .clickable { onPlayTrack(track, filteredTracks) }
                                        .testTag("new_release_${track.id}"),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    TrackArtwork(
                                        track = track,
                                        isPlaying = active && uiState.isPlaying,
                                        showEqBadge = true,
                                        iconSize = 28.dp,
                                        modifier = Modifier
                                            .size(126.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(
                                                if (active) 2.dp else 1.dp,
                                                if (active) accent else tokens.cardBorder,
                                                RoundedCornerShape(12.dp),
                                            ),
                                    )
                                    Text(
                                        text = track.title,
                                        color = if (active) accent else tokens.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = track.artist,
                                        color = tokens.textMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top charts ranked list (local fallback when country chart shelves aren't populated or alongside them)
            if (filteredTracks.isNotEmpty() && uiState.ytmExplore.chartShelves.isEmpty()) {
                item(key = "explore_top_charts_heading") {
                    Text(
                        text = "Top charts",
                        style = TextStyle(
                            color = tokens.text,
                            fontFamily = LocalAlloFontFamily.current,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                            shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                        ),
                    )
                }
                itemsIndexed(
                    items = filteredTracks.take(15),
                    key = { _, t -> "chart_${t.id}" },
                    contentType = { _, _ -> "chart_track" },
                ) { idx, track ->
                    TrackRowItem(
                        track = track,
                        isActive = uiState.currentTrack?.id == track.id,
                        isPlaying = uiState.isPlaying,
                        isLiked = track.id in likedSet,
                        isPinned = track.id in pinnedSet,
                        isDownloaded = track.id in downloadedTrackIds,
                        accent = accent,
                        rank = idx + 1,
                        subtitleExtra = track.genre,
                        userPlaylists = uiState.allPlaylists,
                        onClick = { onPlayTrack(track, filteredTracks) },
                        onToggleLike = { onToggleLike(track.id) },
                        onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                        onAddToPlaylistTrack = onAddToPlaylist,
                        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                        onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                        onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                        onGoToArtist = onGoToArtist?.let { cb -> { cb(track) } },
                        onStartRadio = onStartRadio?.let { cb -> { cb(track) } },
                        onDownload = onDownload?.let { cb -> { cb(track) } },
                        onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                        useOverflowMenu = true,
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            // Artists to discover
            if (uiState.subscribedArtists.isNotEmpty()) {
                item(key = "explore_artists") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Artists to discover",
                            style = TextStyle(
                                color = tokens.text,
                                fontFamily = LocalAlloFontFamily.current,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                            ),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(
                                items = uiState.subscribedArtists,
                                key = { it.id },
                                contentType = { "discover_artist" },
                            ) { artist ->
                                ArtistAvatarCard(
                                    artist = artist,
                                    onClick = { onOpenArtist(artist) },
                                )
                            }
                        }
                    }
                }
            }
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
                        .testTag("explore_country_sheet_list"),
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
                                .testTag("explore_country_${country.code.lowercase()}"),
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

@Composable
private fun ArtistAvatarCard(
    artist: ArtistSummary,
    onClick: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .width(86.dp)
            .clickable { onClick() }
            .testTag("discover_artist_${artist.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ArtworkCard(
            artworkUrl = artist.artworkUrl,
            accentHex = "#6366f1",
            accentSecondaryHex = "#ec4899",
            title = artist.name,
            iconSize = 26.dp,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .border(1.dp, tokens.cardBorder, CircleShape),
        )
        Text(
            text = artist.name,
            color = tokens.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
