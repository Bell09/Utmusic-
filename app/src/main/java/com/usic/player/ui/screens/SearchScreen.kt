package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmSearchFilter
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.viewmodel.UsicUiState

private val DEFAULT_SUGGESTIONS = listOf(
    "Daft Punk",
    "The Weeknd",
    "Lo-Fi Beats",
    "Synthwave",
    "Tame Impala",
)

@OptIn(ExperimentalLayoutApi::class)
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
    val suggestions = remember(uiState.store.searchHistory) {
        if (uiState.store.searchHistory.isNotEmpty()) uiState.store.searchHistory else DEFAULT_SUGGESTIONS
    }
    val ytmResults = uiState.searchYtmResults
    val hasResults = !ytmResults.isEmpty() ||
        uiState.searchAudiusResults.isNotEmpty() ||
        uiState.searchItunesResults.isNotEmpty() ||
        matchingPlaylists.isNotEmpty()
    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("search_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = "Search",
                    color = tokens.textHeading,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp,
                )
            }
        }

        // Tonal search bar + button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search songs, artists, albums") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = tokens.textMuted) },
                    trailingIcon = {
                        AnimatedVisibility(
                            visible = uiState.searchQuery.isNotEmpty(),
                            enter = fadeIn() + scaleIn(initialScale = 0.75f),
                            exit = fadeOut() + scaleOut(targetScale = 0.75f),
                        ) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.testTag("search_clear_button"),
                            ) {
                                Icon(Icons.Rounded.Close, "Clear search", tint = tokens.textMuted)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onRunSearch(uiState.searchQuery) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = tokens.outline,
                        focusedContainerColor = tokens.cardBg,
                        unfocusedContainerColor = tokens.cardBg,
                        focusedTextColor = tokens.text,
                        unfocusedTextColor = tokens.text,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_input"),
                )
                Button(
                    onClick = { onRunSearch(uiState.searchQuery) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.textOnAccent),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("search_submit_button"),
                ) {
                    Text("Go", fontWeight = FontWeight.Bold)
                }
            }
        }

        // YouTube Music filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(YtmSearchFilter.entries) { filter ->
                    val selected = uiState.searchYtmFilter == filter
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) accent else tokens.cardBg)
                            .border(1.dp, if (selected) accent else tokens.cardBorder, RoundedCornerShape(18.dp))
                            .clickable { onSelectYtmFilter(filter) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("ytm_filter_${filter.name.lowercase()}"),
                    ) {
                        Text(
                            text = filter.label,
                            color = if (selected) tokens.textOnAccent else tokens.text,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        // Suggestions / Recent chips
        if (uiState.searchQuery.isBlank() || (!hasResults && !uiState.searchLoading)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (uiState.store.searchHistory.isNotEmpty()) "Recent searches" else "Suggestions",
                            color = tokens.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (uiState.store.searchHistory.isNotEmpty()) {
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("clear_search_history_button"),
                            ) {
                                Text("Clear", color = accent, fontSize = 12.5.sp)
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        suggestions.forEach { term ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(tokens.cardBg)
                                    .border(1.dp, tokens.cardBorder, RoundedCornerShape(20.dp))
                                    .clickable { onRunSearch(term) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("suggestion_${term.lowercase().replace(' ', '_')}"),
                            ) {
                                Text(
                                    text = term,
                                    color = tokens.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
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
            items(ytmResults.songs.take(12), key = { "ytms_${it.id}" }) { track ->
                TrackRowItem(
                    track = track,
                    isActive = uiState.currentTrack?.id == track.id,
                    isPlaying = uiState.isPlaying,
                    isLiked = track.id in likedSet,
                    accent = accent,
                    subtitleExtra = "YouTube Music",
                    onClick = { onPlayTrack(track, ytmResults.songs) },
                    onToggleLike = { onToggleLike(track.id) },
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
                    items(ytmResults.artists, key = { "ytma_${it.browseId}" }) { artist ->
                        Column(
                            modifier = Modifier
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
                    items(ytmResults.albums, key = { "ytmal_${it.browseId}" }) { album ->
                        Column(
                            modifier = Modifier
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
                            )
                            if (album.artist.isNotBlank()) {
                                Text(
                                    text = album.artist,
                                    color = tokens.textMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // YouTube Music Playlists
        if (ytmResults.playlists.isNotEmpty()) {
            item {
                Text(
                    text = "YouTube Music Playlists",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            items(ytmResults.playlists, key = { "ytmpl_${it.id}" }) { pl ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.cardBg)
                        .border(1.dp, tokens.cardBorder, RoundedCornerShape(12.dp))
                        .clickable { onOpenPlaylist(pl) }
                        .padding(8.dp),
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
                        Text(pl.name, color = tokens.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(pl.description, color = tokens.textMuted, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }

        if (uiState.searchAudiusResults.isNotEmpty()) {
            item {
                Text(
                    text = "Full-Length MP3 Streams",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            items(uiState.searchAudiusResults, key = { "aud_${it.id}" }) { track ->
                TrackRowItem(
                    track = track,
                    isActive = uiState.currentTrack?.id == track.id,
                    isPlaying = uiState.isPlaying,
                    isLiked = track.id in likedSet,
                    accent = accent,
                    subtitleExtra = "Full stream",
                    onClick = { onPlayTrack(track, uiState.searchAudiusResults) },
                    onToggleLike = { onToggleLike(track.id) },
                )
            }
        }

        if (uiState.searchItunesResults.isNotEmpty()) {
            item {
                Text(
                    text = "Catalog Previews (30s)",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            items(uiState.searchItunesResults, key = { "itn_${it.id}" }) { track ->
                TrackRowItem(
                    track = track,
                    isActive = uiState.currentTrack?.id == track.id,
                    isPlaying = uiState.isPlaying,
                    isLiked = track.id in likedSet,
                    accent = accent,
                    subtitleExtra = "30s preview",
                    onClick = { onPlayTrack(track, uiState.searchItunesResults) },
                    onToggleLike = { onToggleLike(track.id) },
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
            items(matchingPlaylists, key = { "spl_${it.id}" }) { pl ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.cardBg)
                        .border(1.dp, tokens.cardBorder, RoundedCornerShape(12.dp))
                        .clickable { onOpenPlaylist(pl) }
                        .padding(8.dp),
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
                        Text(pl.name, color = tokens.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = pl.description.ifBlank { "Playlist" },
                            color = tokens.textMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
