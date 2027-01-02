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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import com.usic.player.data.ytm.YtmAlbumItem
import com.usic.player.model.BackgroundMotion
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.AmbientBackdrop
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.ContainedExpressiveLoadingIndicator
import com.usic.player.ui.components.ExpressiveLoadingIndicator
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

private enum class CollectionSection(val label: String) {
    OVERVIEW("Overview"),
    SONGS("Songs"),
    INFO("Info"),
}

@Composable
fun CollectionScreen(
    collectionKey: String,
    title: String,
    kindLabel: String,
    subtitle: String,
    description: String,
    artworkUrl: String?,
    accentHex: String,
    accentSecondaryHex: String,
    tracks: List<Track>,
    relatedReleases: List<YtmAlbumItem>,
    isLoading: Boolean,
    errorMessage: String?,
    currentTrackId: String?,
    isPlaying: Boolean,
    radioLoading: Boolean,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    accent: Color,
    isDark: Boolean,
    ambientBackgroundEnabled: Boolean,
    backgroundMotion: BackgroundMotion,
    hasMiniPlayer: Boolean,
    onPlayAll: (List<Track>) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onStartRadio: () -> Unit,
    onDownloadAll: () -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenRelease: (String) -> Unit = {},
    onToggleLike: (String) -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    pinnedTrackIds: Set<String> = emptySet(),
    userPlaylists: List<Playlist> = emptyList(),
    isEditablePlaylist: Boolean = false,
    onTogglePin: ((String) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onGoToArtistTrack: ((Track) -> Unit)? = null,
    onStartTrackRadio: ((Track) -> Unit)? = null,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    onReorderTrack: ((Int, Int) -> Unit)? = null,
    onRemoveTrack: ((Track) -> Unit)? = null,
) {
    val tokens = LocalUsicTokens.current
    var selectedSection by rememberSaveable(collectionKey) { mutableStateOf(CollectionSection.OVERVIEW) }

    BackHandler(enabled = true) { onDismiss() }

    val displayTitle = title.takeIf { it.isNotBlank() } ?: kindLabel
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
    val playPillColor = remember(accent, isDark) {
        accent.copy(alpha = if (isDark) 0.28f else 0.22f)
    }
    val playPillBorder = remember(accent, isDark) {
        lerp(accent, Color.White, if (isDark) 0.26f else 0.10f).copy(alpha = 0.65f)
    }
    val playPillContent = if (isDark) Color.White else tokens.textHeading
    val allDownloaded = remember(tracks, downloadedTrackIds) {
        tracks.isNotEmpty() && tracks.all { it.id in downloadedTrackIds }
    }
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs.coerceAtLeast(0L) } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.bg)
            .testTag("collection_screen"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
        ) {
            AmbientBackdrop(
                enabled = ambientBackgroundEnabled,
                artworkUrl = artworkUrl,
                primaryColorHex = accentHex,
                secondaryColorHex = accentSecondaryHex,
                isDark = isDark,
                motion = backgroundMotion,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
            // Top bar: back chevron on left, large glowing right-aligned title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 20.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("collection_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = tokens.text,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = displayTitle,
                    style = TextStyle(
                        color = tokens.textHeading,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 28.sp,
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
                        .testTag("collection_title"),
                )
            }

            // Action row: Play & Shuffle pills on left, Download All & Share icons on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tapScale(pressedScale = 0.94f)
                            .clip(RoundedCornerShape(50))
                            .background(playPillColor)
                            .border(1.dp, playPillBorder, RoundedCornerShape(50))
                            .clickable(enabled = tracks.isNotEmpty()) { onPlayAll(tracks) }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("collection_play_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = playPillContent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Play",
                                color = playPillContent,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tapScale(pressedScale = 0.94f)
                            .clip(RoundedCornerShape(50))
                            .background(pillColor)
                            .border(1.dp, tokens.glassPillBorder, RoundedCornerShape(50))
                            .clickable(enabled = tracks.isNotEmpty()) { onShuffleTracks(tracks) }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("collection_shuffle_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                tint = tokens.textHeading,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Shuffle",
                                color = tokens.textHeading,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDownloadAll,
                        enabled = tracks.isNotEmpty(),
                        modifier = Modifier.testTag("collection_download_button"),
                    ) {
                        Icon(
                            imageVector = if (allDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                            contentDescription = if (allDownloaded) "Downloaded" else "Download all",
                            tint = if (allDownloaded) lerp(tokens.textHeading, accent, 0.45f) else tokens.text,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("collection_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share $kindLabel",
                            tint = tokens.text,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Split body: Left vertical rail + Right sliding section content
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                CollectionVerticalRail(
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
                        label = "collection_section_slide",
                    ) { section ->
                        if (isLoading && tracks.isEmpty() && artworkUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                ContainedExpressiveLoadingIndicator(
                                    modifier = Modifier.size(48.dp),
                                    color = accent,
                                    containerColor = accent.copy(alpha = 0.16f),
                                    contentDescription = "Loading collection",
                                )
                            }
                        } else if (!errorMessage.isNullOrBlank() && tracks.isEmpty()) {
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
                                CollectionSection.OVERVIEW -> CollectionOverviewContent(
                                    title = displayTitle,
                                    kindLabel = kindLabel,
                                    subtitle = subtitle,
                                    description = description,
                                    artworkUrl = artworkUrl,
                                    accentHex = accentHex,
                                    accentSecondaryHex = accentSecondaryHex,
                                    tracks = tracks,
                                    totalDurationMs = totalDurationMs,
                                    relatedReleases = relatedReleases,
                                    isLoading = isLoading,
                                    currentTrackId = currentTrackId,
                                    isPlaying = isPlaying,
                                    likedTrackIds = likedTrackIds,
                                    downloadedTrackIds = downloadedTrackIds,
                                    pinnedTrackIds = pinnedTrackIds,
                                    userPlaylists = userPlaylists,
                                    isEditablePlaylist = isEditablePlaylist && onReorderTrack != null && onRemoveTrack != null,
                                    accent = accent,
                                    bottomPadding = bottomClearance,
                                    onOpenArtist = onOpenArtist,
                                    onPlayTrack = { t -> onPlayTrack(t, tracks) },
                                    onToggleLike = onToggleLike,
                                    onTogglePin = onTogglePin,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                    onGoToArtistTrack = onGoToArtistTrack,
                                    onStartTrackRadio = onStartTrackRadio,
                                    onDownload = onDownload,
                                    onRemoveDownload = onRemoveDownload,
                                    onReorderTrack = onReorderTrack,
                                    onRemoveTrack = onRemoveTrack,
                                    onViewAllSongs = { selectedSection = CollectionSection.SONGS },
                                    onOpenRelease = onOpenRelease,
                                )

                                CollectionSection.SONGS -> CollectionSongsContent(
                                    tracks = tracks,
                                    currentTrackId = currentTrackId,
                                    isPlaying = isPlaying,
                                    likedTrackIds = likedTrackIds,
                                    downloadedTrackIds = downloadedTrackIds,
                                    pinnedTrackIds = pinnedTrackIds,
                                    userPlaylists = userPlaylists,
                                    isEditablePlaylist = isEditablePlaylist && onReorderTrack != null && onRemoveTrack != null,
                                    accent = accent,
                                    bottomPadding = bottomClearance,
                                    onPlayTrack = { t -> onPlayTrack(t, tracks) },
                                    onToggleLike = onToggleLike,
                                    onTogglePin = onTogglePin,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                    onGoToArtistTrack = onGoToArtistTrack,
                                    onStartTrackRadio = onStartTrackRadio,
                                    onDownload = onDownload,
                                    onRemoveDownload = onRemoveDownload,
                                    onReorderTrack = onReorderTrack,
                                    onRemoveTrack = onRemoveTrack,
                                )

                                CollectionSection.INFO -> CollectionInfoContent(
                                    kindLabel = kindLabel,
                                    subtitle = subtitle,
                                    description = description,
                                    tracks = tracks,
                                    totalDurationMs = totalDurationMs,
                                    downloadedCount = tracks.count { it.id in downloadedTrackIds },
                                    relatedReleases = relatedReleases,
                                    accent = accent,
                                    bottomPadding = bottomClearance,
                                    onOpenArtist = onOpenArtist,
                                    onOpenRelease = onOpenRelease,
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        // Bottom-right rounded-square Radio FAB (above MiniPlayer)
        if (tracks.isNotEmpty()) {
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
                    .testTag("collection_radio_fab"),
                contentAlignment = Alignment.Center,
            ) {
                if (radioLoading) {
                    ExpressiveLoadingIndicator(
                        modifier = Modifier.size(22.dp),
                        color = tokens.textHeading,
                        contained = false,
                        contentDescription = "Starting radio",
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Sensors,
                        contentDescription = "Start radio",
                        tint = tokens.textHeading,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionVerticalRail(
    selected: CollectionSection,
    onSelect: (CollectionSection) -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CollectionSection.entries.forEach { sec ->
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
                label = "collection_rail_color_${sec.name}",
            )
            val activeScale by animateFloatAsState(
                targetValue = if (active) 1.12f else 0.96f,
                animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f),
                label = "collection_rail_scale_${sec.name}",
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
                    .testTag("collection_tab_${sec.name.lowercase()}"),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollectionOverviewContent(
    title: String,
    kindLabel: String,
    subtitle: String,
    description: String,
    artworkUrl: String?,
    accentHex: String,
    accentSecondaryHex: String,
    tracks: List<Track>,
    totalDurationMs: Long,
    relatedReleases: List<YtmAlbumItem>,
    isLoading: Boolean,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    pinnedTrackIds: Set<String>,
    userPlaylists: List<Playlist>,
    isEditablePlaylist: Boolean,
    accent: Color,
    bottomPadding: Dp,
    onOpenArtist: ((String) -> Unit)?,
    onPlayTrack: (Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: ((String) -> Unit)?,
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onGoToArtistTrack: ((Track) -> Unit)?,
    onStartTrackRadio: ((Track) -> Unit)?,
    onDownload: ((Track) -> Unit)?,
    onRemoveDownload: ((String) -> Unit)?,
    onReorderTrack: ((Int, Int) -> Unit)?,
    onRemoveTrack: ((Track) -> Unit)?,
    onViewAllSongs: () -> Unit,
    onOpenRelease: (String) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    val coverShape = RoundedCornerShape(22.dp)
    val durationLabel = remember(totalDurationMs) { formatCollectionDuration(totalDurationMs) }
    val density = LocalDensity.current
    val rowHeightPx = remember(density) { with(density) { 64.dp.toPx() } }
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 10.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Centered square artwork hero matching ArtistScreen portrait proportions
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(216.dp)
                        .shadow(18.dp, coverShape, ambientColor = Color.Black.copy(alpha = 0.55f))
                        .clip(coverShape)
                        .border(1.dp, tokens.glassPillBorder.copy(alpha = 0.30f), coverShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtworkCard(
                        artworkUrl = artworkUrl,
                        accentHex = accentHex,
                        accentSecondaryHex = accentSecondaryHex,
                        title = title,
                        iconSize = 56.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isLoading && artworkUrl.isNullOrBlank()) {
                        ExpressiveLoadingIndicator(
                            modifier = Modifier.size(28.dp),
                            color = accent,
                            contained = false,
                            contentDescription = "Loading artwork",
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (subtitle.isNotBlank()) {
                        val artistHint = extractPrimaryArtistHint(subtitle, tracks)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (onOpenArtist != null && artistHint.isNotBlank()) {
                                        Modifier.clickable { onOpenArtist(artistHint) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = subtitle,
                                color = tokens.textHeading.copy(alpha = 0.88f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (onOpenArtist != null && artistHint.isNotBlank()) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Open artist",
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    val metaSummary = buildList {
                        add(kindLabel)
                        if (tracks.isNotEmpty()) {
                            add("${tracks.size} ${if (tracks.size == 1) "song" else "songs"}")
                        }
                        if (durationLabel.isNotBlank()) {
                            add(durationLabel)
                        }
                    }.joinToString(" · ")

                    Text(
                        text = metaSummary,
                        color = tokens.textMuted,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (description.isNotBlank()) {
                        Text(
                            text = description,
                            color = tokens.textMuted.copy(alpha = 0.86f),
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        // Songs header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Tracks",
                    color = tokens.textHeading,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp,
                )
                if (tracks.size > 10) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onViewAllSongs() }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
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

        if (isEditablePlaylist && tracks.isNotEmpty()) {
            item {
                Text(
                    text = "Drag handle to reorder · Swipe left to remove",
                    color = tokens.textMuted.copy(alpha = 0.72f),
                    fontSize = 11.5.sp,
                )
            }
        }

        if (tracks.isEmpty() && isLoading) {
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
                        contentDescription = "Loading tracks",
                    )
                }
            }
        } else if (tracks.isEmpty()) {
            item {
                Text(
                    text = "No playable tracks found in this $kindLabel yet.",
                    color = tokens.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        } else {
            itemsIndexed(
                items = tracks,
                key = { idx, t -> if (isEditablePlaylist) "col_ov_${t.id}" else "col_ov_${idx}_${t.id}" },
            ) { idx, track ->
                val isDragging = draggedIndex == idx
                val rowContent: @Composable () -> Unit = {
                    CollectionCompactTrackRow(
                        index = idx + 1,
                        track = track,
                        isActive = currentTrackId == track.id,
                        isPlaying = isPlaying,
                        isLiked = track.id in likedTrackIds,
                        isPinned = track.id in pinnedTrackIds,
                        isDownloaded = track.id in downloadedTrackIds,
                        userPlaylists = userPlaylists,
                        accent = accent,
                        showDragHandle = isEditablePlaylist,
                        isDragging = isDragging,
                        onDragStart = {
                            draggedIndex = idx
                            dragOffsetY = 0f
                        },
                        onDragDelta = { delta ->
                            val cur = draggedIndex ?: return@CollectionCompactTrackRow
                            dragOffsetY += delta
                            if (dragOffsetY > rowHeightPx * 0.65f && cur < tracks.lastIndex) {
                                onReorderTrack?.invoke(cur, cur + 1)
                                draggedIndex = cur + 1
                                dragOffsetY -= rowHeightPx
                            } else if (dragOffsetY < -rowHeightPx * 0.65f && cur > 0) {
                                onReorderTrack?.invoke(cur, cur - 1)
                                draggedIndex = cur - 1
                                dragOffsetY += rowHeightPx
                            }
                        },
                        onDragEnd = {
                            draggedIndex = null
                            dragOffsetY = 0f
                        },
                        onClick = { onPlayTrack(track) },
                        onToggleLike = { onToggleLike(track.id) },
                        onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                        onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                        onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                        onAddToPlaylist = onAddToPlaylist,
                        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                        onGoToArtist = onGoToArtistTrack?.let { cb -> { cb(track) } },
                        onStartRadio = onStartTrackRadio?.let { cb -> { cb(track) } },
                        onDownload = onDownload?.let { cb -> { cb(track) } },
                        onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                        modifier = Modifier
                            .zIndex(if (isDragging) 2f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                shadowElevation = if (isDragging) 10f else 0f
                            },
                    )
                }
                if (isEditablePlaylist && onRemoveTrack != null) {
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart && draggedIndex == null) {
                                onRemoveTrack(track)
                                true
                            } else {
                                false
                            }
                        },
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFE11D48).copy(alpha = 0.28f))
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove from playlist",
                                        tint = Color(0xFFFCA5A5),
                                    )
                                }
                            }
                        },
                        content = { rowContent() },
                    )
                } else {
                    rowContent()
                }
            }
        }

        if (relatedReleases.isNotEmpty()) {
            item {
                Text(
                    text = "More releases",
                    color = tokens.textHeading,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(relatedReleases.take(10), key = { "col_rel_${it.browseId}" }) { rel ->
                        CollectionReleaseCard(
                            item = rel,
                            onClick = { onOpenRelease(rel.browseId) },
                            modifier = Modifier.width(136.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionCompactTrackRow(
    index: Int,
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isPinned: Boolean,
    isDownloaded: Boolean,
    userPlaylists: List<Playlist>,
    accent: Color,
    showDragHandle: Boolean = false,
    isDragging: Boolean = false,
    onDragStart: () -> Unit = {},
    onDragDelta: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePin: (() -> Unit)?,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onGoToArtist: (() -> Unit)?,
    onStartRadio: (() -> Unit)?,
    onDownload: (() -> Unit)?,
    onRemoveDownload: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val rowBg by animateColorAsState(
        targetValue = when {
            isDragging -> accent.copy(alpha = 0.22f)
            isActive -> accent.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = tween(180),
        label = "col_row_bg",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable { onClick() }
            .padding(vertical = 5.dp, horizontal = 4.dp)
            .testTag("collection_song_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showDragHandle) {
            Box(
                modifier = Modifier
                    .size(width = 28.dp, height = 44.dp)
                    .pointerInput(track.id) {
                        detectVerticalDragGestures(
                            onDragStart = { onDragStart() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount)
                            },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Drag to reorder ${track.title}",
                    tint = if (isDragging) accent else tokens.textMuted.copy(alpha = 0.72f),
                    modifier = Modifier.size(19.dp),
                )
            }
        } else {
            Text(
                text = index.toString(),
                color = if (isActive) accent else tokens.textMuted.copy(alpha = 0.72f),
                fontSize = 12.5.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(22.dp),
            )
        }
        TrackArtwork(
            track = track,
            isPlaying = isActive && isPlaying,
            showEqBadge = true,
            iconSize = 18.dp,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(7.dp)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                color = if (isActive) accent else tokens.textHeading,
                fontSize = 14.5.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TrackMetaLine(
                artist = track.artist,
                year = track.year,
                extra = formatTrackDuration(track.durationMs).takeIf { it.isNotBlank() },
                isExplicit = track.isExplicit,
                isDownloaded = isDownloaded,
                accent = accent,
                fontSize = 12.sp,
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
            onGoToArtist = onGoToArtist,
            onStartRadio = onStartRadio,
            onDownload = onDownload,
            onRemoveDownload = onRemoveDownload,
            testTag = "collection_song_menu_${track.id}",
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollectionSongsContent(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    pinnedTrackIds: Set<String>,
    userPlaylists: List<Playlist>,
    isEditablePlaylist: Boolean,
    accent: Color,
    bottomPadding: Dp,
    onPlayTrack: (Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: ((String) -> Unit)?,
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onAddToPlaylist: ((String, String) -> Unit)?,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)?,
    onGoToArtistTrack: ((Track) -> Unit)?,
    onStartTrackRadio: ((Track) -> Unit)?,
    onDownload: ((Track) -> Unit)?,
    onRemoveDownload: ((String) -> Unit)?,
    onReorderTrack: ((Int, Int) -> Unit)?,
    onRemoveTrack: ((Track) -> Unit)?,
) {
    val tokens = LocalUsicTokens.current
    val density = LocalDensity.current
    val rowHeightPx = remember(density) { with(density) { 64.dp.toPx() } }
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Songs (${tracks.size})",
                    color = tokens.textHeading,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (isEditablePlaylist && tracks.isNotEmpty()) {
                    Text(
                        text = "Drag handle to reorder · Swipe left to remove",
                        color = tokens.textMuted.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                    )
                }
            }
        }
        if (tracks.isEmpty()) {
            item {
                Text(
                    text = "No songs in this collection yet.",
                    color = tokens.textMuted,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        } else {
            itemsIndexed(
                items = tracks,
                key = { idx, t -> if (isEditablePlaylist) "col_song_${t.id}" else "col_song_${idx}_${t.id}" },
            ) { idx, track ->
                if (isEditablePlaylist && onRemoveTrack != null) {
                    val isDragging = draggedIndex == idx
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart && draggedIndex == null) {
                                onRemoveTrack(track)
                                true
                            } else {
                                false
                            }
                        },
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFE11D48).copy(alpha = 0.28f))
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove from playlist",
                                        tint = Color(0xFFFCA5A5),
                                    )
                                }
                            }
                        },
                        content = {
                            CollectionCompactTrackRow(
                                index = idx + 1,
                                track = track,
                                isActive = currentTrackId == track.id,
                                isPlaying = isPlaying,
                                isLiked = track.id in likedTrackIds,
                                isPinned = track.id in pinnedTrackIds,
                                isDownloaded = track.id in downloadedTrackIds,
                                userPlaylists = userPlaylists,
                                accent = accent,
                                showDragHandle = true,
                                isDragging = isDragging,
                                onDragStart = {
                                    draggedIndex = idx
                                    dragOffsetY = 0f
                                },
                                onDragDelta = { delta ->
                                    val cur = draggedIndex ?: return@CollectionCompactTrackRow
                                    dragOffsetY += delta
                                    if (dragOffsetY > rowHeightPx * 0.65f && cur < tracks.lastIndex) {
                                        onReorderTrack?.invoke(cur, cur + 1)
                                        draggedIndex = cur + 1
                                        dragOffsetY -= rowHeightPx
                                    } else if (dragOffsetY < -rowHeightPx * 0.65f && cur > 0) {
                                        onReorderTrack?.invoke(cur, cur - 1)
                                        draggedIndex = cur - 1
                                        dragOffsetY += rowHeightPx
                                    }
                                },
                                onDragEnd = {
                                    draggedIndex = null
                                    dragOffsetY = 0f
                                },
                                onClick = { onPlayTrack(track) },
                                onToggleLike = { onToggleLike(track.id) },
                                onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                                onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                                onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                                onAddToPlaylist = onAddToPlaylist,
                                onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                                onGoToArtist = onGoToArtistTrack?.let { cb -> { cb(track) } },
                                onStartRadio = onStartTrackRadio?.let { cb -> { cb(track) } },
                                onDownload = onDownload?.let { cb -> { cb(track) } },
                                onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                                modifier = Modifier
                                    .zIndex(if (isDragging) 2f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragOffsetY else 0f
                                        shadowElevation = if (isDragging) 10f else 0f
                                    },
                            )
                        },
                    )
                } else {
                    TrackRowItem(
                        track = track,
                        isActive = currentTrackId == track.id,
                        isPlaying = isPlaying,
                        isLiked = track.id in likedTrackIds,
                        isPinned = track.id in pinnedTrackIds,
                        isDownloaded = track.id in downloadedTrackIds,
                        userPlaylists = userPlaylists,
                        accent = accent,
                        subtitleExtra = formatTrackDuration(track.durationMs).takeIf { it.isNotBlank() },
                        onClick = { onPlayTrack(track) },
                        onToggleLike = { onToggleLike(track.id) },
                        onTogglePin = onTogglePin?.let { cb -> { cb(track.id) } },
                        onAddToPlaylistTrack = onAddToPlaylist,
                        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                        onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                        onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                        onGoToArtist = onGoToArtistTrack?.let { cb -> { cb(track) } },
                        onStartRadio = onStartTrackRadio?.let { cb -> { cb(track) } },
                        onDownload = onDownload?.let { cb -> { cb(track) } },
                        onRemoveDownload = onRemoveDownload?.let { cb -> { cb(track.id) } },
                        useOverflowMenu = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionInfoContent(
    kindLabel: String,
    subtitle: String,
    description: String,
    tracks: List<Track>,
    totalDurationMs: Long,
    downloadedCount: Int,
    relatedReleases: List<YtmAlbumItem>,
    accent: Color,
    bottomPadding: Dp,
    onOpenArtist: ((String) -> Unit)?,
    onOpenRelease: (String) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    val glassCardBg = if (tokens.isLight) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.20f)
    val glassCardBorder = tokens.glassPillBorder.copy(alpha = 0.55f)
    val durationLabel = remember(totalDurationMs) { formatCollectionDuration(totalDurationMs) }
    val artistHint = remember(subtitle, tracks) { extractPrimaryArtistHint(subtitle, tracks) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = "$kindLabel details",
                color = tokens.textHeading,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        if (subtitle.isNotBlank()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(glassCardBg)
                        .border(1.dp, glassCardBorder, RoundedCornerShape(14.dp))
                        .then(
                            if (onOpenArtist != null && artistHint.isNotBlank()) {
                                Modifier.clickable { onOpenArtist(artistHint) }
                            } else {
                                Modifier
                            },
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (kindLabel == "Album" || kindLabel == "Single") "Artist" else "Creator",
                        color = tokens.textMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = subtitle,
                            color = tokens.textHeading,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (onOpenArtist != null && artistHint.isNotBlank()) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Open artist",
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        if (description.isNotBlank()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(glassCardBg)
                        .border(1.dp, glassCardBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "About",
                        color = tokens.textMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = description,
                        color = tokens.text,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CollectionStatPill(
                    label = "Tracks",
                    value = tracks.size.toString(),
                    modifier = Modifier.weight(1f),
                )
                CollectionStatPill(
                    label = "Duration",
                    value = durationLabel.ifBlank { "—" },
                    modifier = Modifier.weight(1f),
                )
                CollectionStatPill(
                    label = "Offline",
                    value = "$downloadedCount/${tracks.size}",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (relatedReleases.isNotEmpty()) {
            item {
                Text(
                    text = "More releases",
                    color = tokens.textHeading,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(relatedReleases.chunked(2), key = { r -> "info_rel_${r.joinToString("_") { it.browseId }}" }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { release ->
                        CollectionReleaseCard(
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
private fun CollectionStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val glassCardBg = if (tokens.isLight) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.20f)
    val glassCardBorder = tokens.glassPillBorder.copy(alpha = 0.55f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(glassCardBg)
            .border(1.dp, glassCardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, color = tokens.textMuted, fontSize = 11.sp)
        Text(
            text = value,
            color = tokens.textHeading,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CollectionReleaseCard(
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

private fun extractPrimaryArtistHint(subtitle: String, tracks: List<Track>): String {
    val ignored = setOf("various artists", "youtube music", "album", "single", "ep", "playlist")
    val fromTrack = tracks.firstOrNull {
        val a = it.artist.trim().lowercase()
        a.isNotBlank() && a !in ignored
    }?.artist?.trim().orEmpty()
    if (fromTrack.isNotBlank()) return fromTrack
    return subtitle.split("·", "•", ",")
        .map { it.trim() }
        .firstOrNull {
            val lower = it.lowercase()
            lower.isNotBlank() && lower !in ignored && !it.matches(Regex("\\d{4}"))
        }.orEmpty()
}

private fun formatTrackDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val totalSec = ms / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

private fun formatCollectionDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val totalMin = (ms / 60_000L).toInt()
    val hours = totalMin / 60
    val mins = totalMin % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        totalMin > 0 -> "$totalMin min"
        else -> "< 1 min"
    }
}
