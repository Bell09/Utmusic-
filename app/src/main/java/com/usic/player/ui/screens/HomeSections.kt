package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.usic.player.ui.components.ExplicitBadge
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.DownloadedBadge
import com.usic.player.ui.components.EqBarsAlignment
import com.usic.player.ui.components.PlayingEqBars
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.TrackOverflowMenuButton
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.staggeredEntrance
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HOME_VIEW_PLAY_REGEX = Regex("""(?i)\b\d+(?:[.,]\d+)?\s*[KMBT]?\s*(?:views?|plays?)\b""")

private fun cleanHomeSubtitle(raw: String): String =
    raw.split("•")
        .map { it.trim() }
        .filter { it.isNotEmpty() && !HOME_VIEW_PLAY_REGEX.containsMatchIn(it) }
        .joinToString(" • ")

/** Data item for the Albums & singles horizontal shelf. */
sealed interface HomeReleaseItem {
    val key: String
    val title: String
    val subtitle: String
    val artworkUrl: String?
    val accentHex: String
    val accentSecondaryHex: String

    data class Album(
        val browseId: String,
        override val title: String,
        override val subtitle: String,
        override val artworkUrl: String?,
        override val accentHex: String = "#38bdf8",
        override val accentSecondaryHex: String = "#4f46e5",
    ) : HomeReleaseItem {
        override val key: String = "al_$browseId"
    }

    data class PlaylistRelease(
        val playlist: Playlist,
        override val title: String,
        override val subtitle: String,
        override val artworkUrl: String?,
        override val accentHex: String,
        override val accentSecondaryHex: String,
    ) : HomeReleaseItem {
        override val key: String = "pl_${playlist.id}"
    }
}

@Composable
internal fun HomeSectionTitle(
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    Text(
        text = title,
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
        modifier = modifier,
    )
}

/**
 * Speed dial: HorizontalPager (up to 3 pages) of 3×3 grids.
 * Page 1 shows 8 artwork tiles + the 9th bottom-right 5-dot die tile;
 * pages 2 and 3 show 9 full artwork tiles each (up to 26 total tracks).
 */
