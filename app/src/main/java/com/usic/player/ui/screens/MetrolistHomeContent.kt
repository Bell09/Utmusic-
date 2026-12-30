package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmAlbumItem
import com.usic.player.data.ytm.YtmArtistItem
import com.usic.player.data.ytm.YtmHomeChip
import com.usic.player.data.ytm.YtmShelf
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.viewmodel.UsicUiState
import kotlinx.coroutines.launch

/**
 * Home-only Metrolist-style feed.
 *
 * The side navigation/rail and all routes stay owned by MainActivity. This composable only
 * renders the home content and binds it to the real InnerTube FEmusic_home shelves already
 * parsed by YouTubeMusicClient/InnerTubeParser.
 */
@Composable
internal fun MetrolistHomeContent(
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
    onSelectHomeChip: (YtmHomeChip?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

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

    val speedDialTracks = remember(uiState.allTracks, uiState.store.speedDialIds) {
        val all = uiState.allTracks
        val pinned = uiState.store.speedDialIds.mapNotNull { id -> all.find { it.id == id } }
        val rest = all.filter { track -> pinned.none { it.id == track.id } }
        (pinned + rest).take(8)
    }
    val speedDialCells: List<Track?> = remember(speedDialTracks) { speedDialTracks + null }
    val speedDialRows = remember(speedDialCells) { speedDialCells.chunked(3) }

    val shelves = uiState.ytmHome.shelves
    val quickShelf = remember(shelves) {
        shelves.firstOrNull { shelf ->
            shelf.title.contains("quick pick", ignoreCase = true) && shelf.tracks.isNotEmpty()
        }
    }
    val quickTracks = quickShelf?.tracks?.take(20)
        ?: uiState.quickPickTracks.takeIf { it.isNotEmpty() }
    val otherShelves = remember(shelves, quickShelf?.id) {
        shelves.filterNot { it.id == quickShelf?.id }
    }

    val featuredPlaylists = remember(uiState.guestPlaylists, uiState.allPlaylists) {
        if (uiState.guestPlaylists.size >= 4) uiState.guestPlaylists.take(2)
        else uiState.allPlaylists.take(2)
    }
    val communityPlaylists = remember(uiState.guestPlaylists, uiState.store.playlists, featuredPlaylists) {
        val featuredIds = featuredPlaylists.mapTo(mutableSetOf()) { it.id }
        val rest = if (uiState.guestPlaylists.size >= 4) uiState.guestPlaylists.drop(2) else emptyList()
        (rest + uiState.store.playlists)
            .distinctBy { it.id }
            .filterNot { it.id in featuredIds }
            .take(18)
    }

    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        if (!uiState.loadError.isNullOrBlank()) {
            item(key = "home_load_error") {
                HomePadded {
                    ApiWarningBanner(message = uiState.loadError, onRetry = onRetryLoad)
                }
            }
        }

        if (uiState.ytmHome.chips.isNotEmpty()) {
            item(key = "home_chip_cloud", contentType = "home_chips") {
                MetrolistChipRow(
                    chips = uiState.ytmHome.chips,
                    selected = uiState.selectedHomeChip,
                    onSelect = onSelectHomeChip,
                )
            }
        }

        if (speedDialRows.isNotEmpty()) {
            item(key = "home_speed_dial", contentType = "speed_dial") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeSectionTitle(title = "Speed dial", accent = accent)
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        speedDialRows.forEach { rowCells ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowCells.forEach { track ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (track == null) {
                                            SpeedDialShuffleTile(
                                                accent = accent,
                                                onClick = onShuffleMix,
                                            )
                                        } else {
                                            SpeedDialTrackTile(
                                                track = track,
                                                isCurrent = uiState.currentTrack?.id == track.id,
                                                isPlaying = uiState.isPlaying,
                                                isPinned = track.id in pinnedSet,
                                                accent = accent,
                                                onClick = { onPlayTrack(track, uiState.allTracks) },
                                                onTogglePin = { onTogglePin(track.id) },
                                            )
                                        }
                                    }
                                }
                                repeat(3 - rowCells.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (uiState.ytmHomeLoading && shelves.isEmpty()) {
            item(key = "home_loading") {
                HomePadded {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(color = accent)
                            Text(
                                text = "Loading YouTube Music home…",
                                color = tokens.textMuted,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }

        if (!uiState.ytmHome.error.isNullOrBlank() && shelves.isEmpty()) {
            item(key = "home_ytm_error") {
                HomePadded {
                    ApiWarningBanner(
                        message = uiState.ytmHome.error,
                        onRetry = onRetryYtmShelves,
                    )
                }
            }
        }

        if (!quickTracks.isNullOrEmpty()) {
            item(key = "home_quick_picks", contentType = "quick_picks") {
                QuickPicksShelf(
                    title = quickShelf?.title ?: "Quick picks",
                    tracks = quickTracks,
                    currentTrackId = uiState.currentTrack?.id,
                    isPlaying = uiState.isPlaying,
                    likedSet = likedSet,
                    accent = accent,
                    onPlayTrack = onPlayTrack,
                    onToggleLike = onToggleLike,
                )
            }
        }

        items(
            items = otherShelves,
            key = { shelf -> "metrolist_shelf_${shelf.id}" },
            contentType = { "metrolist_shelf" },
        ) { shelf ->
            MetrolistYtmShelf(
                shelf = shelf,
                currentTrackId = uiState.currentTrack?.id,
                isPlaying = uiState.isPlaying,
                likedSet = likedSet,
                accent = accent,
                onPlayTrack = onPlayTrack,
                onToggleLike = onToggleLike,
                onOpenPlaylist = onOpenPlaylist,
                onPlayPlaylist = onPlayPlaylist,
                onOpenYtmBrowse = onOpenYtmBrowse,
            )
        }

        // Offline/guest fallback only when the live InnerTube home has no shelves.
        if (shelves.isEmpty() && !uiState.ytmHomeLoading) {
            if (uiState.trendingTracks.isNotEmpty()) {
                item(key = "home_fallback_trending", contentType = "track_carousel") {
                    TrackCarouselShelf(
                        title = "Trending",
                        tracks = uiState.trendingTracks,
                        queue = uiState.trendingTracks,
                        currentTrackId = uiState.currentTrack?.id,
                        isPlaying = uiState.isPlaying,
                        likedSet = likedSet,
                        accent = accent,
                        onPlayTrack = onPlayTrack,
                        onToggleLike = onToggleLike,
                    )
                }
            }

            if (featuredPlaylists.isNotEmpty()) {
                item(key = "home_fallback_featured", contentType = "playlist_carousel") {
                    PlaylistCarouselShelf(
                        title = "Featured playlists for you",
                        playlists = featuredPlaylists,
                        accent = accent,
                        onOpenPlaylist = onOpenPlaylist,
                        onPlayPlaylist = onPlayPlaylist,
                        onViewAll = onViewAllPlaylists,
                    )
                }
            }

            if (communityPlaylists.isNotEmpty()) {
                item(key = "home_fallback_community", contentType = "playlist_carousel") {
                    PlaylistCarouselShelf(
                        title = "Community playlists",
                        playlists = communityPlaylists,
                        accent = accent,
                        onOpenPlaylist = onOpenPlaylist,
                        onPlayPlaylist = onPlayPlaylist,
                        onViewAll = onViewAllPlaylists,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomePadded(content: @Composable () -> Unit) {
    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        content()
    }
}

@Composable
private fun HomeSectionTitle(
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val tokens = LocalUsicTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = tokens.textMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = title,
                color = accent,
                fontFamily = LocalAlloFontFamily.current,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.35).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        action?.invoke()
    }
}

@Composable
private fun MetrolistChipRow(
    chips: List<YtmHomeChip>,
    selected: YtmHomeChip?,
    onSelect: (YtmHomeChip?) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeChip(
            title = "All",
            selected = selected == null,
            accent = tokens.accent,
            onClick = { onSelect(null) },
        )
        chips.forEach { chip ->
            HomeChip(
                title = chip.title,
                selected = selected?.id == chip.id,
                accent = tokens.accent,
                onClick = { onSelect(chip) },
            )
        }
    }
}

@Composable
private fun HomeChip(
    title: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(if (selected) accent else tokens.surfaceVariant.copy(alpha = 0.72f))
            .border(
                width = 1.dp,
                color = if (selected) accent else tokens.outline,
                shape = RoundedCornerShape(100.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 8.dp),
    ) {
        Text(
            text = title,
            color = if (selected) tokens.textOnAccent else tokens.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpeedDialTrackTile(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isPinned: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .tapScale(0.94f)
            .clip(shape)
            .border(if (isCurrent) 2.dp else 1.dp, if (isCurrent) accent else Color.White.copy(alpha = 0.10f), shape)
            .clickable(onClick = onClick)
            .testTag("speed_dial_${track.id}"),
    ) {
        TrackArtwork(
            track = track,
            isPlaying = false,
            iconSize = 26.dp,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.48f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.84f),
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onTogglePin)
                .testTag("dial_pin_${track.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isPinned) accent else Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Rounded.PushPin,
                    contentDescription = if (isPinned) "Unpin" else "Pin",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = isCurrent,
            enter = fadeIn() + scaleIn(initialScale = 0.65f),
            exit = fadeOut() + scaleOut(targetScale = 0.65f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(23.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        Text(
            text = track.title,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 8.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun SpeedDialShuffleTile(
    accent: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .tapScale(0.94f)
            .clip(shape)
            .background(Brush.linearGradient(listOf(accent, Color(0xFF6D28D9))))
            .border(1.dp, Color.White.copy(alpha = 0.20f), shape)
            .clickable(onClick = onClick)
            .testTag("speed_dial_shuffle_mix"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(8.dp),
        ) {
            Icon(Icons.Rounded.Casino, contentDescription = "Shuffle mix", tint = Color.White, modifier = Modifier.size(30.dp))
            Text(
                text = "Shuffle",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun QuickPicksShelf(
    title: String,
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
) {
    val pages = remember(tracks) { tracks.chunked(4) }
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = accent,
                fontFamily = LocalAlloFontFamily.current,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.35).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (pages.size > 1) {
                IconButton(onClick = {
                    scope.launch { rowState.animateScrollToItem((rowState.firstVisibleItemIndex - 1).coerceAtLeast(0)) }
                }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous quick picks")
                }
                IconButton(onClick = {
                    scope.launch { rowState.animateScrollToItem((rowState.firstVisibleItemIndex + 1).coerceAtMost(pages.lastIndex)) }
                }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next quick picks")
                }
            }
        }

        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(pages) { pageTracks ->
                Column(
                    modifier = Modifier.width(318.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    pageTracks.forEach { track ->
                        QuickPickRow(
                            track = track,
                            active = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            liked = track.id in likedSet,
                            accent = accent,
                            onClick = { onPlayTrack(track, tracks) },
                            onToggleLike = { onToggleLike(track.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPickRow(
    track: Track,
    active: Boolean,
    isPlaying: Boolean,
    liked: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tapScale(0.98f)
            .clip(RoundedCornerShape(15.dp))
            .background(if (active) accent.copy(alpha = 0.13f) else tokens.surfaceVariant.copy(alpha = 0.42f))
            .border(1.dp, if (active) accent.copy(alpha = 0.30f) else Color.Transparent, RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        TrackArtwork(
            track = track,
            isPlaying = active && isPlaying,
            showEqBadge = true,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (active) accent else tokens.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                color = tokens.textMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (liked) "Unlike" else "Like",
                tint = if (liked) accent else tokens.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun MetrolistYtmShelf(
    shelf: YtmShelf,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HomeSectionTitle(title = shelf.title, subtitle = shelf.subtitle, accent = accent)

        if (shelf.tracks.isNotEmpty()) {
            TrackCarousel(
                tracks = shelf.tracks,
                queue = shelf.tracks,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                likedSet = likedSet,
                accent = accent,
                onPlayTrack = onPlayTrack,
                onToggleLike = onToggleLike,
            )
        }

        if (shelf.albums.isNotEmpty()) {
            AlbumCarousel(albums = shelf.albums, accent = accent, onOpenYtmBrowse = onOpenYtmBrowse)
        }

        if (shelf.playlists.isNotEmpty()) {
            PlaylistCarousel(
                playlists = shelf.playlists,
                accent = accent,
                onOpenPlaylist = onOpenPlaylist,
                onPlayPlaylist = onPlayPlaylist,
            )
        }

        if (shelf.artists.isNotEmpty()) {
            ArtistCarousel(artists = shelf.artists, accent = accent, onOpenYtmBrowse = onOpenYtmBrowse)
        }
    }
}

@Composable
private fun TrackCarouselShelf(
    title: String,
    tracks: List<Track>,
    queue: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HomeSectionTitle(title = title, accent = accent)
        TrackCarousel(
            tracks = tracks,
            queue = queue,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            likedSet = likedSet,
            accent = accent,
            onPlayTrack = onPlayTrack,
            onToggleLike = onToggleLike,
        )
    }
}

@Composable
private fun TrackCarousel(
    tracks: List<Track>,
    queue: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(tracks, key = { "track_card_${it.id}" }) { track ->
            HomeTrackCard(
                track = track,
                active = track.id == currentTrackId,
                isPlaying = isPlaying,
                liked = track.id in likedSet,
                accent = accent,
                onClick = { onPlayTrack(track, queue) },
                onToggleLike = { onToggleLike(track.id) },
            )
        }
    }
}

@Composable
private fun HomeTrackCard(
    track: Track,
    active: Boolean,
    isPlaying: Boolean,
    liked: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .width(124.dp)
            .tapScale(0.96f)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            TrackArtwork(
                track = track,
                isPlaying = active && isPlaying,
                showEqBadge = true,
                iconSize = 26.dp,
                modifier = Modifier
                    .size(124.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            IconButton(
                onClick = onToggleLike,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.34f)),
            ) {
                Icon(
                    imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (liked) "Unlike" else "Like",
                    tint = if (liked) accent else Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            text = track.title,
            color = if (active) accent else tokens.text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            color = tokens.textMuted,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AlbumCarousel(
    albums: List<YtmAlbumItem>,
    accent: Color,
    onOpenYtmBrowse: (String) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(albums, key = { "album_card_${it.browseId}" }) { album ->
            Column(
                modifier = Modifier
                    .width(124.dp)
                    .tapScale(0.96f)
                    .clickable { onOpenYtmBrowse(album.browseId) },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ArtworkCard(
                    artworkUrl = album.artworkUrl,
                    accentHex = "#7C3AED",
                    accentSecondaryHex = "#EC4899",
                    title = album.title,
                    iconSize = 26.dp,
                    modifier = Modifier
                        .size(124.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Text(album.title, color = tokens.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val subtitle = listOf(album.artist, album.year).filter { it.isNotBlank() }.joinToString(" · ")
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = tokens.textMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PlaylistCarouselShelf(
    title: String,
    playlists: List<Playlist>,
    accent: Color,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onViewAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HomeSectionTitle(
            title = title,
            accent = accent,
            action = {
                IconButton(onClick = onViewAll) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "View all")
                }
            },
        )
        PlaylistCarousel(
            playlists = playlists,
            accent = accent,
            onOpenPlaylist = onOpenPlaylist,
            onPlayPlaylist = onPlayPlaylist,
        )
    }
}

@Composable
private fun PlaylistCarousel(
    playlists: List<Playlist>,
    accent: Color,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(playlists, key = { "playlist_card_${it.id}" }) { playlist ->
            Column(
                modifier = Modifier
                    .width(132.dp)
                    .tapScale(0.96f)
                    .clickable { onOpenPlaylist(playlist) },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box {
                    ArtworkCard(
                        artworkUrl = playlist.artworkUrl,
                        accentHex = playlist.accent,
                        accentSecondaryHex = playlist.accentSecondary,
                        title = playlist.name,
                        iconSize = 28.dp,
                        modifier = Modifier
                            .size(132.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable { onPlayPlaylist(playlist) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play playlist", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Text(playlist.name, color = tokens.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val subtitle = playlist.description.ifBlank {
                    playlist.itemCount?.let { "$it songs" } ?: "YouTube Music playlist"
                }
                Text(subtitle, color = tokens.textMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ArtistCarousel(
    artists: List<YtmArtistItem>,
    accent: Color,
    onOpenYtmBrowse: (String) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(artists, key = { "artist_card_${it.browseId}" }) { artist ->
            Column(
                modifier = Modifier
                    .width(108.dp)
                    .tapScale(0.94f)
                    .clickable { onOpenYtmBrowse(artist.browseId) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                ArtworkCard(
                    artworkUrl = artist.artworkUrl,
                    accentHex = "#EC4899",
                    accentSecondaryHex = "#7C3AED",
                    title = artist.name,
                    iconSize = 28.dp,
                    modifier = Modifier
                        .size(108.dp)
                        .clip(CircleShape),
                )
                Text(artist.name, color = tokens.text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                if (artist.subtitle.isNotBlank()) {
                    Text(artist.subtitle, color = tokens.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
