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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmSearchFilter
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.viewmodel.UsicUiState

private val DEFAULT_SUGGESTIONS = listOf(
    "Daft Punk",
    "The Weeknd",
    "Lo-Fi Beats",
    "Synthwave",
    "Tame Impala",
)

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
) {
    val tokens = LocalUsicTokens.current
    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
    val matchingPlaylists = remember(uiState.allPlaylists, uiState.searchQuery) {
        val q = uiState.searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else uiState.allPlaylists.filter {
            it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
        }
    }
    val hasHistory = uiState.store.searchHistory.isNotEmpty()
    val suggestions = remember(uiState.store.searchHistory) {
        if (hasHistory) uiState.store.searchHistory else DEFAULT_SUGGESTIONS
    }
    val ytmResults = uiState.searchYtmResults
    val hasResults = !ytmResults.isEmpty() ||
        uiState.searchLocalResults.isNotEmpty() ||
        matchingPlaylists.isNotEmpty()
    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp

    val inputInteractionSource = remember { MutableInteractionSource() }
    val isInputFocused by inputInteractionSource.collectIsFocusedAsState()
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
                        keyboardActions = KeyboardActions(onSearch = { onRunSearch(uiState.searchQuery) }),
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
                            onClick = { onRunSearch(uiState.searchQuery) },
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

        // Minimal transparent suggestions / recent searches list
        if (uiState.searchQuery.isBlank() || (!hasResults && !uiState.searchLoading)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AnimatedContent(
                            targetState = if (hasHistory) "Recent searches" else "Suggestions",
                            transitionSpec = {
                                (fadeIn(tween(180, easing = UtEasing)) + slideInVertically { it / 3 }) togetherWith
                                    (fadeOut(tween(120)) + slideOutVertically { -it / 3 })
                            },
                            label = "search_suggestions_header",
                        ) { labelText ->
                            Text(
                                text = labelText,
                                color = tokens.textMuted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp,
                            )
                        }
                        if (hasHistory) {
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("clear_search_history_button"),
                            ) {
                                Text("Clear", color = accent, fontSize = 12.5.sp)
                            }
                        }
                    }

                    suggestions.forEachIndexed { idx, term ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onRunSearch(term) }
                                .padding(horizontal = 4.dp)
                                .testTag("suggestion_${term.lowercase().replace(' ', '_')}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                            Icon(
                                imageVector = Icons.Rounded.NorthWest,
                                contentDescription = "Search $term",
                                tint = tokens.textMuted.copy(alpha = 0.48f),
                                modifier = Modifier.size(16.dp),
                            )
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = accent)
                }
            }
        }

        if (!uiState.searchError.isNullOrBlank()) {
            item {
                ApiWarningBanner(
                    message = uiState.searchError,
                    onRetry = { onRunSearch(uiState.searchQuery) },
                )
            }
        }

        // YouTube Music Songs
        if (ytmResults.songs.isNotEmpty()) {
            item {
                Text(
                    text = "YouTube Music",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            items(
                items = ytmResults.songs.take(12),
                key = { "ytms_${it.id}" },
                contentType = { "ytm_song" },
            ) { track ->
                TrackRowItem(
                    track = track,
                    isActive = uiState.currentTrack?.id == track.id,
                    isPlaying = uiState.isPlaying,
                    isLiked = track.id in likedSet,
                    accent = accent,
                    subtitleExtra = "YouTube Music",
                    onClick = { onPlayTrack(track, ytmResults.songs) },
                    onToggleLike = { onToggleLike(track.id) },
                    modifier = Modifier.animateItem(),
                )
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
                                modifier = Modifier.size(124.dp).clip(RoundedCornerShape(12.dp)),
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
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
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
                            .clip(RoundedCornerShape(10.dp)),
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