@Composable
internal fun HomeSpeedDialSection(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    pinnedSet: Set<String>,
    accent: Color,
    tileCorner: Dp,
    isGlass: Boolean,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onTogglePin: (String) -> Unit,
    onShuffleMix: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val pages = remember(tracks) {
        val page1Tracks = tracks.take(8)
        val page1: List<Track?> = page1Tracks.map<Track, Track?> { it } + listOf(null)
        val page2: List<Track?> = tracks.drop(8).take(9)
        val page3: List<Track?> = tracks.drop(17).take(9)
        buildList {
            add(page1)
            if (page2.isNotEmpty()) add(page2)
            if (page3.isNotEmpty()) add(page3)
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_speed_dial_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionTitle(
            title = "Speed dial",
            accent = accent,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            pageSpacing = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { pageIdx ->
            val pageSlots = pages[pageIdx]
            val gridRows = remember(pageSlots) { pageSlots.chunked(3) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                gridRows.forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEachIndexed { colIdx, track ->
                            val tileIdx = rowIdx * 3 + colIdx
                            if (track != null) {
                                val isCurrent = currentTrackId == track.id
                                CleanSpeedDialTile(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && isPlaying,
                                    isPinned = track.id in pinnedSet,
                                    accent = accent,
                                    cornerDp = tileCorner,
                                    isGlass = isGlass,
                                    onClick = { onPlayTrack(track, tracks) },
                                    onLongClick = { onTogglePin(track.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .staggeredEntrance(
                                            key = "sd_${pageIdx}_${track.id}",
                                            index = tileIdx,
                                            delayStepMs = 28L,
                                            offsetYDp = 12f,
                                            initialScale = 0.88f,
                                        ),
                                )
                            } else {
                                DieShuffleTile(
                                    cornerDp = tileCorner,
                                    accent = accent,
                                    onClick = onShuffleMix,
                                    modifier = Modifier
                                        .weight(1f)
                                        .staggeredEntrance(
                                            key = "sd_die_$pageIdx",
                                            index = tileIdx,
                                            delayStepMs = 28L,
                                            offsetYDp = 12f,
                                            initialScale = 0.88f,
                                        ),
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

        if (pages.size > 1) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .semantics {
                        contentDescription = "Speed dial page ${pagerState.currentPage + 1} of ${pages.size}"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .pointerInput(pages.size) {
                            detectTapGestures { offset ->
                                val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 0.999f)
                                val target = (fraction * pages.size).toInt().coerceIn(0, pages.size - 1)
                                scope.launch { pagerState.animateScrollToPage(target) }
                            }
                        }
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(pages.size) { idx ->
                        val selected = pagerState.currentPage == idx
                        val dotColor by animateColorAsState(
                            targetValue = if (selected) {
                                if (tokens.isLight) tokens.text else Color.White
                            } else {
                                if (tokens.isLight) tokens.textMuted.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.34f)
                            },
                            animationSpec = tween(200),
                            label = "dial_dot_c_$idx",
                        )
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CleanSpeedDialTile(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isPinned: Boolean,
    accent: Color,
    cornerDp: Dp,
    isGlass: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerDp)
    val borderWidth = if (isGlass) 0.75.dp else 0.dp
    val borderColor = if (isGlass) Color.White.copy(alpha = 0.16f) else Color.Transparent

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .tapScale(pressedScale = 0.94f)
            .clip(shape)
            .then(
                if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor, shape) else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = if (isPinned) "Unpin from Speed dial" else "Pin to Speed dial",
            )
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
                        0.0f to Color.Transparent,
                        0.50f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.82f),
                    ),
                ),
        )
        AnimatedVisibility(
            visible = isCurrent,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isPlaying) 0.30f else 0.24f)),
                contentAlignment = Alignment.Center,
            ) {
                PlayingEqBars(
                    isPlaying = isPlaying,
                    alignment = EqBarsAlignment.CENTER,
                    barWidth = 4.dp,
                    barGap = 5.5.dp,
                    maxHeight = 28.dp,
                    minHeightFraction = 0.30f,
                )
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (track.isExplicit) {
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.82f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "E",
                        color = Color.Black,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 8.sp,
                    )
                }
            }
            Text(
                text = track.title,
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 9th Speed dial tile on page 1: transparent rounded die tile with gentle idle motion and tap roll animation. */
@Composable
private fun DieShuffleTile(
    cornerDp: Dp,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val shape = RoundedCornerShape(cornerDp)
    val scope = rememberCoroutineScope()

    var dieFace by remember { mutableIntStateOf(5) }
    var isRolling by remember { mutableStateOf(false) }
    val rollRotation = remember { Animatable(0f) }
    val rollScale = remember { Animatable(1f) }
    val rollGlow = remember { Animatable(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "die_idle")
    val idleTilt by infiniteTransition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "die_idle_tilt",
    )
    val idleBreath by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "die_idle_breath",
    )
    val idlePipAlpha by infiniteTransition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "die_idle_pip_alpha",
    )

    val basePipColor = if (tokens.isLight) tokens.text else Color.White
    val baseBorderColor = if (tokens.isLight) {
        tokens.text.copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.24f)
    }
    val glowFactor = rollGlow.value.coerceIn(0f, 1f)
    val borderColor = lerp(baseBorderColor, accent.copy(alpha = 0.75f), glowFactor)
    val pipColor = lerp(
        basePipColor.copy(alpha = idlePipAlpha),
        lerp(basePipColor, accent, 0.35f),
        glowFactor,
    )
    val fillColor = if (glowFactor > 0.01f) {
        accent.copy(alpha = 0.10f * glowFactor)
    } else {
        Color.Transparent
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .tapScale(pressedScale = 0.92f)
            .clip(shape)
            .background(fillColor)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .clickable {
                onClick()
                if (!isRolling) {
                    isRolling = true
                    scope.launch {
                        val spinJob = launch {
                            rollRotation.animateTo(
                                targetValue = rollRotation.value + 360f,
                                animationSpec = spring(dampingRatio = 0.62f, stiffness = 240f),
                            )
                            rollRotation.snapTo(rollRotation.value % 360f)
                        }
                        val scaleJob = launch {
                            rollScale.animateTo(0.80f, tween(70, easing = FastOutSlowInEasing))
                            rollScale.animateTo(1.12f, tween(160, easing = FastOutSlowInEasing))
                            rollScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 360f))
                        }
                        val glowJob = launch {
                            rollGlow.animateTo(1f, tween(100))
                            rollGlow.animateTo(0f, tween(520, easing = FastOutSlowInEasing))
                        }
                        val faces = listOf(1, 2, 3, 4, 5, 6)
                        repeat(5) {
                            val candidates = faces.filter { it != dieFace }
                            dieFace = candidates.random()
                            delay(65L)
                        }
                        val finalCandidates = faces.filter { it != dieFace }
                        dieFace = finalCandidates.random()
                        spinJob.join()
                        scaleJob.join()
                        glowJob.join()
                        isRolling = false
                    }
                }
            }
            .semantics { contentDescription = "Shuffle mix" }
            .testTag("speed_dial_shuffle_mix"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize(0.70f)
                .graphicsLayer {
                    rotationZ = rollRotation.value + idleTilt
                    val combinedScale = rollScale.value * idleBreath
                    scaleX = combinedScale
                    scaleY = combinedScale
                },
        ) {
            val r = size.minDimension * 0.09f
            val inset = size.minDimension * 0.18f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val tl = Offset(inset, inset)
            val tr = Offset(size.width - inset, inset)
            val ml = Offset(inset, cy)
            val c = Offset(cx, cy)
            val mr = Offset(size.width - inset, cy)
            val bl = Offset(inset, size.height - inset)
            val br = Offset(size.width - inset, size.height - inset)

            val pips = when (dieFace) {
                1 -> listOf(c)
                2 -> listOf(tl, br)
                3 -> listOf(tl, c, br)
                4 -> listOf(tl, tr, bl, br)
                6 -> listOf(tl, tr, ml, mr, bl, br)
                else -> listOf(tl, tr, c, bl, br)
            }
            pips.forEach { pt ->
                if (glowFactor > 0.05f) {
                    drawCircle(
                        color = accent.copy(alpha = 0.28f * glowFactor),
                        radius = r * 1.75f,
                        center = pt,
                    )
                }
                drawCircle(color = pipColor, radius = r, center = pt)
            }
        }
    }
}

