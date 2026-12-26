package com.usic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.DialTileStyle
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicUiState
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    uiState: UsicUiState,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onShuffleMix: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onRetryLoad: () -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val listState = rememberLazyListState()
    val quickPickState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val isScrolledDown by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }
    LaunchedEffect(isScrolledDown) {
        onScrollDirectionChanged(isScrolledDown)
    }

    val speedDialTracks = remember(uiState.allTracks, uiState.store.speedDialIds) {
        val all = uiState.allTracks
        val pinned = uiState.store.speedDialIds.mapNotNull { id -> all.find { it.id == id } }
        val rest = all.filter { t -> pinned.none { it.id == t.id } }
        (pinned + rest).take(8)
    }
    val pinnedSet = remember(uiState.store.speedDialIds) { uiState.store.speedDialIds.toSet() }
    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }

    val tileCorner = when (uiState.store.settings.dialTileStyle) {
        DialTileStyle.EDGE -> 8.dp
        DialTileStyle.GLASS -> 16.dp
        DialTileStyle.NONE -> 0.dp
    }

    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Home",
                    color = tokens.textHeading,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp,
                    textAlign = TextAlign.End,
                )
            }
        }

        if (!uiState.loadError.isNullOrBlank()) {
            item {
                ApiWarningBanner(
                    message = uiState.loadError,
                    onRetry = onRetryLoad,
                )
            }
        }

        if (uiState.isLoadingMusic && uiState.allTracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = accent)
                }
            }
        }

        // Speed dial 3x3 grid (8 tracks + 1 Shuffle mix tile)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Speed dial",
                    color = tokens.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp,
                )

                val gridItems: List<Track?> = speedDialTracks.map { it as Track? } + listOf(null)
                val rows = gridItems.chunked(3)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { track ->
                                if (track != null) {
                                    val isCurrent = uiState.currentTrack?.id == track.id
                                    val isPinned = track.id in pinnedSet
                                    SpeedDialTile(
                                        track = track,
                                        isCurrent = isCurrent,
                                        isPlaying = isCurrent && uiState.isPlaying,
                                        isPinned = isPinned,
                                        accent = accent,
                                        cornerDp = tileCorner,
                                        isGlass = uiState.store.settings.dialTileStyle == DialTileStyle.GLASS,
                                        onClick = { onPlayTrack(track, uiState.allTracks) },
                                        onTogglePin = { onTogglePin(track.id) },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    ShuffleMixTile(
                                        accent = accent,
                                        cornerDp = tileCorner,
                                        onClick = onShuffleMix,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Your playlists horizontal shelf
        if (uiState.allPlaylists.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your playlists",
                        color = tokens.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(uiState.allPlaylists, key = { it.id }) { pl ->
                            PlaylistShelfCard(
                                playlist = pl,
                                onClick = { onOpenPlaylist(pl) },
                            )
                        }
                    }
                }
            }
        }

        // Quick picks 4-row horizontal snapping grid
        if (uiState.quickPickTracks.isNotEmpty()) {
            item {
                val pages = remember(uiState.quickPickTracks) {
                    uiState.quickPickTracks.chunked(4)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Quick picks",
                            color = tokens.text,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                        )
                        if (pages.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val target = (quickPickState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                                            quickPickState.animateScrollToItem(target)
                                        }
                                    },
                                    modifier = Modifier.testTag("quick_picks_prev"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                        contentDescription = "Scroll quick picks left",
                                        tint = tokens.textMuted,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val target = (quickPickState.firstVisibleItemIndex + 1).coerceAtMost(pages.lastIndex)
                                            quickPickState.animateScrollToItem(target)
                                        }
                                    },
                                    modifier = Modifier.testTag("quick_picks_next"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "Scroll quick picks right",
                                        tint = tokens.textMuted,
                                    )
                                }
                            }
                        }
                    }

                    LazyRow(
                        state = quickPickState,
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = quickPickState),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(pages, key = { idx, _ -> "qp_page_$idx" }) { _, columnTracks ->
                            Column(
                                modifier = Modifier.width(288.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                columnTracks.forEach { track ->
                                    val active = uiState.currentTrack?.id == track.id
                                    val liked = track.id in likedSet
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) accent.copy(alpha = 0.14f) else tokens.cardBg.copy(alpha = 0.45f))
                                            .border(
                                                1.dp,
                                                if (active) accent.copy(alpha = 0.35f) else Color.Transparent,
                                                RoundedCornerShape(12.dp),
                                            )
                                            .clickable { onPlayTrack(track, uiState.quickPickTracks) }
                                            .padding(start = 6.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        TrackArtwork(
                                            track = track,
                                            isPlaying = active && uiState.isPlaying,
                                            showEqBadge = true,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                color = if (active) accent else tokens.text,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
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
                                        IconButton(
                                            onClick = { onToggleLike(track.id) },
                                            modifier = Modifier.testTag("qp_like_${track.id}"),
                                        ) {
                                            Icon(
                                                imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                                contentDescription = stringResource(if (liked) R.string.cd_unlike else R.string.cd_like),
                                                tint = if (liked) accent else tokens.textMuted,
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
        }

        // Trending horizontal cover shelf
        if (uiState.trendingTracks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Trending",
                        color = tokens.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(uiState.trendingTracks, key = { _, t -> "tr_${t.id}" }) { idx, track ->
                            val active = uiState.currentTrack?.id == track.id
                            val liked = track.id in likedSet
                            TrendingCoverCard(
                                track = track,
                                rank = idx + 1,
                                isCurrent = active,
                                isPlaying = active && uiState.isPlaying,
                                isLiked = liked,
                                accent = accent,
                                onClick = { onPlayTrack(track, uiState.trendingTracks) },
                                onToggleLike = { onToggleLike(track.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialTile(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isPinned: Boolean,
    accent: Color,
    cornerDp: androidx.compose.ui.unit.Dp,
    isGlass: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerDp)
    val borderColor = when {
        isCurrent -> accent
        isGlass -> Color.White.copy(alpha = 0.2f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .border(if (isCurrent) 2.dp else 1.dp, borderColor, shape)
            .clickable { onClick() }
            .testTag("speed_dial_${track.id}"),
    ) {
        TrackArtwork(
            track = track,
            isPlaying = false,
            iconSize = 24.dp,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.16f),
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.82f),
                    ),
                ),
        )
        // Pin toggle touch target (48dp reserved via minimumInteractiveComponentSize)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .minimumInteractiveComponentSize()
                .size(28.dp)
                .clip(CircleShape)
                .clickable { onTogglePin() }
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
                    imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(if (isPinned) R.string.cd_unpin else R.string.cd_pin),
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .size(22.dp)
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
                .padding(horizontal = 6.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun ShuffleMixTile(
    accent: Color,
    cornerDp: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerDp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(accent, Color(0xFF4F46E5)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.2f), shape)
            .clickable { onClick() }
            .testTag("speed_dial_shuffle_mix"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Casino,
                contentDescription = "Shuffle mix",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = "Shuffle mix",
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
private fun PlaylistShelfCard(
    playlist: Playlist,
    onClick: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .width(124.dp)
            .clickable { onClick() }
            .testTag("playlist_card_${playlist.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ArtworkCard(
            artworkUrl = playlist.artworkUrl,
            accentHex = playlist.accent,
            accentSecondaryHex = playlist.accentSecondary,
            title = playlist.name,
            iconSize = 32.dp,
            modifier = Modifier
                .size(124.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, tokens.cardBorder, RoundedCornerShape(14.dp)),
        )
        Text(
            text = playlist.name,
            color = tokens.text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val countLabel = playlist.itemCount ?: playlist.tracks.size.takeIf { it > 0 } ?: playlist.trackIds.size
        Text(
            text = if (countLabel > 0) "$countLabel songs" else "Playlist",
            color = tokens.textMuted,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun TrendingCoverCard(
    track: Track,
    rank: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .width(136.dp)
            .clickable { onClick() }
            .testTag("trending_${track.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(136.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    if (isCurrent) 2.dp else 1.dp,
                    if (isCurrent) accent else tokens.cardBorder,
                    RoundedCornerShape(14.dp),
                ),
        ) {
            TrackArtwork(
                track = track,
                isPlaying = isPlaying,
                showEqBadge = true,
                iconSize = 30.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .minimumInteractiveComponentSize()
                    .size(30.dp)
                    .clickable { onToggleLike() }
                    .testTag("trending_like_${track.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(if (isLiked) R.string.cd_unlike else R.string.cd_like),
                        tint = if (isLiked) accent else Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Text(
            text = track.title,
            color = if (isCurrent) accent else tokens.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "#$rank · ${track.artist}",
            color = tokens.textMuted,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
