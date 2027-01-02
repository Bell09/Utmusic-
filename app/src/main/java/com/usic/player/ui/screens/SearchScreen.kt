package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmSearchFilter
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.DownloadedBadge
import com.usic.player.ui.components.EqBarsAlignment
import com.usic.player.ui.components.PlayingEqBars
import com.usic.player.ui.components.SearchLoadingSkeleton
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.TrackOverflowMenuButton
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.viewmodel.UsicUiState

@Composable
fun SearchScreen(
    uiState: UsicUiState,
    accent: Color,
    onQueryChange: (String) -> Unit,
    onRunSearch: (String) -> Unit,
    onSelectYtmFilter: (YtmSearchFilter) -> Unit,
    onClearHistory: () -> Unit,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
    modifier: Modifier = Modifier,
    downloadedTrackIds: Set<String> = emptySet(),
    onTogglePin: ((String) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
) {
    val tokens = LocalUsicTokens.current
    val focusManager = LocalFocusManager.current
    val submitSearch: (String) -> Unit = { term ->
        focusManager.clearFocus()
        onRunSearch(term)
    }
    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
    val pinnedSet = remember(uiState.store.speedDialIds) { uiState.store.speedDialIds.toSet() }
    val matchingPlaylists = remember(uiState.allPlaylists, uiState.searchQuery) {
        val q = uiState.searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else uiState.allPlaylists.filter {
            it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
        }
    }
    val hasHistory = uiState.store.searchHistory.isNotEmpty()
    val suggestions = uiState.store.searchHistory
    val ytmResults = uiState.searchYtmResults
    val hasResults = !ytmResults.isEmpty() ||
        uiState.searchLocalResults.isNotEmpty() ||
        matchingPlaylists.isNotEmpty()
    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp

    val inputInteractionSource = remember { MutableInteractionSource() }
    val isInputFocused by inputInteractionSource.collectIsFocusedAsState()
    val showLiveSuggestions = uiState.searchQuery.isNotBlank() &&
        uiState.searchSuggestions.isNotEmpty() &&
        (isInputFocused || !hasResults)
    val searchBorderColor by animateColorAsState(
        targetValue = if (isInputFocused) accent.copy(alpha = 0.6f) else tokens.text.copy(alpha = 0.16f),
        animationSpec = UtColorTween,
        label = "search_border",
    )
    val searchBgColor by animateColorAsState(
        targetValue = if (isInputFocused) tokens.text.copy(alpha = 0.08f) else tokens.text.copy(alpha = 0.04f),
        animationSpec = UtColorTween,
        label = "search_bg",
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("search_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = "Search",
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

        // Minimal transparent glass search pill
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(searchBgColor)
                    .border(1.dp, searchBorderColor, RoundedCornerShape(26.dp))
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = if (isInputFocused) accent else tokens.textMuted,
                    modifier = Modifier.size(20.dp),
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (uiState.searchQuery.isEmpty()) {
                        Text(
                            text = "Search music",
                            color = tokens.textMuted.copy(alpha = 0.78f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = uiState.searchQuery,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        interactionSource = inputInteractionSource,
                        cursorBrush = SolidColor(accent),
                        textStyle = LocalTextStyle.current.copy(
                            color = tokens.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitSearch(uiState.searchQuery) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input"),
                    )
                }

                AnimatedVisibility(
                    visible = uiState.searchQuery.isNotEmpty(),
                    enter = fadeIn() + scaleIn(initialScale = 0.75f),
                    exit = fadeOut() + scaleOut(targetScale = 0.75f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.testTag("search_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = tokens.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { submitSearch(uiState.searchQuery) },
                            modifier = Modifier.testTag("search_submit_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f))
                                    .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Search",
                                    tint = accent,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Minimal underline filter tabs (transparent, no boxy pills)
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(
                    items = YtmSearchFilter.entries,
                    key = { it.name },
                    contentType = { "ytm_filter" },
                ) { filter ->
                    val selected = uiState.searchYtmFilter == filter
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) tokens.text else tokens.textMuted,
                        animationSpec = UtColorTween,
                        label = "ytm_filter_color_${filter.name}",
                    )
                    val barColor by animateColorAsState(
                        targetValue = if (selected) accent else Color.Transparent,
                        animationSpec = UtColorTween,
                        label = "ytm_filter_bar_${filter.name}",
                    )
                    val barWidth by animateDpAsState(
                        targetValue = if (selected) 24.dp else 0.dp,
                        animationSpec = tween(220, easing = UtEasing),
                        label = "ytm_filter_w_${filter.name}",
                    )
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelectYtmFilter(filter) }
                            .padding(vertical = 8.dp, horizontal = 2.dp)
                            .testTag("ytm_filter_${filter.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = filter.label,
                            color = labelColor,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .width(barWidth)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(barColor),
                        )
                    }
                }
            }
        }

        // Quick recent search chips when query is empty
        if (uiState.searchQuery.isBlank() && hasHistory) {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(
                        items = uiState.store.searchHistory.take(8),
                        key = { "rc_${it}" },
                    ) { recent ->
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tokens.text.copy(alpha = if (tokens.isLight) 0.06f else 0.08f))
                                .border(0.75.dp, tokens.text.copy(alpha = 0.14f), CircleShape)
                                .clickable { submitSearch(recent) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("recent_chip_${recent.lowercase().replace(' ', '_')}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = accent.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = recent,
                                color = tokens.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Live auto-suggestions from YouTube Music while typing
        if (showLiveSuggestions) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (tokens.isLight) Color.White.copy(alpha = 0.22f)
                            else Color.Black.copy(alpha = 0.18f),
                        )
                        .border(
                            width = 1.dp,
                            color = tokens.text.copy(alpha = if (tokens.isLight) 0.10f else 0.12f),
                            shape = RoundedCornerShape(18.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("search_auto_suggestions"),
                ) {
                    val needle = uiState.searchQuery.trim()
                    uiState.searchSuggestions.forEachIndexed { idx, term ->
                        val annotated = remember(term, needle, tokens.text, tokens.textMuted) {
                            buildAnnotatedString {
                                val matchStart = if (needle.isNotEmpty()) {
                                    term.indexOf(needle, ignoreCase = true)
                                } else -1
                                if (matchStart >= 0) {
                                    val matchEnd = (matchStart + needle.length).coerceAtMost(term.length)
                                    if (matchStart > 0) {
                                        withStyle(SpanStyle(color = tokens.textMuted, fontWeight = FontWeight.Normal)) {
                                            append(term.substring(0, matchStart))
                                        }
                                    }
                                    withStyle(SpanStyle(color = tokens.text, fontWeight = FontWeight.Bold)) {
                                        append(term.substring(matchStart, matchEnd))
                                    }
                                    if (matchEnd < term.length) {
                                        withStyle(SpanStyle(color = tokens.textMuted, fontWeight = FontWeight.Normal)) {
                                            append(term.substring(matchEnd))
                                        }
                                    }
                                } else {
                                    withStyle(SpanStyle(color = tokens.text, fontWeight = FontWeight.Medium)) {
                                        append(term)
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { submitSearch(term) }
                                .padding(start = 4.dp)
                                .testTag("live_suggestion_${idx}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = accent.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = annotated,
                                fontSize = 14.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { onQueryChange(term) },
                                modifier = Modifier.testTag("fill_suggestion_${idx}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NorthWest,
                                    contentDescription = "Use suggestion $term",
                                    tint = tokens.textMuted.copy(alpha = 0.65f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (idx < uiState.searchSuggestions.lastIndex) {
                            HorizontalDivider(
                                color = tokens.text.copy(alpha = 0.08f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 34.dp),
                            )
                        }
                    }
                }
            }
        }

        // Recent searches list (only shown when user has real search history — no sample suggestions)
        if (hasHistory && (uiState.searchQuery.isBlank() || (!hasResults && !uiState.searchLoading && !showLiveSuggestions))) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Recent searches",
                            color = tokens.textMuted,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp,
                        )
                        TextButton(
                            onClick = onClearHistory,
                            modifier = Modifier.testTag("clear_search_history_button"),
                        ) {
                            Text("Clear", color = accent, fontSize = 12.5.sp)
                        }
                    }

                    suggestions.forEachIndexed { idx, term ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { submitSearch(term) }
                                .padding(start = 4.dp)
                                .testTag("suggestion_${term.lowercase().replace(' ', '_')}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = if (hasHistory) Icons.Rounded.History else Icons.Rounded.Search,
                                contentDescription = null,
                                tint = tokens.textMuted.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = term,
                                color = tokens.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { onQueryChange(term) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NorthWest,
                                    contentDescription = "Search $term",
                                    tint = tokens.textMuted.copy(alpha = 0.48f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (idx < suggestions.lastIndex) {
                            HorizontalDivider(
                                color = tokens.text.copy(alpha = 0.08f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 36.dp),
                            )
                        }
                    }
                }
            }
        }

        if (uiState.searchLoading) {
            item {
                SearchLoadingSkeleton(accent = accent)
            }
        }

        if (!uiState.searchError.isNullOrBlank()) {
            item {
                ApiWarningBanner(
                    message = uiState.searchError,
                    onRetry = { submitSearch(uiState.searchQuery) },
                )
            }
        }

        // Transparent featured Top results card + remaining YouTube Music Songs
        if (ytmResults.songs.isNotEmpty()) {
            val topSong = if (uiState.searchYtmFilter != YtmSearchFilter.SONGS) ytmResults.songs.firstOrNull() else null
            val listSongs = if (topSong != null && ytmResults.songs.size > 1) ytmResults.songs.drop(1) else if (topSong != null) emptyList() else ytmResults.songs

            if (topSong != null) {
                item(key = "ytm_top_result_${topSong.id}") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Top results",
                            color = tokens.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        SearchTopResultCard(
                            track = topSong,
                            isActive = uiState.currentTrack?.id == topSong.id,
                            isPlaying = uiState.isPlaying,
                            isLiked = topSong.id in likedSet,
                            isPinned = topSong.id in pinnedSet,
                            isDownloaded = topSong.id in downloadedTrackIds,
                            accent = accent,
                            userPlaylists = uiState.allPlaylists,
                            onPlay = { onPlayTrack(topSong, ytmResults.songs) },
                            onToggleSave = { onToggleLike(topSong.id) },
                            onPlayNext = onPlayNext?.let { cb -> { cb(topSong) } },
                            onAddToQueue = onAddToQueue?.let { cb -> { cb(topSong) } },
                            onTogglePin = onTogglePin?.let { cb -> { cb(topSong.id) } },
                            onAddToPlaylist = onAddToPlaylist,
                            onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                            onGoToArtist = onGoToArtist?.let { cb -> { cb(topSong) } },
                            onStartRadio = onStartRadio?.let { cb -> { cb(topSong) } },
                            onDownload = onDownload?.let { cb -> { cb(topSong) } },
                            onRemoveDownload = onRemoveDownload?.let { cb -> { cb(topSong.id) } },
                        )
                    }
                }
            }

            if (listSongs.isNotEmpty()) {
                item {
                    Text(
                        text = "YouTube Music",
                        color = tokens.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                items(
                    items = listSongs.take(if (uiState.searchYtmFilter == YtmSearchFilter.SONGS) 30 else 12),
                    key = { "ytms_${it.id}" },
                    contentType = { "ytm_song" },
                ) { track ->
                    SearchSongRow(
                        track = track,
                        isActive = uiState.currentTrack?.id == track.id,
                        isPlaying = uiState.isPlaying,
                        isLiked = track.id in likedSet,
                        isPinned = track.id in pinnedSet,
                        isDownloaded = track.id in downloadedTrackIds,
                        accent = accent,
                        userPlaylists = uiState.allPlaylists,
                        onPlay = { onPlayTrack(track, ytmResults.songs) },
                        onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                        onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                        onToggleLike = { onToggleLike(track.id) },
                        onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                        onAddToPlaylist = onAddToPlaylist,
                        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                        onGoToArtist = onGoToArtist?.let { cb -> { cb(track) } },
                        onStartRadio = onStartRadio?.let { cb -> { cb(track) } },
                        onDownload = onDownload?.let { cb -> { cb(track) } },
                        onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

        // YouTube Music Videos
        if (ytmResults.videos.isNotEmpty()) {
            item {
                Text(
                    text = "Videos",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            if (uiState.searchYtmFilter == YtmSearchFilter.VIDEOS) {
                items(
                    items = ytmResults.videos,
                    key = { "ytmv_full_${it.id}" },
                    contentType = { "ytm_video_full" },
                ) { track ->
                    SearchVideoCard(
                        track = track,
                        isActive = uiState.currentTrack?.id == track.id,
                        isPlaying = uiState.isPlaying,
                        isLiked = track.id in likedSet,
                        isPinned = track.id in pinnedSet,
                        isDownloaded = track.id in downloadedTrackIds,
                        accent = accent,
                        userPlaylists = uiState.allPlaylists,
                        onClick = { onPlayTrack(track, ytmResults.videos) },
                        onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                        onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                        onToggleLike = { onToggleLike(track.id) },
                        onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                        onAddToPlaylist = onAddToPlaylist,
                        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                        onGoToArtist = onGoToArtist?.let { cb -> { cb(track) } },
                        onStartRadio = onStartRadio?.let { cb -> { cb(track) } },
                        onDownload = onDownload?.let { cb -> { cb(track) } },
                        onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                    )
                }
            } else {
                item {
                    val videoRowState = rememberLazyListState()
                    LazyRow(
                        state = videoRowState,
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = videoRowState),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(
                            items = ytmResults.videos.take(12),
                            key = { "ytmv_${it.id}" },
                            contentType = { "ytm_video_card" },
                        ) { track ->
                            SearchVideoCard(
                                track = track,
                                isActive = uiState.currentTrack?.id == track.id,
                                isPlaying = uiState.isPlaying,
                                isLiked = track.id in likedSet,
                                isPinned = track.id in pinnedSet,
                                isDownloaded = track.id in downloadedTrackIds,
                                accent = accent,
                                userPlaylists = uiState.allPlaylists,
                                onClick = { onPlayTrack(track, ytmResults.videos) },
                                onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                                onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                                onToggleLike = { onToggleLike(track.id) },
                                onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                                onAddToPlaylist = onAddToPlaylist,
                                onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                onGoToArtist = onGoToArtist?.let { cb -> { cb(track) } },
                                onStartRadio = onStartRadio?.let { cb -> { cb(track) } },
                                onDownload = onDownload?.let { cb -> { cb(track) } },
                                onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                                compact = true,
                                modifier = Modifier
                                    .width(264.dp)
                                    .animateItem(),
                            )
                        }
                    }
                }
            }
        }

        // YouTube Music Artists
        if (ytmResults.artists.isNotEmpty()) {
            item {
                Text(
                    text = "Artists",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(
                        items = ytmResults.artists,
                        key = { "ytma_${it.browseId}" },
                        contentType = { "ytm_artist" },
                    ) { artist ->
                        Column(
                            modifier = Modifier
                                .animateItem()
                                .width(104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenYtmBrowse(artist.browseId) }
                                .padding(4.dp)
                                .testTag("ytm_artist_${artist.browseId}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ArtworkCard(
                                artworkUrl = artist.artworkUrl,
                                accentHex = "#fa2d48",
                                accentSecondaryHex = "#6366f1",
                                title = artist.name,
                                modifier = Modifier.size(88.dp).clip(CircleShape),
                            )
                            Text(
                                text = artist.name,
                                color = tokens.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // YouTube Music Albums
        if (ytmResults.albums.isNotEmpty()) {
            item {
                Text(
                    text = "Albums",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(
                        items = ytmResults.albums,
                        key = { "ytmal_${it.browseId}" },
                        contentType = { "ytm_album" },
                    ) { album ->
                        Column(
                            modifier = Modifier
                                .animateItem()
                                .width(132.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenYtmBrowse(album.browseId) }
                                .padding(4.dp)
                                .testTag("ytm_album_${album.browseId}"),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ArtworkCard(
                                artworkUrl = album.artworkUrl,
                                accentHex = "#38bdf8",
                                accentSecondaryHex = "#4f46e5",
                                title = album.title,
                                modifier = Modifier.size(124.dp).clip(RoundedCornerShape(tokens.thumbnailCornerDp)),
                            )
                            Text(
                                text = album.title,
                                color = tokens.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (album.artist.isNotBlank()) {
                                Text(
                                    text = album.artist,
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

        // YouTube Music Playlists (transparent rows)
        if (ytmResults.playlists.isNotEmpty()) {
            item {
                Text(
                    text = "YouTube Music Playlists",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            items(
                items = ytmResults.playlists,
                key = { "ytmpl_${it.id}" },
                contentType = { "ytm_playlist" },
            ) { pl ->
                Row(
                    modifier = Modifier
                        .animateItem()
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Transparent)
                        .clickable { onOpenPlaylist(pl) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ArtworkCard(
                        artworkUrl = pl.artworkUrl,
                        accentHex = pl.accent,
                        accentSecondaryHex = pl.accentSecondary,
                        title = pl.name,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(tokens.smallThumbnailCornerDp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pl.name,
                            color = tokens.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = pl.description,
                            color = tokens.textMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (uiState.searchLocalResults.isNotEmpty()) {
            item {
                Text(
                    text = "On this device",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            items(
                items = uiState.searchLocalResults,
                key = { "loc_${it.id}" },
                contentType = { "local_track" },
            ) { track ->
                TrackRowItem(
                    track = track,
                    isActive = uiState.currentTrack?.id == track.id,
                    isPlaying = uiState.isPlaying,
                    isLiked = track.id in likedSet,
                    accent = accent,
                    subtitleExtra = "Local",
                    onClick = { onPlayTrack(track, uiState.searchLocalResults) },
                    onToggleLike = { onToggleLike(track.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (matchingPlaylists.isNotEmpty()) {
            item {
                Text(
                    text = "Your Playlists",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            items(
                items = matchingPlaylists,
                key = { "spl_${it.id}" },
                contentType = { "saved_playlist" },
            ) { pl ->
                Row(
                    modifier = Modifier
                        .animateItem()
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Transparent)
                        .clickable { onOpenPlaylist(pl) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ArtworkCard(
                        artworkUrl = pl.artworkUrl,
                        accentHex = pl.accent,
                        accentSecondaryHex = pl.accentSecondary,
                        title = pl.name,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(tokens.smallThumbnailCornerDp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pl.name,
                            color = tokens.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = pl.description.ifBlank { "Playlist" },
                            color = tokens.textMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSongRow(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isPinned: Boolean,
    isDownloaded: Boolean,
    accent: Color,
    userPlaylists: List<Playlist>,
    onPlay: () -> Unit,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onToggleLike: () -> Unit,
    onTogglePin: (() -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onGoToArtist: (() -> Unit)?,
    onStartRadio: (() -> Unit)?,
    onDownload: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val rowBg by animateColorAsState(
        targetValue = if (isActive) accent.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = UtColorTween,
        label = "search_song_bg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (isActive) accent else tokens.text,
        animationSpec = UtColorTween,
        label = "search_song_title",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .clickable(onClick = onPlay)
            .padding(start = 6.dp, end = 0.dp, top = 6.dp, bottom = 6.dp)
            .testTag("search_song_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TrackArtwork(
            track = track,
            isPlaying = isActive && isPlaying,
            showEqBadge = true,
            iconSize = 20.dp,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(tokens.smallThumbnailCornerDp)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                color = titleColor,
                fontSize = 14.5.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            com.usic.player.ui.components.TrackMetaLine(
                artist = track.artist,
                year = track.year,
                extra = if (isDownloaded) "Offline" else "YouTube Music",
                isExplicit = track.isExplicit,
                isDownloaded = isDownloaded,
                accent = accent,
                fontSize = 12.sp,
            )
        }
        TrackOverflowMenuButton(
            track = track,
            isLiked = isLiked,
            isPinned = isPinned,
            isDownloaded = isDownloaded,
            accent = accent,
            userPlaylists = userPlaylists,
            onPlayNow = onPlay,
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
            testTag = "search_song_menu_${track.id}",
        )
    }
}

@Composable
private fun SearchVideoCard(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isPinned: Boolean,
    isDownloaded: Boolean,
    accent: Color,
    userPlaylists: List<Playlist>,
    onClick: () -> Unit,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onToggleLike: () -> Unit,
    onTogglePin: (() -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onGoToArtist: (() -> Unit)?,
    onStartRadio: (() -> Unit)?,
    onDownload: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val tokens = LocalUsicTokens.current
    val durationText = remember(track.durationMs) {
        val totalSec = (track.durationMs / 1000L).coerceAtLeast(0L)
        if (totalSec <= 0L) ""
        else "%d:%02d".format(totalSec / 60L, totalSec % 60L)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp)
            .testTag("ytm_video_${track.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(tokens.thumbnailCornerDp))
                .border(
                    width = 0.75.dp,
                    color = if (isActive) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(tokens.thumbnailCornerDp),
                ),
        ) {
            TrackArtwork(
                track = track,
                isPlaying = false,
                showEqBadge = false,
                iconSize = 34.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.62f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.52f),
                            ),
                        ),
                    ),
            )
            // Subtle video badge
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = if (durationText.isNotEmpty()) durationText else "Video",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (isActive) {
                PlayingEqBars(
                    isPlaying = isPlaying,
                    alignment = EqBarsAlignment.BOTTOM,
                    barWidth = 3.5.dp,
                    barGap = 4.dp,
                    maxHeight = 18.dp,
                    minHeightFraction = 0.30f,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 10.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = track.title,
                    color = if (isActive) accent else tokens.text,
                    fontSize = if (compact) 14.sp else 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                com.usic.player.ui.components.TrackMetaLine(
                    artist = track.artist,
                    year = track.year,
                    isExplicit = track.isExplicit,
                    isDownloaded = isDownloaded,
                    accent = accent,
                    fontSize = 12.5.sp,
                )
            }
            TrackOverflowMenuButton(
                track = track,
                isLiked = isLiked,
                isPinned = isPinned,
                isDownloaded = isDownloaded,
                accent = accent,
                userPlaylists = userPlaylists,
                onPlayNow = onClick,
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
                testTag = "video_menu_${track.id}",
            )
        }
    }
}

@Composable
private fun SearchTopResultCard(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isPinned: Boolean,
    isDownloaded: Boolean,
    accent: Color,
    userPlaylists: List<Playlist>,
    onPlay: () -> Unit,
    onToggleSave: () -> Unit,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onTogglePin: (() -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onGoToArtist: (() -> Unit)?,
    onStartRadio: (() -> Unit)?,
    onDownload: (() -> Unit)?,
    onRemoveDownload: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val durationText = remember(track.durationMs) {
        val totalSec = (track.durationMs / 1000L).coerceAtLeast(0L)
        if (totalSec <= 0L) "" else "%d:%02d".format(totalSec / 60L, totalSec % 60L)
    }
    val metaText = remember(track.artist, durationText) {
        listOfNotNull("Song", track.artist.takeIf { it.isNotBlank() }, durationText.takeIf { it.isNotEmpty() })
            .joinToString(" • ")
    }
    val cardBorder = if (isActive) accent.copy(alpha = 0.50f) else tokens.text.copy(alpha = if (tokens.isLight) 0.14f else 0.18f)
    val saveBg = if (isLiked) accent.copy(alpha = 0.20f) else {
        if (tokens.isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.08f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .tapScale(pressedScale = 0.985f)
            .clip(RoundedCornerShape(22.dp))
            .background(Color.Transparent)
            .border(1.dp, cardBorder, RoundedCornerShape(22.dp))
            .clickable(onClick = onPlay)
            .padding(16.dp)
            .testTag("search_top_result_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TrackArtwork(
                track = track,
                isPlaying = isActive && isPlaying,
                showEqBadge = true,
                iconSize = 26.dp,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(tokens.thumbnailCornerDp)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = track.title,
                    color = if (isActive) accent else tokens.text,
                    fontFamily = LocalAlloFontFamily.current,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaText,
                    color = tokens.textMuted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TrackOverflowMenuButton(
                track = track,
                isLiked = isLiked,
                isPinned = isPinned,
                isDownloaded = isDownloaded,
                accent = accent,
                userPlaylists = userPlaylists,
                onPlayNow = onPlay,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onToggleLike = onToggleSave,
                onTogglePin = onTogglePin,
                onAddToPlaylist = onAddToPlaylist,
                onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                onGoToArtist = onGoToArtist,
                onStartRadio = onStartRadio,
                onDownload = onDownload,
                onRemoveDownload = onRemoveDownload,
                testTag = "search_top_result_menu",
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .tapScale(pressedScale = 0.96f)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (tokens.isLight) 0.20f else 0.26f))
                    .border(1.dp, accent.copy(alpha = 0.65f), CircleShape)
                    .clickable(onClick = onPlay)
                    .testTag("search_top_result_play"),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = tokens.text,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Play",
                    color = tokens.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .tapScale(pressedScale = 0.96f)
                    .clip(CircleShape)
                    .background(saveBg)
                    .border(
                        width = 1.dp,
                        color = if (isLiked) accent.copy(alpha = 0.60f) else tokens.text.copy(alpha = 0.18f),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onToggleSave)
                    .testTag("search_top_result_save"),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.PlaylistAddCheck else Icons.Rounded.PlaylistAdd,
                    contentDescription = null,
                    tint = if (isLiked) accent else tokens.text,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (isLiked) "Saved" else "Save",
                    color = if (isLiked) accent else tokens.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
