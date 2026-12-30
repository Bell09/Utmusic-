package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import com.usic.player.ui.components.UtBounceSpring
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.components.UtQuickTween
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.components.YtmShelfSection
import com.usic.player.ui.theme.LocalAlloFontFamily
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
    val quickPickState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            onScrollDirectionChanged(true)
        } else {
            kotlinx.coroutines.delay(220L)
            onScrollDirectionChanged(false)
        }
    }

    val speedDialTracks = remember(uiState.allTracks, uiState.store.speedDialIds) {
        val all = uiState.allTracks
        val pinned = uiState.store.speedDialIds.mapNotNull { id -> all.find { it.id == id } }
        val rest = all.filter { t -> pinned.none { it.id == t.id } }
        (pinned + rest).take(8)
    }
    val speedDialRows = remember(speedDialTracks) {
        (speedDialTracks.map { it as Track? } + listOf(null)).chunked(3)
    }
    val pinnedSet = remember(uiState.store.speedDialIds) { uiState.store.speedDialIds.toSet() }
    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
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
    }

    val targetTileCorner = when (uiState.store.settings.dialTileStyle) {
        DialTileStyle.EDGE -> 8.dp
        DialTileStyle.GLASS -> 16.dp
        DialTileStyle.NONE -> 0.dp
    }
    val tileCorner by animateDpAsState(
        targetValue = targetTileCorner,
        animationSpec = tween(260, easing = UtEasing),
        label = "dial_corner",
    )

    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(30.dp),
    ) {
        item {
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

        item {
            AnimatedVisibility(
                visible = !uiState.loadError.isNullOrBlank(),
                enter = expandVertically(tween(240, easing = UtEasing)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200, easing = UtEasing)) + fadeOut(tween(160)),
            ) {
                uiState.loadError?.let { msg ->
                    ApiWarningBanner(
                        message = msg,
                        onRetry = onRetryLoad,
                    )
                }
            }
        }

        // Speed dial 3x3 grid always pinned at the top of Home
        item(key = "home_speed_dial", contentType = "speed_dial") {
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
                    speedDialRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { track ->
                                val isCurrent = uiState.currentTrack?.id == track?.id
                                val isPinned = track != null && track.id in pinnedSet
                                if (track != null) {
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

        // Real YouTube Music Home shelves (from live FEmusic_home)
        if (uiState.ytmHomeLoading && uiState.ytmHome.shelves.isEmpty()) {
            item {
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
                        text = "Loading YouTube Music shelves…",
                        color = tokens.textMuted,
                        fontSize = 13.sp,
                    )
                }
            }
        } else if (!uiState.ytmHome.error.isNullOrBlank() && uiState.ytmHome.shelves.isEmpty()) {
            item {
                ApiWarningBanner(
                    message = uiState.ytmHome.error,
                    onRetry = onRetryYtmShelves,
                )
            }
        } else if (uiState.ytmHome.shelves.isNotEmpty()) {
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

        val hasYtmQuickPicks = uiState.ytmHome.shelves.any { it.title.contains("quick pick", true) && it.tracks.isNotEmpty() }
        // Existing Quick picks 4-row horizontal snapping grid (kept when YTM Quick picks shelf isn't present)
        if (!hasYtmQuickPicks && uiState.quickPickTracks.isNotEmpty()) {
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
                            style = TextStyle(
                                color = tokens.text,
                                fontFamily = LocalAlloFontFamily.current,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                            ),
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
                        itemsIndexed(
                            items = pages,
                            key = { idx, _ -> "qp_page_$idx" },
                            contentType = { _, _ -> "qp_page" },
                        ) { _, columnTracks ->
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
                                            .tapScale(pressedScale = 0.97f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) accent.copy(alpha = 0.12f) else Color.Transparent)
                                            .border(
                                                1.dp,
                                                if (active) accent.copy(alpha = 0.28f) else Color.Transparent,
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

        // Featured playlists for you (kept separate from Community playlists below)
        if (featuredPlaylists.isNotEmpty()) {
            item(key = "home_featured_playlists", contentType = "playlist_showcase") {
                FeaturedPlaylistShowcaseShelf(
                    title = "Featured playlists for you",
                    playlists = featuredPlaylists,
                    allTracks = uiState.allTracks,
                    currentTrackId = uiState.currentTrack?.id,
                    isPlaying = uiState.isPlaying,
                    likedSet = likedSet,
                    accent = accent,
                    onOpenPlaylist = onOpenPlaylist,
                    onPlayPlaylist = onPlayPlaylist,
                    onPlayTrack = onPlayTrack,
                    onToggleLike = onToggleLike,
                    onViewAll = onViewAllPlaylists,
                    testTagPrefix = "featured_pl",
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        // Trending horizontal cover shelf
        if (uiState.trendingTracks.isNotEmpty()) {
            item(key = "home_trending", contentType = "trending_shelf") {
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
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            items = uiState.trendingTracks,
                            key = { _, t -> "tr_${t.id}" },
                            contentType = { _, _ -> "trending_card" },
                        ) { idx, track ->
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

        // Community playlists (placed after Speed dial and Trending with clear separation)
        if (communityPlaylists.isNotEmpty()) {
            item(key = "home_community_playlists", contentType = "playlist_showcase") {
                FeaturedPlaylistShowcaseShelf(
                    title = "Community playlists",
                    playlists = communityPlaylists,
                    allTracks = uiState.allTracks,
                    currentTrackId = uiState.currentTrack?.id,
                    isPlaying = uiState.isPlaying,
                    likedSet = likedSet,
                    accent = accent,
                    onOpenPlaylist = onOpenPlaylist,
                    onPlayPlaylist = onPlayPlaylist,
                    onPlayTrack = onPlayTrack,
                    onToggleLike = onToggleLike,
                    onViewAll = onViewAllPlaylists,
                    testTagPrefix = "community_pl",
                    modifier = Modifier.padding(top = 6.dp),
                )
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
    val targetBorderColor = when {
        isCurrent -> accent
        isGlass -> Color.White.copy(alpha = 0.2f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = UtColorTween,
        label = "dial_border",
    )
    val pinBg by animateColorAsState(
        targetValue = if (isPinned) accent else Color.Black.copy(alpha = 0.55f),
        animationSpec = UtColorTween,
        label = "dial_pin_bg",
    )
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .tapScale(pressedScale = 0.92f)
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
                .tapScale(pressedScale = 0.82f)
                .clip(CircleShape)
                .clickable { onTogglePin() }
                .testTag("dial_pin_${track.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(pinBg),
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
        androidx.compose.animation.AnimatedVisibility(
            visible = isCurrent,
            enter = fadeIn(UtQuickTween) + scaleIn(initialScale = 0.6f, animationSpec = UtBounceSpring),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.6f),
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
    cornerDp: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerDp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .tapScale(pressedScale = 0.92f)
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
private fun FeaturedPlaylistShowcaseShelf(
    title: String,
    playlists: List<Playlist>,
    allTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    accent: Color,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onViewAll: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val rowState = rememberLazyListState()
    val trackById = remember(allTracks) { allTracks.associateBy { it.id } }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onViewAll() }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = TextStyle(
                    color = tokens.text,
                    fontFamily = LocalAlloFontFamily.current,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp,
                    shadow = headingGlowShadow(tokens.accentSoft, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.22f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onViewAll,
                modifier = Modifier.testTag("${testTagPrefix}_view_all"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "See all $title",
                    tint = tokens.text,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(
                items = playlists,
                key = { "${testTagPrefix}_${it.id}" },
                contentType = { "featured_playlist_card" },
            ) { pl ->
                val resolvedTracks = remember(pl.tracks, pl.trackIds, trackById) {
                    if (pl.tracks.isNotEmpty()) pl.tracks
                    else pl.trackIds.mapNotNull { id -> trackById[id] }
                }
                TransparentPlaylistCard(
                    playlist = pl,
                    previewTracks = resolvedTracks,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    likedSet = likedSet,
                    accent = accent,
                    onOpen = { onOpenPlaylist(pl) },
                    onPlayAll = { onPlayPlaylist(pl) },
                    onPlayTrack = { t -> onPlayTrack(t, resolvedTracks.ifEmpty { null }) },
                    onToggleLike = onToggleLike,
                )
            }
        }
    }
}

@Composable
private fun TransparentPlaylistCard(
    playlist: Playlist,
    previewTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    accent: Color,
    onOpen: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onToggleLike: (String) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    val countLabel = playlist.itemCount ?: previewTracks.size.takeIf { it > 0 } ?: playlist.trackIds.size
    val sourceLabel = if (playlist.source.equals("local", ignoreCase = true) && !playlist.id.startsWith("guest-")) {
        "Your Playlist"
    } else {
        "Utmusic"
    }
    val hasActiveTrack = previewTracks.any { it.id == currentTrackId }

    Column(
        modifier = Modifier
            .width(288.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Transparent)
            .clickable { onOpen() }
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .testTag("playlist_card_${playlist.id}"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Centered square rounded artwork
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            ArtworkCard(
                artworkUrl = playlist.artworkUrl ?: previewTracks.firstOrNull()?.artworkUrl,
                accentHex = playlist.accent,
                accentSecondaryHex = playlist.accentSecondary,
                title = playlist.name,
                iconSize = 42.dp,
                modifier = Modifier
                    .size(148.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
        }

        // Playlist title + subtitle + circular play button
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
                Text(
                    text = if (countLabel > 0) "$sourceLabel · $countLabel songs" else sourceLabel,
                    color = tokens.textMuted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onPlayAll,
                modifier = Modifier.testTag("play_featured_pl_${playlist.id}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasActiveTrack && isPlaying) accent
                            else tokens.text.copy(alpha = 0.14f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (hasActiveTrack && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${playlist.name}",
                        tint = if (hasActiveTrack && isPlaying) tokens.textOnAccent else tokens.text,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }

        // 3 compact preview tracks
        if (previewTracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                previewTracks.take(3).forEach { track ->
                    val active = track.id == currentTrackId
                    val liked = track.id in likedSet
                    var menuOpen by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPlayTrack(track) }
                            .padding(vertical = 3.dp),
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
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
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
                        Box {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.testTag("pl_preview_more_${playlist.id}_${track.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Track options",
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Play now") },
                                    onClick = {
                                        menuOpen = false
                                        onPlayTrack(track)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (liked) "Remove from liked" else "Add to liked") },
                                    onClick = {
                                        menuOpen = false
                                        onToggleLike(track.id)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Open playlist") },
                                    onClick = {
                                        menuOpen = false
                                        onOpen()
                                    },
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
