package com.usic.player.ui.screens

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.SimilarToShelfState
import com.usic.player.data.ytm.TimeOfDayMix
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.TrackMetaLine
import com.usic.player.ui.components.TrackOverflowMenuButton
import com.usic.player.ui.components.YtmShelfSection
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.shimmerBrush
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens

@Composable
internal fun HomeTimeOfDayMixSection(
    mix: TimeOfDayMix?,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    pinnedSet: Set<String>,
    downloadedSet: Set<String>,
    userPlaylists: List<Playlist>,
    accent: Color,
    onPlayMix: (Boolean) -> Unit,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onGoToArtist: ((Track) -> Unit)?,
    onStartRadio: ((Track) -> Unit)?,
    onDownload: ((Track) -> Unit)?,
    onRemoveDownload: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (mix == null || mix.tracks.isEmpty()) return

    val tokens = LocalUsicTokens.current
    val pages = remember(mix.tracks) { mix.tracks.chunked(4) }
    val rowState = rememberLazyListState()

    val (slotIcon, slotTint) = when (mix.slotKey) {
        "morning" -> Icons.Rounded.WbSunny to Color(0xFFF59E0B)
        "afternoon" -> Icons.Rounded.WbTwilight to Color(0xFF0EA5E9)
        "evening" -> Icons.Rounded.NightsStay to Color(0xFFEC4899)
        else -> Icons.Rounded.Bedtime to Color(0xFF8B5CF6)
    }
    val cardBorder = if (tokens.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f)
    val cardBgBrush = Brush.linearGradient(
        colors = listOf(
            slotTint.copy(alpha = if (tokens.isLight) 0.14f else 0.22f),
            accent.copy(alpha = if (tokens.isLight) 0.08f else 0.14f),
            if (tokens.isLight) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.04f),
        ),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_time_of_day_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Editorial Time-of-Day banner card with Play & Shuffle actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(cardBgBrush)
                .border(0.85.dp, cardBorder, RoundedCornerShape(18.dp))
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = slotIcon,
                        contentDescription = null,
                        tint = slotTint,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${mix.moodLabel.uppercase()} · FOR RIGHT NOW",
                        color = slotTint,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.55.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = mix.title,
                    style = TextStyle(
                        color = tokens.text,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.35).sp,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.22f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = mix.subtitle,
                    color = tokens.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tapScale(pressedScale = 0.90f)
                        .clip(CircleShape)
                        .clickable { onPlayMix(true) }
                        .semantics { contentDescription = "Shuffle ${mix.title}" }
                        .testTag("home_tod_shuffle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tokens.text.copy(alpha = 0.10f))
                            .border(0.75.dp, tokens.text.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = tokens.text,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tapScale(pressedScale = 0.92f)
                        .clip(CircleShape)
                        .clickable { onPlayMix(false) }
                        .semantics { contentDescription = "Play ${mix.title}" }
                        .testTag("home_tod_play"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accent)
                            .padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "Play",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columnWidth = if (pages.size > 1) {
                (maxWidth - 40.dp).coerceIn(260.dp, 326.dp)
            } else {
                (maxWidth - 24.dp).coerceAtLeast(240.dp)
            }

            LazyRow(
                state = rowState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
                contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    items = pages,
                    key = { idx, _ -> "tod_${mix.slotKey}_pg_$idx" },
                    contentType = { _, _ -> "tod_track_page" },
                ) { _, columnTracks ->
                    Column(
                        modifier = Modifier.width(columnWidth),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        columnTracks.forEach { track ->
                            TimeOfDaySongRow(
                                track = track,
                                isActive = currentTrackId == track.id,
                                isPlaying = isPlaying,
                                isLiked = track.id in likedSet,
                                isPinned = track.id in pinnedSet,
                                isDownloaded = track.id in downloadedSet,
                                accent = accent,
                                userPlaylists = userPlaylists,
                                onPlay = { onPlayTrack(track, mix.tracks) },
                                onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                                onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                                onToggleLike = { onToggleLike(track.id) },
                                onTogglePin = { onTogglePin(track.id) },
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
    }
}

@Composable
private fun TimeOfDaySongRow(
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
    onTogglePin: () -> Unit,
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
        label = "tod_song_row_bg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (isActive) accent else tokens.text,
        animationSpec = tween(220),
        label = "tod_song_row_title",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tapScale(pressedScale = 0.97f)
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable(onClick = onPlay)
            .padding(start = 2.dp, end = 0.dp, top = 4.dp, bottom = 4.dp)
            .testTag("tod_song_row_${track.id}"),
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
                .clip(RoundedCornerShape(9.dp)),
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
            testTag = "tod_song_menu_${track.id}",
        )
    }
}

@Composable
internal fun SimilarToDiscoverySection(
    state: SimilarToShelfState,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    pinnedSet: Set<String>,
    downloadedSet: Set<String>,
    userPlaylists: List<Playlist>,
    accent: Color,
    sectionTag: String,
    onCycleSeed: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    horizontalPadding: Dp = 12.dp,
    modifier: Modifier = Modifier,
) {
    if (!state.loading && state.error.isNullOrBlank() && state.shelves.isEmpty() && state.seed == null) {
        return
    }

    val tokens = LocalUsicTokens.current
    val seed = state.seed

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(sectionTag),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (seed != null) {
                ArtworkCard(
                    artworkUrl = seed.artworkUrl,
                    accentHex = "#ec4899",
                    accentSecondaryHex = "#6366f1",
                    title = seed.artistName.ifBlank { seed.label },
                    iconSize = 18.dp,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(0.75.dp, tokens.cardBorder, CircleShape),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = seed?.subtitle ?: "Recommended from your listening",
                    color = tokens.textMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = seed?.label ?: "Similar to your listening",
                    style = TextStyle(
                        color = tokens.text,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.35).sp,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.22f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.candidates.size > 1) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tapScale(pressedScale = 0.93f)
                        .clip(CircleShape)
                        .clickable { onCycleSeed() }
                        .testTag("${sectionTag}_switch"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tokens.text.copy(alpha = 0.08f))
                            .border(0.8.dp, tokens.text.copy(alpha = 0.20f), CircleShape)
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Autorenew,
                            contentDescription = "Switch Similar to seed",
                            tint = accent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Switch",
                            color = tokens.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (state.loading && state.shelves.isEmpty()) {
            val brush = shimmerBrush(accent)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .testTag("${sectionTag}_loading"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(3) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(brush),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (idx % 2 == 0) 0.65f else 0.52f)
                                    .height(13.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(brush),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.38f)
                                    .height(11.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(brush),
                            )
                        }
                    }
                }
            }
        } else if (!state.error.isNullOrBlank() && state.shelves.isEmpty()) {
            ApiWarningBanner(
                message = state.error,
                onRetry = onRetry,
                modifier = Modifier.padding(horizontal = horizontalPadding),
            )
        } else {
            state.shelves.take(3).forEach { shelf ->
                YtmShelfSection(
                    shelf = shelf,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    likedSet = likedSet,
                    pinnedSet = pinnedSet,
                    downloadedSet = downloadedSet,
                    userPlaylists = userPlaylists,
                    accent = accent,
                    onPlayTrack = onPlayTrack,
                    onToggleLike = onToggleLike,
                    onTogglePin = onTogglePin,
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
                    horizontalPadding = horizontalPadding,
                )
            }
        }
    }
}
