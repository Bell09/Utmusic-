package com.usic.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmAlbumItem
import com.usic.player.data.ytm.YtmBrowseDetail
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.AmbientBackdrop
import com.usic.player.ui.components.ArtistLoadingSkeleton
import com.usic.player.ui.components.ContainedExpressiveLoadingIndicator
import com.usic.player.ui.components.ExpressiveLoadingIndicator
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.TrackMetaLine
import com.usic.player.ui.components.TrackOverflowMenuButton
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.components.VerticalLabel
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.components.utSpring
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private enum class ArtistSection(val label: String) {
    OVERVIEW("Overview"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    SINGLES("Singles"),
    LIBRARY("Library"),
}

@Composable
fun ArtistScreen(
    detail: YtmBrowseDetail?,
    isLoading: Boolean,
    errorMessage: String?,
    currentTrackId: String?,
    isPlaying: Boolean,
    radioLoading: Boolean,
    isBookmarked: Boolean,
    libraryTracks: List<Track>,
    likedTrackIds: Set<String>,
    accent: Color,
    isDark: Boolean,
    ambientBackgroundEnabled: Boolean,
    backgroundMotion: com.usic.player.model.BackgroundMotion,
    hasMiniPlayer: Boolean,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onStartRadio: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onToggleLike: (String) -> Unit,
    onToggleBookmark: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    downloadedTrackIds: Set<String> = emptySet(),
    pinnedTrackIds: Set<String> = emptySet(),
    userPlaylists: List<Playlist> = emptyList(),
    onTogglePin: ((String) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onStartTrackRadio: ((Track) -> Unit)? = null,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
) {
    val tokens = LocalUsicTokens.current
    var selectedSection by rememberSaveable(detail?.browseId) { mutableStateOf(ArtistSection.OVERVIEW) }

    BackHandler(enabled = true) { onDismiss() }

    val artistTitle = detail?.title?.takeIf { it.isNotBlank() } ?: "Artist"
    val allArtistTracks = remember(detail?.tracks, libraryTracks) {
        detail?.tracks?.takeIf { it.isNotEmpty() } ?: libraryTracks
    }
    val bottomClearance = if (hasMiniPlayer) 104.dp else 28.dp
    val fabBottomPadding = if (hasMiniPlayer) 90.dp else 20.dp
    val hazeState = rememberHazeState()
    val floatingGlassStyle = remember(isDark) {
        HazeStyle(
            backgroundColor = Color.Transparent,
            tint = HazeTint(if (!isDark) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.20f)),
            blurRadius = 6.dp,
            noiseFactor = 0.02f,
            fallbackTint = HazeTint(if (!isDark) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.42f)),
        )
    }
    val pillColor = remember(isDark) {
        if (isDark) Color.Black.copy(alpha = 0.20f)
        else Color.White.copy(alpha = 0.28f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.bg)
            .testTag("artist_screen"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
        ) {
            AmbientBackdrop(
                enabled = ambientBackgroundEnabled,
                artworkUrl = detail?.artworkUrl,
                primaryColorHex = "#6366f1",
                secondaryColorHex = "#1e3a5f",
                isDark = isDark,
                motion = backgroundMotion,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
            // Top bar: back chevron on left, large right-aligned artist name
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 20.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("artist_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = tokens.text,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = artistTitle,
                    style = TextStyle(
                        color = tokens.textHeading,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.7).sp,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                    ),
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                        .testTag("artist_title"),
                )
            }

            // Action row: Shuffle pill on left, Bookmark & Share icons on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tapScale(pressedScale = 0.94f)
                        .clip(RoundedCornerShape(50))
                        .background(pillColor)
                        .border(1.dp, tokens.glassPillBorder, RoundedCornerShape(50))
                        .clickable(enabled = allArtistTracks.isNotEmpty()) {
                            onShuffleTracks(allArtistTracks)
                        }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .testTag("artist_shuffle_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Shuffle",
                        color = tokens.textHeading,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleBookmark,
                        modifier = Modifier.testTag("artist_bookmark_button"),
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark artist",
                            tint = if (isBookmarked) lerp(tokens.textHeading, accent, 0.35f) else lerp(tokens.text, accent, 0.25f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("artist_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share artist",
                            tint = tokens.text,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Main split body: Left vertical rotated tabs + Right directional sliding content
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                ArtistVerticalRail(
                    selected = selectedSection,
                    onSelect = { selectedSection = it },
                    accent = accent,
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds(),
                ) {
                    AnimatedContent(
                        targetState = selectedSection,
                        transitionSpec = {
                            val movingDown = targetState.ordinal > initialState.ordinal
                            val enter = slideInVertically(
                                initialOffsetY = { h -> if (movingDown) (h * 0.42f).toInt() else -(h * 0.42f).toInt() },
                                animationSpec = spring(dampingRatio = 0.62f, stiffness = 340f),
                            ) + scaleIn(
                                initialScale = 0.96f,
                                animationSpec = spring(dampingRatio = 0.64f, stiffness = 360f),
                            ) + fadeIn(tween(220, easing = FastOutSlowInEasing))
                            val exit = slideOutVertically(
                                targetOffsetY = { h -> if (movingDown) -(h * 0.28f).toInt() else (h * 0.28f).toInt() },
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 440f),
                            ) + scaleOut(
                                targetScale = 0.97f,
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                            ) + fadeOut(tween(170, easing = FastOutSlowInEasing))
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        },
                        label = "artist_section_slide",
                    ) { section ->
                        if (isLoading && detail == null) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                ArtistLoadingSkeleton(accent = accent)
                            }
                        } else if (!errorMessage.isNullOrBlank() && detail == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = errorMessage,
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            when (section) {
                                ArtistSection.OVERVIEW -> ArtistOverviewContent(
                                    artistTitle = artistTitle,
                                    detail = detail,
                                    songs = allArtistTracks,
                                    isLoading = isLoading,
                                    currentTrackId = currentTrackId,
                                    isPlaying = isPlaying,
                                    likedTrackIds = likedTrackIds,
                                    downloadedTrackIds = downloadedTrackIds,
                                    pinnedTrackIds = pinnedTrackIds,
                                    userPlaylists = userPlaylists,
                                    accent = accent,
                                    bottomPadding = bottomClearance,
                                    onPlayTrack = { t -> onPlayTrack(t, allArtistTracks) },
                                    onToggleLike = onToggleLike,
                                    onTogglePin = onTogglePin,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                    onStartTrackRadio = onStartTrackRadio,
                                    onDownload = onDownload,
                                    onRemoveDownload = onRemoveDownload,
                                    onViewAllSongs = { selectedSection = ArtistSection.SONGS },
                                    onViewAllAlbums = { selectedSection = ArtistSection.ALBUMS },
                                    onViewAllSingles = { selectedSection = ArtistSection.SINGLES },
                                    onOpenAlbum = onOpenAlbum,
                                )

                                ArtistSection.SONGS -> ArtistSongsContent(
                                    tracks = allArtistTracks,
                                    currentTrackId = currentTrackId,
                                    isPlaying = isPlaying,
                                    likedTrackIds = likedTrackIds,
                                    downloadedTrackIds = downloadedTrackIds,
                                    pinnedTrackIds = pinnedTrackIds,
                                    userPlaylists = userPlaylists,
                                    accent = accent,
                                    bottomPadding = bottomClearance,
                                    onPlayTrack = { t -> onPlayTrack(t, allArtistTracks) },
                                    onToggleLike = onToggleLike,
                                    onTogglePin = onTogglePin,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                    onStartTrackRadio = onStartTrackRadio,
                                    onDownload = onDownload,
                                    onRemoveDownload = onRemoveDownload,
                                )

                                ArtistSection.ALBUMS -> ArtistReleaseGridContent(
                                    heading = "Albums",
                                    emptyMessage = "No albums available for this artist.",
                                    items = detail?.albums.orEmpty(),
                                    bottomPadding = bottomClearance,
                                    onOpenRelease = onOpenAlbum,
                                )

                                ArtistSection.SINGLES -> ArtistReleaseGridContent(
                                    heading = "Singles & EPs",
                                    emptyMessage = "No singles available for this artist.",
                                    items = detail?.singles.orEmpty(),
                                    bottomPadding = bottomClearance,
                                    onOpenRelease = onOpenAlbum,
                                )

                                ArtistSection.LIBRARY -> ArtistLibraryContent(
                                    tracks = libraryTracks,
                                    currentTrackId = currentTrackId,
                                    isPlaying = isPlaying,
                                    likedTrackIds = likedTrackIds,
                                    downloadedTrackIds = downloadedTrackIds,
                                    pinnedTrackIds = pinnedTrackIds,
                                    userPlaylists = userPlaylists,
                                    accent = accent,
                                    bottomPadding = bottomClearance,
                                    onPlayTrack = { t -> onPlayTrack(t, libraryTracks) },
                                    onToggleLike = onToggleLike,
                                    onTogglePin = onTogglePin,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                    onStartTrackRadio = onStartTrackRadio,
                                    onDownload = onDownload,
                                    onRemoveDownload = onRemoveDownload,
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        // Bottom-right rounded-square Radio FAB (above MiniPlayer)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = fabBottomPadding)
                .size(56.dp)
                .tapScale(pressedScale = 0.90f)
                .clip(RoundedCornerShape(18.dp))
                .hazeEffect(state = hazeState, style = floatingGlassStyle)
                .border(1.dp, tokens.glassPillBorder, RoundedCornerShape(18.dp))
                .clickable(enabled = !radioLoading) { onStartRadio() }
                .testTag("artist_radio_fab"),
            contentAlignment = Alignment.Center,
        ) {
            if (radioLoading) {
                ExpressiveLoadingIndicator(
                    modifier = Modifier.size(22.dp),
                    color = tokens.textHeading,
                    contained = false,
                    contentDescription = "Starting artist radio",
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Sensors,
                    contentDescription = "Start artist radio",
                    tint = tokens.textHeading,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun ArtistVerticalRail(
    selected: ArtistSection,
    onSelect: (ArtistSection) -> Unit,
    accent: Color,
) {
    val tokens = LocalUsicTokens.current
    val railBounceOffset = remember { Animatable(0f) }
    var lastOrdinal by remember { mutableIntStateOf(selected.ordinal) }

    LaunchedEffect(selected) {
        val currentOrdinal = selected.ordinal
        if (currentOrdinal != lastOrdinal) {
            val dir = if (currentOrdinal > lastOrdinal) 1f else -1f
            lastOrdinal = currentOrdinal
            railBounceOffset.snapTo(dir * 10f)
            railBounceOffset.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = 400f),
            )
        }
    }

    Column(
        modifier = Modifier
            .width(38.dp)
            .fillMaxHeight()
            .padding(vertical = 12.dp)
            .graphicsLayer {
                translationY = railBounceOffset.value.dp.toPx()
            },
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ArtistSection.entries.forEach { sec ->
            val active = selected == sec
            val targetColor = if (active) {
                if (tokens.isLight) lerp(tokens.textHeading, accent, 0.28f)
                else lerp(tokens.textHeading, accent, 0.22f)
            } else {
                lerp(tokens.textMuted, accent, 0.10f).copy(alpha = 0.80f)
            }
            val textColor by animateColorAsState(
                targetValue = targetColor,
                animationSpec = tween(220),
                label = "artist_rail_color_${sec.name}",
            )
            val activeScale by animateFloatAsState(
                targetValue = if (active) 1.12f else 0.96f,
                animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f),
                label = "artist_rail_scale_${sec.name}",
            )
            val glow = if (active) {
                headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.34f)
            } else {
                null
            }

            Column(
                modifier = Modifier
                    .width(38.dp)
                    .heightIn(min = 58.dp)
                    .tapScale(pressedScale = 0.86f)
                    .graphicsLayer {
                        scaleX = activeScale
                        scaleY = activeScale
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(sec) }
                    .padding(vertical = 4.dp)
                    .testTag("artist_tab_${sec.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (active) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier
                            .size(13.dp)
                            .padding(bottom = 2.dp),
                    )
                }
                VerticalLabel(
                    text = sec.label,
                    color = textColor,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    shadow = glow,
                )
            }
        }
    }
}

@Composable
private fun ArtistOverviewContent(
    artistTitle: String,
    detail: YtmBrowseDetail?,
    songs: List<Track>,
    isLoading: Boolean,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    pinnedTrackIds: Set<String>,
    userPlaylists: List<Playlist>,
    accent: Color,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onPlayTrack: (Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: ((String) -> Unit)?,
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onStartTrackRadio: ((Track) -> Unit)?,
    onDownload: ((Track) -> Unit)?,
    onRemoveDownload: ((String) -> Unit)?,
    onViewAllSongs: () -> Unit,
    onViewAllAlbums: () -> Unit,
    onViewAllSingles: () -> Unit,
    onOpenAlbum: (String) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    val albums = detail?.albums.orEmpty()
    val singles = detail?.singles.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 10.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Centered circular artist portrait
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(228.dp)
                        .shadow(18.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.55f))
                        .clip(CircleShape)
                        .border(1.dp, tokens.glassPillBorder.copy(alpha = 0.30f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtworkCard(
                        artworkUrl = detail?.artworkUrl,
                        accentHex = "#334155",
                        accentSecondaryHex = "#1e293b",
                        title = artistTitle,
                        iconSize = 56.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isLoading && detail?.artworkUrl.isNullOrBlank()) {
                        ExpressiveLoadingIndicator(
                            modifier = Modifier.size(28.dp),
                            color = accent,
                            contained = false,
                            contentDescription = "Loading artist artwork",
                        )
                    }
                }
            }
        }

        // Songs section header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Songs",
                    color = tokens.textHeading,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp,
                )
                if (songs.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onViewAllSongs() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("artist_songs_view_all"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "View all",
                            color = tokens.textMuted,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        if (songs.isEmpty() && isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ContainedExpressiveLoadingIndicator(
                        modifier = Modifier.size(48.dp),
                        color = accent,
                        containerColor = accent.copy(alpha = 0.16f),
                        contentDescription = "Loading songs",
                    )
                }
            }
        } else if (songs.isEmpty()) {
            item {
                Text(
                    text = "No songs returned for this artist yet.",
                    color = tokens.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        } else {
            items(songs, key = { "ov_song_${it.id}" }) { track ->
                ArtistCompactTrackRow(
                    track = track,
                    isActive = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    isLiked = track.id in likedTrackIds,
                    isPinned = track.id in pinnedTrackIds,
                    isDownloaded = track.id in downloadedTrackIds,
                    userPlaylists = userPlaylists,
                    accent = accent,
                    onClick = { onPlayTrack(track) },
                    onToggleLike = { onToggleLike(track.id) },
                    onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                    onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                    onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                    onAddToPlaylist = onAddToPlaylist,
                    onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                    onStartRadio = onStartTrackRadio?.let { cb -> { cb(track) } },
                    onDownload = onDownload?.let { cb -> { cb(track) } },
                    onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                )
            }
        }

        if (albums.isNotEmpty()) {
            item {
                ArtistReleaseCarouselHeader(
                    title = "Albums (${albums.size})",
                    onViewAll = onViewAllAlbums,
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(albums, key = { "ov_al_${it.browseId}" }) { album ->
                        ArtistReleaseCard(
                            item = album,
                            onClick = { onOpenAlbum(album.browseId) },
                            modifier = Modifier.width(136.dp),
                        )
                    }
                }
            }
        }

        if (singles.isNotEmpty()) {
            item {
                ArtistReleaseCarouselHeader(
                    title = "Singles & EPs (${singles.size})",
                    onViewAll = onViewAllSingles,
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(singles, key = { "ov_sg_${it.browseId}" }) { single ->
                        ArtistReleaseCard(
                            item = single,
                            onClick = { onOpenAlbum(single.browseId) },
                            modifier = Modifier.width(136.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistCompactTrackRow(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isPinned: Boolean,
    isDownloaded: Boolean,
    userPlaylists: List<Playlist>,
    accent: Color,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePin: (() -> Unit)?,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onStartRadio: (() -> Unit)?,
    onDownload: (() -> Unit)?,
    onRemoveDownload: (() -> Unit)?,
) {
    val tokens = LocalUsicTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isActive) accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 5.dp, horizontal = 4.dp)
            .testTag("artist_song_${track.id}"),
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
                .clip(RoundedCornerShape(6.dp)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                color = if (isActive) accent else tokens.textHeading,
                fontSize = 15.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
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
            onPlayNow = onClick,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onToggleLike = onToggleLike,
            onTogglePin = onTogglePin,
            onAddToPlaylist = onAddToPlaylist,
            onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
            onStartRadio = onStartRadio,
            onDownload = onDownload,
            onRemoveDownload = onRemoveDownload,
            testTag = "artist_song_menu_${track.id}",
        )
    }
}

@Composable
private fun ArtistSongsContent(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    pinnedTrackIds: Set<String>,
    userPlaylists: List<Playlist>,
    accent: Color,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onPlayTrack: (Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: ((String) -> Unit)?,
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onStartTrackRadio: ((Track) -> Unit)?,
    onDownload: ((Track) -> Unit)?,
    onRemoveDownload: ((String) -> Unit)?,
) {
    val tokens = LocalUsicTokens.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Text(
                text = "Songs (${tracks.size})",
                color = tokens.textHeading,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (tracks.isEmpty()) {
            item {
                Text(
                    text = "No songs found for this artist.",
                    color = tokens.textMuted,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        } else {
            items(tracks, key = { "asong_${it.id}" }) { track ->
                TrackRowItem(
                    track = track,
                    isActive = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    isLiked = track.id in likedTrackIds,
                    isPinned = track.id in pinnedTrackIds,
                    isDownloaded = track.id in downloadedTrackIds,
                    userPlaylists = userPlaylists,
                    accent = accent,
                    onClick = { onPlayTrack(track) },
                    onToggleLike = { onToggleLike(track.id) },
                    onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                    onAddToPlaylistTrack = onAddToPlaylist,
                    onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                    onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                    onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                    onStartRadio = onStartTrackRadio?.let { cb -> { cb(track) } },
                    onDownload = onDownload?.let { cb -> { cb(track) } },
                    onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                    useOverflowMenu = true,
                )
            }
        }
    }
}

@Composable
private fun ArtistReleaseGridContent(
    heading: String,
    emptyMessage: String,
    items: List<YtmAlbumItem>,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onOpenRelease: (String) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    val rows = remember(items) { items.chunked(2) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = heading,
                color = tokens.textHeading,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        if (items.isEmpty()) {
            item {
                Text(
                    text = emptyMessage,
                    color = tokens.textMuted,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        } else {
            items(rows, key = { r -> r.joinToString("_") { it.browseId } }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { release ->
                        ArtistReleaseCard(
                            item = release,
                            onClick = { onOpenRelease(release.browseId) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ArtistLibraryContent(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    pinnedTrackIds: Set<String>,
    userPlaylists: List<Playlist>,
    accent: Color,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onPlayTrack: (Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: ((String) -> Unit)?,
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onStartTrackRadio: ((Track) -> Unit)?,
    onDownload: ((Track) -> Unit)?,
    onRemoveDownload: ((String) -> Unit)?,
) {
    val tokens = LocalUsicTokens.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Text(
                text = "In your library",
                color = tokens.textHeading,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (tracks.isEmpty()) {
            item {
                Text(
                    text = "No songs by this artist are in your library yet.",
                    color = tokens.textMuted,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        } else {
            items(tracks, key = { "alib_${it.id}" }) { track ->
                TrackRowItem(
                    track = track,
                    isActive = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    isLiked = track.id in likedTrackIds,
                    isPinned = track.id in pinnedTrackIds,
                    isDownloaded = track.id in downloadedTrackIds,
                    userPlaylists = userPlaylists,
                    accent = accent,
                    onClick = { onPlayTrack(track) },
                    onToggleLike = { onToggleLike(track.id) },
                    onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                    onAddToPlaylistTrack = onAddToPlaylist,
                    onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                    onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                    onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                    onStartRadio = onStartTrackRadio?.let { cb -> { cb(track) } },
                    onDownload = onDownload?.let { cb -> { cb(track) } },
                    onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                    useOverflowMenu = true,
                )
            }
        }
    }
}

@Composable
private fun ArtistReleaseCarouselHeader(
    title: String,
    onViewAll: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            color = tokens.textHeading,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onViewAll() }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "View all",
                color = tokens.textMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ArtistReleaseCard(
    item: YtmAlbumItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = modifier
            .tapScale(pressedScale = 0.94f)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        ArtworkCard(
            artworkUrl = item.artworkUrl,
            accentHex = "#4f46e5",
            accentSecondaryHex = "#1e293b",
            title = item.title,
            iconSize = 32.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp)),
        )
        Text(
            text = item.title,
            color = tokens.textHeading,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.year.isNotBlank()) {
            Text(
                text = item.year,
                color = tokens.textMuted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
