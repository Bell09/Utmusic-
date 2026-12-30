package com.usic.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.data.ytm.YtmShelf
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import kotlinx.coroutines.launch

/**
 * Renders a real YouTube Music InnerTube shelf transparently over the dynamic backdrop.
 * Supports multi-row snapping song carousels, albums, playlists, and artists.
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
) {
    val tokens = LocalUsicTokens.current
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ytm_shelf_${shelf.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header with authentic YouTube Music title & optional strapline
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!shelf.subtitle.isNullOrBlank()) {
                Text(
                    text = shelf.subtitle,
                    color = tokens.textMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = shelf.title,
                style = TextStyle(
                    color = tokens.text,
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

        // Songs / Tracks
        if (shelf.tracks.isNotEmpty()) {
            if (shelf.tracks.size >= 4) {
                val pages = remember(shelf.tracks) { shelf.tracks.chunked(4) }
                val rowState = rememberLazyListState()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (pages.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val target = (rowState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                                        rowState.animateScrollToItem(target)
                                    }
                                },
                                modifier = Modifier.testTag("ytm_shelf_prev_${shelf.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Scroll ${shelf.title} left",
                                    tint = tokens.textMuted,
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val target = (rowState.firstVisibleItemIndex + 1).coerceAtMost(pages.lastIndex)
                                        rowState.animateScrollToItem(target)
                                    }
                                },
                                modifier = Modifier.testTag("ytm_shelf_next_${shelf.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Scroll ${shelf.title} right",
                                    tint = tokens.textMuted,
                                )
                            }
                        }
                    }

                    LazyRow(
                        state = rowState,
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            items = pages,
                            key = { idx, _ -> "${shelf.id}_pg_$idx" },
                            contentType = { _, _ -> "ytm_track_page" },
                        ) { _, columnTracks ->
                            Column(
                                modifier = Modifier.width(288.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                columnTracks.forEach { track ->
                                    val active = track.id == currentTrackId
                                    val liked = track.id in likedSet
                                    val rowBg by animateColorAsState(
                                        targetValue = if (active) accent.copy(alpha = 0.12f) else Color.Transparent,
                                        animationSpec = UtColorTween,
                                        label = "ytm_row_bg",
                                    )
                                    val rowBorder by animateColorAsState(
                                        targetValue = if (active) accent.copy(alpha = 0.28f) else Color.Transparent,
                                        animationSpec = UtColorTween,
                                        label = "ytm_row_border",
                                    )
                                    val titleColor by animateColorAsState(
                                        targetValue = if (active) accent else tokens.text,
                                        animationSpec = UtColorTween,
                                        label = "ytm_row_title",
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .tapScale(pressedScale = 0.97f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(rowBg)
                                            .border(1.dp, rowBorder, RoundedCornerShape(12.dp))
                                            .clickable { onPlayTrack(track, shelf.tracks) }
                                            .padding(start = 6.dp, end = 2.dp, top = 5.dp, bottom = 5.dp)
                                            .testTag("ytm_shelf_track_${track.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        TrackArtwork(
                                            track = track,
                                            isPlaying = active && isPlaying,
                                            showEqBadge = true,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                color = titleColor,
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
                                            modifier = Modifier.testTag("ytm_shelf_like_${track.id}"),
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
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    shelf.tracks.forEach { track ->
                        TrackRowItem(
                            track = track,
                            isActive = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isLiked = track.id in likedSet,
                            accent = accent,
                            subtitleExtra = "YouTube Music",
                            onClick = { onPlayTrack(track, shelf.tracks) },
                            onToggleLike = { onToggleLike(track.id) },
                        )
                    }
                }
            }
        }

        // Albums
        if (shelf.albums.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(
                    items = shelf.albums,
                    key = { "${shelf.id}_al_${it.browseId}" },
                    contentType = { "ytm_album" },
                ) { album ->
                    Column(
                        modifier = Modifier
                            .width(136.dp)
                            .tapScale(pressedScale = 0.94f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Transparent)
                            .clickable { onOpenYtmBrowse(album.browseId) }
                            .padding(vertical = 2.dp)
                            .testTag("ytm_shelf_album_${album.browseId}"),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ArtworkCard(
                            artworkUrl = album.artworkUrl,
                            accentHex = "#38bdf8",
                            accentSecondaryHex = "#4f46e5",
                            title = album.title,
                            iconSize = 28.dp,
                            modifier = Modifier
                                .size(136.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Text(
                            text = album.title,
                            color = tokens.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub = listOf(album.artist, album.year).filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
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

        // Playlists
        if (shelf.playlists.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(
                    items = shelf.playlists,
                    key = { "${shelf.id}_pl_${it.id}" },
                    contentType = { "ytm_playlist" },
                ) { pl ->
                    Column(
                        modifier = Modifier
                            .width(142.dp)
                            .tapScale(pressedScale = 0.94f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Transparent)
                            .clickable { onOpenPlaylist(pl) }
                            .padding(vertical = 2.dp)
                            .testTag("ytm_shelf_pl_${pl.id}"),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ArtworkCard(
                            artworkUrl = pl.artworkUrl,
                            accentHex = pl.accent,
                            accentSecondaryHex = pl.accentSecondary,
                            title = pl.name,
                            iconSize = 30.dp,
                            modifier = Modifier
                                .size(142.dp)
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
                        if (pl.description.isNotBlank()) {
                            Text(
                                text = pl.description,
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

        // Artists
        if (shelf.artists.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(
                    items = shelf.artists,
                    key = { "${shelf.id}_ar_${it.browseId}" },
                    contentType = { "ytm_artist" },
                ) { artist ->
                    Column(
                        modifier = Modifier
                            .width(96.dp)
                            .tapScale(pressedScale = 0.92f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Transparent)
                            .clickable { onOpenYtmBrowse(artist.browseId) }
                            .padding(vertical = 4.dp)
                            .testTag("ytm_shelf_artist_${artist.browseId}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ArtworkCard(
                            artworkUrl = artist.artworkUrl,
                            accentHex = "#fa2d48",
                            accentSecondaryHex = "#6366f1",
                            title = artist.name,
                            iconSize = 26.dp,
                            modifier = Modifier
                                .size(84.dp)
                                .clip(CircleShape),
                        )
                        Text(
                            text = artist.name,
                            color = tokens.text,
                            fontSize = 12.5.sp,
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