/**
 * Shared 4-row vertical column snapping pager used by both "Quick picks" and "Trending songs for you".
 * Shows a header with a trailing circular filled chevron pill button and peeks the next column on the right.
 */
@Composable
internal fun HomeCompactSongsPagerSection(
    title: String,
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedSet: Set<String>,
    pinnedSet: Set<String>,
    accent: Color,
    sectionTag: String,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    modifier: Modifier = Modifier,
    downloadedSet: Set<String> = emptySet(),
    userPlaylists: List<Playlist> = emptyList(),
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    rowsPerPage: Int = 4,
) {
    if (tracks.isEmpty()) return

    val tokens = LocalUsicTokens.current
    val pages = remember(tracks, rowsPerPage) { tracks.chunked(rowsPerPage.coerceAtLeast(1)) }
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(sectionTag),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            HomeSectionTitle(
                title = title,
                accent = accent,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    if (pages.size > 1) {
                        scope.launch {
                            val next = (rowState.firstVisibleItemIndex + 1) % pages.size
                            rowState.animateScrollToItem(next)
                        }
                    } else {
                        onPlayTrack(tracks.first(), tracks)
                    }
                },
                modifier = Modifier
                    .tapScale(pressedScale = 0.84f)
                    .testTag("${sectionTag}_next_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = if (pages.size > 1) "More $title" else "Play $title",
                    tint = tokens.text,
                    modifier = Modifier.size(24.dp),
                )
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
                    key = { idx, _ -> "${sectionTag}_pg_$idx" },
                    contentType = { _, _ -> "home_compact_page" },
                ) { _, columnTracks ->
                    Column(
                        modifier = Modifier.width(columnWidth),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        columnTracks.forEach { track ->
                            HomeSongRow(
                                track = track,
                                isActive = currentTrackId == track.id,
                                isPlaying = isPlaying,
                                isLiked = track.id in likedSet,
                                isPinned = track.id in pinnedSet,
                                isDownloaded = track.id in downloadedSet,
                                accent = accent,
                                userPlaylists = userPlaylists,
                                onPlay = { onPlayTrack(track, tracks) },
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
private fun HomeSongRow(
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
        label = "home_song_row_bg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (isActive) accent else tokens.text,
        animationSpec = tween(220),
        label = "home_song_row_title",
    )

    val subtitle = remember(track.artist) {
        cleanHomeSubtitle(track.artist)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tapScale(pressedScale = 0.97f)
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable(onClick = onPlay)
            .padding(start = 2.dp, end = 0.dp, top = 4.dp, bottom = 4.dp)
            .testTag("home_song_row_${track.id}"),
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
            com.usic.player.ui.components.TrackMetaLine(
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
            testTag = "home_song_menu_${track.id}",
        )
    }
}

/**
 * Your daily discover: Bold header + text-only "Play all" button,
 * large square-ish rounded cards with top-left title + subtitle overlay over artwork.
 */
@Composable
internal fun HomeDailyDiscoverSection(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tracks.isEmpty()) return

    val tokens = LocalUsicTokens.current
    val rowState = rememberLazyListState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_daily_discover_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            HomeSectionTitle(
                title = "Your daily discover",
                accent = accent,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .tapScale(pressedScale = 0.94f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPlayTrack(tracks.first(), tracks) }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("home_daily_discover_play_all"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Play all",
                    color = tokens.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(start = 12.dp, end = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = tracks,
                key = { "disc_${it.id}" },
                contentType = { "home_discover_card" },
            ) { track ->
                val isCurrent = currentTrackId == track.id
                val subtitle = remember(track.artist, track.album) {
                    val artist = cleanHomeSubtitle(track.artist)
                    val album = cleanHomeSubtitle(track.album)
                    when {
                        artist.isNotBlank() && album.isNotBlank() && album != "Single" && album != "YouTube Music" -> "$artist • $album"
                        artist.isNotBlank() -> artist
                        else -> ""
                    }
                }
                Box(
                    modifier = Modifier
                        .width(284.dp)
                        .height(276.dp)
                        .staggeredEntrance(key = "disc_${track.id}", index = 0, offsetYDp = 10f, initialScale = 0.94f)
                        .tapScale(pressedScale = 0.96f)
                        .clip(RoundedCornerShape(tokens.thumbnailCornerDp))
                        .border(
                            width = 0.75.dp,
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(tokens.thumbnailCornerDp),
                        )
                        .clickable { onPlayTrack(track, tracks) }
                        .testTag("home_discover_card_${track.id}"),
                ) {
                    TrackArtwork(
                        track = track,
                        isPlaying = false,
                        iconSize = 44.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Top scrim for legible top-left overlay text
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.72f),
                                    0.38f to Color.Black.copy(alpha = 0.28f),
                                    0.65f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.22f),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 16.dp, end = if (isCurrent) 56.dp else 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = track.title,
                            color = Color.White,
                            fontFamily = LocalAlloFontFamily.current,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (track.isExplicit) {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = 0.85f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "E",
                                        color = Color.Black,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 8.sp,
                                    )
                                }
                            }
                            Text(
                                text = subtitle,
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (isCurrent) {
                        PlayingEqBars(
                            isPlaying = isPlaying,
                            alignment = EqBarsAlignment.BOTTOM,
                            barWidth = 3.5.dp,
                            barGap = 5.dp,
                            maxHeight = 22.dp,
                            minHeightFraction = 0.28f,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 18.dp, end = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Wide 16:9 card carousel shared by "Music videos" and "Live performances".
 */
@Composable
internal fun HomeVideoCarouselSection(
    title: String,
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    accent: Color,
    sectionTag: String,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tracks.isEmpty()) return

    val tokens = LocalUsicTokens.current
    val rowState = rememberLazyListState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(sectionTag),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionTitle(
            title = title,
            accent = accent,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(start = 12.dp, end = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = tracks,
                key = { "${sectionTag}_${it.id}" },
                contentType = { "home_video_card" },
            ) { track ->
                val isCurrent = currentTrackId == track.id
                val subtitle = remember(track.artist) {
                    cleanHomeSubtitle(track.artist)
                }
                Column(
                    modifier = Modifier
                        .width(280.dp)
                        .tapScale(pressedScale = 0.96f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPlayTrack(track, tracks) }
                        .padding(bottom = 2.dp)
                        .testTag("${sectionTag}_card_${track.id}"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .staggeredEntrance(key = "${sectionTag}_${track.id}", index = 0, offsetYDp = 10f, initialScale = 0.95f)
                            .clip(RoundedCornerShape(tokens.thumbnailCornerDp))
                            .border(
                                width = 0.75.dp,
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(tokens.thumbnailCornerDp),
                            ),
                    ) {
                        TrackArtwork(
                            track = track,
                            isPlaying = false,
                            showEqBadge = false,
                            iconSize = 34.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Black.copy(alpha = 0.34f),
                                                1.0f to Color.Black.copy(alpha = 0.14f),
                                            ),
                                        ),
                                    ),
                            )
                            PlayingEqBars(
                                isPlaying = isPlaying,
                                alignment = EqBarsAlignment.BOTTOM,
                                barWidth = 4.dp,
                                barGap = 4.5.dp,
                                maxHeight = 20.dp,
                                minHeightFraction = 0.30f,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 12.dp, bottom = 10.dp),
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = track.title,
                            color = if (isCurrent) accent else tokens.text,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (track.isExplicit) {
                                ExplicitBadge()
                            }
                            Text(
                                text = subtitle,
                                color = tokens.textMuted,
                                fontSize = 12.5.sp,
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

/**
 * Albums & singles: horizontal carousel of square rounded artwork cards with title + muted subtitle below.
 */
@Composable
internal fun HomeAlbumsAndSinglesSection(
    items: List<HomeReleaseItem>,
    accent: Color,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val tokens = LocalUsicTokens.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_albums_singles_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionTitle(
            title = "Albums & singles",
            accent = accent,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(start = 12.dp, end = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = items,
                key = { it.key },
                contentType = { "home_release_card" },
            ) { item ->
                Column(
                    modifier = Modifier
                        .width(158.dp)
                        .tapScale(pressedScale = 0.95f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            when (item) {
                                is HomeReleaseItem.Album -> onOpenAlbum(item.browseId)
                                is HomeReleaseItem.PlaylistRelease -> onOpenPlaylist(item.playlist)
                            }
                        }
                        .padding(bottom = 2.dp)
                        .testTag("home_release_${item.key}"),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    ArtworkCard(
                        artworkUrl = item.artworkUrl,
                        accentHex = item.accentHex,
                        accentSecondaryHex = item.accentSecondaryHex,
                        title = item.title,
                        iconSize = 32.dp,
                        modifier = Modifier
                            .size(158.dp)
                            .staggeredEntrance(key = "rel_${item.key}", index = 0, offsetYDp = 10f, initialScale = 0.93f)
                            .clip(RoundedCornerShape(tokens.thumbnailCornerDp))
                            .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(tokens.thumbnailCornerDp)),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = item.title,
                            color = tokens.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val cleanSub = remember(item.subtitle) { cleanHomeSubtitle(item.subtitle) }
                        if (cleanSub.isNotBlank()) {
                            Text(
                                text = cleanSub,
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
}
