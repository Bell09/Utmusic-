package com.usic.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmAlbumItem
import com.usic.player.data.ytm.YtmShelf
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import kotlinx.coroutines.launch

private sealed interface ShelfReleaseCard {
    val key: String

    data class AlbumCard(val album: YtmAlbumItem) : ShelfReleaseCard {
        override val key: String = "al_${album.browseId}"
    }

    data class PlaylistCard(val playlist: Playlist) : ShelfReleaseCard {
        override val key: String = "pl_${playlist.id}"
    }
}

/**
 * Renders a YouTube Music InnerTube shelf matching the Home screen design language:
 * - Bold glowing section header with optional strapline and inline '>' pager arrow
 * - Quick picks-style 4-row snapping track columns with translucent 3-dot overflow menu
 * - Full-bleed 158dp square album/playlist carousels and 104dp circular artist carousels
 */
@Composable
fun YtmShelfSection(
    shelf: YtmShelf,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
    modifier: Modifier = Modifier,
    pinnedSet: Set<String> = emptySet(),
    downloadedSet: Set<String> = emptySet(),
    userPlaylists: List<Playlist> = emptyList(),
    onTogglePin: ((String) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    horizontalPadding: Dp = 0.dp,
) {
    val tokens = LocalUsicTokens.current
    val scope = rememberCoroutineScope()
    val isForgottenShelf = remember(shelf.title) {
        shelf.title.contains("forgotten", ignoreCase = true)
    }
    val releaseCards = remember(shelf.albums, shelf.playlists) {
        shelf.albums.map { ShelfReleaseCard.AlbumCard(it) } +
            shelf.playlists.map { ShelfReleaseCard.PlaylistCard(it) }
    }
    val isSingleRowForgottenTracks = isForgottenShelf && shelf.tracks.isNotEmpty() && releaseCards.isNotEmpty()
    val trackRowsPerPage = if (isForgottenShelf) 2 else 4
    val trackPages = remember(shelf.tracks, trackRowsPerPage) { shelf.tracks.chunked(trackRowsPerPage) }
    val trackRowState = rememberLazyListState()
    val trackPageCount = if (isSingleRowForgottenTracks) shelf.tracks.size else trackPages.size
    val hasMultiPageTracks = trackPageCount > 1
    val endPad = if (horizontalPadding > 0.dp) horizontalPadding + 12.dp else 8.dp
    val cardBorder = if (tokens.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.10f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ytm_shelf_${shelf.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header matching HomeSectionTitle + optional strapline + inline '>' arrow for multi-page tracks
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = horizontalPadding, end = if (hasMultiPageTracks) (horizontalPadding - 8.dp).coerceAtLeast(0.dp) else horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!shelf.subtitle.isNullOrBlank()) {
                    Text(
                        text = shelf.subtitle,
                        color = tokens.textMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.25.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = shelf.title,
                    style = TextStyle(
                        color = tokens.text,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.35).sp,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.22f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (hasMultiPageTracks) {
                IconButton(
                    onClick = {
                        scope.launch {
                            val next = (trackRowState.firstVisibleItemIndex + 1) % trackPageCount.coerceAtLeast(1)
                            trackRowState.animateScrollToItem(next)
                        }
                    },
                    modifier = Modifier.testTag("ytm_shelf_next_${shelf.id}"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "More ${shelf.title}",
                        tint = tokens.text,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        // Tracks: either 1-row horizontal strip (Forgotten favorites when paired with releases),
        // 2-row horizontal pager (Forgotten favorites tracks-only), or 4-row horizontal pager
        if (shelf.tracks.isNotEmpty()) {
            if (isSingleRowForgottenTracks) {
                LazyRow(
                    state = trackRowState,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = trackRowState),
                    contentPadding = PaddingValues(start = horizontalPadding, end = endPad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = shelf.tracks,
                        key = { "${shelf.id}_tr_${it.id}" },
                        contentType = { "ytm_track_single_row" },
                    ) { track ->
                        Box(modifier = Modifier.width(276.dp)) {
                            YtmShelfSongRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isLiked = track.id in likedSet,
                                isPinned = track.id in pinnedSet,
                                isDownloaded = track.id in downloadedSet,
                                accent = accent,
                                userPlaylists = userPlaylists,
                                onPlay = { onPlayTrack(track, shelf.tracks) },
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
                            )
                        }
                    }
                }
            } else if (isForgottenShelf || shelf.tracks.size >= 4) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columnWidth = if (hasMultiPageTracks) {
                        (maxWidth - 40.dp).coerceIn(260.dp, 326.dp)
                    } else {
                        (maxWidth - horizontalPadding * 2).coerceAtLeast(240.dp)
                    }

                    LazyRow(
                        state = trackRowState,
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = trackRowState),
                        contentPadding = PaddingValues(start = horizontalPadding, end = endPad),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            items = trackPages,
                            key = { idx, _ -> "${shelf.id}_pg_$idx" },
                            contentType = { _, _ -> "ytm_track_page" },
                        ) { _, columnTracks ->
                            Column(
                                modifier = Modifier.width(columnWidth),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                columnTracks.forEach { track ->
                                    YtmShelfSongRow(
                                        track = track,
                                        isActive = track.id == currentTrackId,
                                        isPlaying = isPlaying,
                                        isLiked = track.id in likedSet,
                                        isPinned = track.id in pinnedSet,
                                        isDownloaded = track.id in downloadedSet,
                                        accent = accent,
                                        userPlaylists = userPlaylists,
                                        onPlay = { onPlayTrack(track, shelf.tracks) },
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
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = horizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    shelf.tracks.forEach { track ->
                        YtmShelfSongRow(
                            track = track,
                            isActive = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isLiked = track.id in likedSet,
                            isPinned = track.id in pinnedSet,
                            isDownloaded = track.id in downloadedSet,
                            accent = accent,
                            userPlaylists = userPlaylists,
                            onPlay = { onPlayTrack(track, shelf.tracks) },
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
                        )
                    }
                }
            }
        }

        // Combined Albums + Playlists row (1 row sideways for New releases / Similar to / mixed shelves,
        // or 2 rows sideways for release-only Forgotten favorites)
        if (releaseCards.isNotEmpty()) {
            if (isForgottenShelf && shelf.tracks.isEmpty()) {
                val releaseColumns = remember(releaseCards) { releaseCards.chunked(2) }
                LazyRow(
                    contentPadding = PaddingValues(start = horizontalPadding, end = endPad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        items = releaseColumns,
                        key = { idx, _ -> "${shelf.id}_rel_col_$idx" },
                        contentType = { _, _ -> "ytm_release_col" },
                    ) { _, col ->
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            col.forEach { card ->
                                YtmShelfReleaseCardView(
                                    card = card,
                                    cardBorder = cardBorder,
                                    onOpenYtmBrowse = onOpenYtmBrowse,
                                    onOpenPlaylist = onOpenPlaylist,
                                )
                            }
                        }
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(start = horizontalPadding, end = endPad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = releaseCards,
                        key = { "${shelf.id}_${it.key}" },
                        contentType = { "ytm_release_card" },
                    ) { card ->
                        YtmShelfReleaseCardView(
                            card = card,
                            cardBorder = cardBorder,
                            onOpenYtmBrowse = onOpenYtmBrowse,
                            onOpenPlaylist = onOpenPlaylist,
                        )
                    }
                }
            }
        }

        // Artists: 104dp circular portraits with subtle rim and centered bold name
        if (shelf.artists.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(start = horizontalPadding, end = endPad),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(
                    items = shelf.artists,
                    key = { "${shelf.id}_ar_${it.browseId}" },
                    contentType = { "ytm_artist" },
                ) { artist ->
                    Column(
                        modifier = Modifier
                            .width(110.dp)
                            .tapScale(pressedScale = 0.93f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenYtmBrowse(artist.browseId) }
                            .padding(vertical = 2.dp)
                            .testTag("ytm_shelf_artist_${artist.browseId}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        ArtworkCard(
                            artworkUrl = artist.artworkUrl,
                            accentHex = "#fa2d48",
                            accentSecondaryHex = "#6366f1",
                            title = artist.name,
                            iconSize = 30.dp,
                            modifier = Modifier
                                .size(104.dp)
                                .clip(CircleShape)
                                .border(0.75.dp, cardBorder, CircleShape),
                        )
                        Text(
                            text = artist.name,
                            color = tokens.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YtmShelfReleaseCardView(
    card: ShelfReleaseCard,
    cardBorder: Color,
    onOpenYtmBrowse: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    when (card) {
        is ShelfReleaseCard.AlbumCard -> {
            val album = card.album
            Column(
                modifier = Modifier
                    .width(158.dp)
                    .tapScale(pressedScale = 0.95f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenYtmBrowse(album.browseId) }
                    .padding(bottom = 2.dp)
                    .testTag("ytm_shelf_album_${album.browseId}"),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                ArtworkCard(
                    artworkUrl = album.artworkUrl,
                    accentHex = "#38bdf8",
                    accentSecondaryHex = "#4f46e5",
                    title = album.title,
                    iconSize = 32.dp,
                    modifier = Modifier
                        .size(158.dp)
                        .clip(RoundedCornerShape(tokens.thumbnailCornerDp))
                        .border(0.75.dp, cardBorder, RoundedCornerShape(tokens.thumbnailCornerDp)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = album.title,
                        color = tokens.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = listOf(album.artist, album.year)
                        .map { cleanShelfSubtitle(it) }
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
                            color = tokens.textMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        is ShelfReleaseCard.PlaylistCard -> {
            val pl = card.playlist
            Column(
                modifier = Modifier
                    .width(158.dp)
                    .tapScale(pressedScale = 0.95f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenPlaylist(pl) }
                    .padding(bottom = 2.dp)
                    .testTag("ytm_shelf_pl_${pl.id}"),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                ArtworkCard(
                    artworkUrl = pl.artworkUrl,
                    accentHex = pl.accent,
                    accentSecondaryHex = pl.accentSecondary,
                    title = pl.name,
                    iconSize = 32.dp,
                    modifier = Modifier
                        .size(158.dp)
                        .clip(RoundedCornerShape(tokens.thumbnailCornerDp))
                        .border(0.75.dp, cardBorder, RoundedCornerShape(tokens.thumbnailCornerDp)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = pl.name,
                        color = tokens.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = cleanShelfSubtitle(pl.description)
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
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
private fun YtmShelfSongRow(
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
    onDownload: (() -> Unit)?,
    onRemoveDownload: (() -> Unit)?,
) {
    val tokens = LocalUsicTokens.current

    val rowBg by animateColorAsState(
        targetValue = if (isActive) accent.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(220),
        label = "ytm_song_row_bg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (isActive) accent else tokens.text,
        animationSpec = tween(220),
        label = "ytm_song_row_title",
    )
    val subtitle = remember(track.artist) { cleanShelfSubtitle(track.artist) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tapScale(pressedScale = 0.97f)
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable(onClick = onPlay)
            .padding(start = 2.dp, end = 0.dp, top = 4.dp, bottom = 4.dp)
            .testTag("ytm_shelf_track_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TrackArtwork(
            track = track,
            isPlaying = isActive && isPlaying,
            showEqBadge = true,
            iconSize = 20.dp,
            modifier = Modifier
                .size(50.dp)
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
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TrackMetaLine(
                artist = subtitle,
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
            testTag = "ytm_shelf_menu_${track.id}",
        )
    }
}

private fun cleanShelfSubtitle(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    if (trimmed.equals("YouTube Music", ignoreCase = true)) return ""
    return trimmed
        .split('•', '·')
        .map { it.trim() }
        .filter { part ->
            part.isNotBlank() &&
                !part.equals("YouTube Music", ignoreCase = true) &&
                !part.contains("play", ignoreCase = true) &&
                !part.contains("view", ignoreCase = true) &&
                !part.contains("listen", ignoreCase = true) &&
                !part.contains("subscriber", ignoreCase = true) &&
                !part.contains("stream", ignoreCase = true) &&
                !part.contains("million", ignoreCase = true) &&
                !part.contains("billion", ignoreCase = true) &&
                !part.contains("thousand", ignoreCase = true)
        }
        .joinToString(" • ")
}
