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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.model.DialTileStyle
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.components.YtmShelfSection
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.viewmodel.UsicUiState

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
) {
    val tokens = LocalUsicTokens.current
    val listState = rememberLazyListState()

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

    val tileCorner = when (uiState.store.settings.dialTileStyle) {
        DialTileStyle.EDGE -> 8.dp
        DialTileStyle.GLASS -> 16.dp
        DialTileStyle.NONE -> 0.dp
    }
    val isGlass = uiState.store.settings.dialTileStyle == DialTileStyle.GLASS

    val quickPickSource = remember(uiState.quickPickTracks, uiState.allTracks) {
        (uiState.quickPickTracks.ifEmpty { uiState.allTracks }).take(5)
    }
    val trackById = remember(uiState.allTracks) { uiState.allTracks.associateBy { it.id } }

    val featuredPlaylist = remember(uiState.guestPlaylists, uiState.allPlaylists) {
        uiState.guestPlaylists.firstOrNull() ?: uiState.allPlaylists.firstOrNull()
    }
    val communityPlaylists = remember(uiState.guestPlaylists, uiState.store.playlists, featuredPlaylist?.id) {
        (uiState.guestPlaylists + uiState.store.playlists)
            .distinctBy { it.id }
            .filterNot { it.id == featuredPlaylist?.id }
            .take(16)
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
        item(key = "home_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp),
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
                )
            }
        }

        if (!uiState.loadError.isNullOrBlank()) {
            item(key = "home_load_error") {
                ApiWarningBanner(message = uiState.loadError, onRetry = onRetryLoad)
            }
        }

        if (speedDialTracks.isNotEmpty()) {
            item(key = "home_speed_dial") {
                val rows = remember(speedDialTracks) {
                    (speedDialTracks.map { it as Track? } + listOf(null)).chunked(3)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Speed dial",
                        style = TextStyle(
                            color = tokens.text,
                            fontFamily = LocalAlloFontFamily.current,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                            shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                        ),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { track ->
                                    if (track != null) {
                                        val isCurrent = uiState.currentTrack?.id == track.id
                                        SpeedDialTile(
                                            track = track,
                                            isCurrent = isCurrent,
                                            isPlaying = isCurrent && uiState.isPlaying,
                                            isPinned = track.id in pinnedSet,
                                            accent = accent,
                                            cornerDp = tileCorner,
                                            isGlass = isGlass,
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
        }

        if (quickPickSource.isNotEmpty()) {
            item(key = "home_quick_picks") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick picks",
                        style = TextStyle(
                            color = tokens.text,
                            fontFamily = LocalAlloFontFamily.current,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                            shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                        ),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        quickPickSource.forEach { track ->
                            TrackRowItem(
                                track = track,
                                isActive = uiState.currentTrack?.id == track.id,
                                isPlaying = uiState.isPlaying,
                                isLiked = track.id in likedSet,
                                isPinned = track.id in pinnedSet,
                                accent = accent,
                                showPinAction = true,
                                onClick = { onPlayTrack(track, quickPickSource) },
                                onToggleLike = { onToggleLike(track.id) },
                                onTogglePin = { onTogglePin(track.id) },
                            )
                        }
                    }
                }
            }
        }

        if (uiState.ytmHomeLoading && uiState.ytmHome.shelves.isEmpty()) {
            item(key = "home_ytm_loading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Loading YouTube Music home…",
                        color = tokens.textMuted,
                        fontSize = 13.sp,
                    )
                }
            }
        } else if (!uiState.ytmHome.error.isNullOrBlank() && uiState.ytmHome.shelves.isEmpty()) {
            item(key = "home_ytm_error") {
                ApiWarningBanner(
                    message = uiState.ytmHome.error,
                    onRetry = onRetryYtmShelves,
                )
            }
        }

        if (uiState.ytmHome.shelves.isNotEmpty()) {
            items(
                items = uiState.ytmHome.shelves,
                key = { "h_ytm_${it.id}" },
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
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (featuredPlaylist != null) {
            item(key = "home_featured_playlist") {
                val previewTracks = remember(featuredPlaylist, trackById, uiState.allTracks) {
                    val fromPl = if (featuredPlaylist.tracks.isNotEmpty()) {
                        featuredPlaylist.tracks
                    } else {
                        featuredPlaylist.trackIds.mapNotNull { trackById[it] }
                    }
                    (fromPl.ifEmpty { uiState.allTracks }).take(3)
                }
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onViewAllPlaylists() }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Featured playlists for you",
                            style = TextStyle(
                                color = tokens.text,
                                fontFamily = LocalAlloFontFamily.current,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.22f),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "View all playlists",
                            tint = tokens.text,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    TransparentPlaylistCard(
                        playlist = featuredPlaylist,
                        previewTracks = previewTracks,
                        currentTrackId = uiState.currentTrack?.id,
                        isPlaying = uiState.isPlaying,
                        accent = accent,
                        fallbackAccentHex = uiState.effectiveAccentHex,
                        onOpen = { onOpenPlaylist(featuredPlaylist) },
                        onPlayPlaylist = { onPlayPlaylist(featuredPlaylist) },
                        onPlayTrack = { t -> onPlayTrack(t, previewTracks) },
                    )
                }
            }
        }

        if (uiState.ytmHome.shelves.isEmpty() && uiState.trendingTracks.isNotEmpty()) {
            item(key = "home_trending_fallback") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Trending",
                        style = TextStyle(
                            color = tokens.text,
                            fontFamily = LocalAlloFontFamily.current,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                            shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                        ),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(
                            items = uiState.trendingTracks.take(12),
                            key = { "home_tr_${it.id}" },
                        ) { track ->
                            val active = uiState.currentTrack?.id == track.id
                            val liked = track.id in likedSet
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .tapScale(pressedScale = 0.95f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onPlayTrack(track, uiState.trendingTracks) }
                                    .padding(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box {
                                    TrackArtwork(
                                        track = track,
                                        isPlaying = active && uiState.isPlaying,
                                        showEqBadge = true,
                                        iconSize = 26.dp,
                                        modifier = Modifier
                                            .size(126.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                    )
                                    IconButton(
                                        onClick = { onToggleLike(track.id) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(2.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = if (liked) "Unlike" else "Like",
                                            tint = if (liked) accent else Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = track.title,
                                    color = if (active) accent else tokens.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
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
                    }
                }
            }
        }

        if (uiState.ytmHome.shelves.isEmpty() && communityPlaylists.isNotEmpty()) {
            item(key = "home_community_playlists") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onViewAllPlaylists() }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Community playlists",
                            style = TextStyle(
                                color = tokens.text,
                                fontFamily = LocalAlloFontFamily.current,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                            ),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "View all playlists",
                            tint = tokens.text,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(communityPlaylists, key = { "home_pl_${it.id}" }) { pl ->
                            Column(
                                modifier = Modifier
                                    .width(136.dp)
                                    .tapScale(pressedScale = 0.95f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenPlaylist(pl) }
                                    .padding(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                ArtworkCard(
                                    artworkUrl = pl.artworkUrl,
                                    accentHex = pl.accent,
                                    accentSecondaryHex = pl.accentSecondary,
                                    title = pl.name,
                                    iconSize = 28.dp,
                                    modifier = Modifier
                                        .size(136.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                Text(
                                    text = pl.name,
                                    color = tokens.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = pl.description.ifBlank {
                                        pl.itemCount?.let { "$it songs" } ?: "Playlist"
                                    },
                                    color = tokens.textMuted,
                                    fontSize = 11.5.sp,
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

@Composable
private fun SpeedDialTile(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isPinned: Boolean,
    accent: Color,
    cornerDp: Dp,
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
    val pinBg = if (isPinned) accent else Color.Black.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .tapScale(pressedScale = 0.94f)
            .clip(shape)
            .border(if (isCurrent) 2.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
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
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .minimumInteractiveComponentSize()
                .padding(4.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(pinBg)
                .clickable(onClick = onTogglePin)
                .testTag("dial_pin_${track.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                contentDescription = if (isPinned) "Unpin" else "Pin",
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
        }
        AnimatedVisibility(
            visible = isCurrent,
            enter = fadeIn() + scaleIn(initialScale = 0.65f),
            exit = fadeOut() + scaleOut(targetScale = 0.65f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp),
        ) {
            Box(
                modifier = Modifier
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
    cornerDp: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerDp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .tapScale(pressedScale = 0.94f)
            .clip(shape)
            .background(Brush.linearGradient(listOf(accent, Color(0xFF4F46E5))))
            .border(1.dp, Color.White.copy(alpha = 0.2f), shape)
            .clickable(onClick = onClick)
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
private fun TransparentPlaylistCard(
    playlist: Playlist,
    previewTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    accent: Color,
    fallbackAccentHex: String,
    onOpen: () -> Unit,
    onPlayPlaylist: () -> Unit,
    onPlayTrack: (Track) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            ArtworkCard(
                artworkUrl = playlist.artworkUrl ?: previewTracks.firstOrNull()?.artworkUrl,
                accentHex = playlist.accent.ifBlank { fallbackAccentHex },
                accentSecondaryHex = playlist.accentSecondary,
                title = playlist.name,
                iconSize = 42.dp,
                modifier = Modifier
                    .size(148.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = playlist.name,
                    style = TextStyle(
                        color = tokens.text,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                        shadow = headingGlowShadow(tokens.accentSoft, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.22f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val count = playlist.itemCount ?: previewTracks.size
                Text(
                    text = "Utmusic · $count ${if (count == 1) "song" else "songs"}",
                    color = tokens.textMuted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                )
            }

            IconButton(
                onClick = onPlayPlaylist,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tokens.text.copy(alpha = 0.14f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${playlist.name}",
                    tint = tokens.text,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        if (previewTracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                previewTracks.forEach { track ->
                    val active = currentTrackId == track.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPlayTrack(track) }
                            .padding(vertical = 3.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TrackArtwork(
                            track = track,
                            isPlaying = active && isPlaying,
                            showEqBadge = true,
                            iconSize = 18.dp,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = track.title,
                                color = if (active) accent else tokens.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (track.album.isNotBlank() && track.album != "Single") {
                                    "${track.artist} · ${track.album}"
                                } else {
                                    track.artist
                                },
                                color = tokens.textMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                            tint = tokens.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
