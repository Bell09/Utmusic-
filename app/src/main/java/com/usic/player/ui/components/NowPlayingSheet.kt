package com.usic.player.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.AppSettingsState
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricsTextSize
import com.usic.player.model.RepeatMode
import com.usic.player.model.Track
import com.usic.player.model.formatTime
import com.usic.player.ui.theme.GradientPalette
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicUiState
import kotlinx.coroutines.launch

private enum class NowPlayingTab { ART, LYRICS, QUEUE }

private const val LYRIC_LEAD_MS = 150L

@Composable
fun NowPlayingSheet(
    uiState: UsicUiState,
    accent: Color,
    activePalette: GradientPalette? = null,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onToggleLike: (String) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenEffects: () -> Unit,
    onOpenEq: () -> Unit,
    onAdjustLyricOffset: (Long) -> Unit,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onReorderQueue: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onAddTrackToPlaylist: (String, String) -> Unit = { _, _ -> },
    onCreatePlaylist: (String, String) -> Unit = { _, _ -> },
    onBlockTrack: (String) -> Unit = {},
    onBlockArtist: (String) -> Unit = {},
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val track = uiState.currentTrack ?: return
    var innerTab by remember { mutableStateOf(NowPlayingTab.ART) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showAddPlaylistMenu by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var scrubFraction by remember { mutableStateOf<Float?>(null) }

    BackHandler {
        if (innerTab != NowPlayingTab.ART) {
            innerTab = NowPlayingTab.ART
        } else {
            onCollapse()
        }
    }

    val isLiked = track.id in uiState.store.likedTrackIds
    val durMs = uiState.durationMs.coerceAtLeast(1L)
    val effectivePosMs = scrubFraction?.let { (it * durMs).toLong() } ?: uiState.positionMs
    val progress = (effectivePosMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
    // Highlight slightly early to cover the clock tick and animation time.
    val syncedPosMs = uiState.positionMs + uiState.lyricOffsetMs + LYRIC_LEAD_MS

    val activeLyricIndex = remember(uiState.lyrics, syncedPosMs) {
        if (uiState.lyrics.isEmpty()) -1
        else {
            val idx = uiState.lyrics.indexOfLast { syncedPosMs >= it.startMs }
            if (idx >= 0) idx else 0
        }
    }

    val artScale by animateFloatAsState(
        targetValue = if (uiState.isPlaying) 1.0f else 0.90f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "np_art_scale",
    )

    val tokens = LocalUsicTokens.current
    val isDark = !tokens.isLight
    val settings = uiState.store.settings
    val localView = LocalView.current
    val localContext = LocalContext.current
    val keepScreenOn = innerTab == NowPlayingTab.LYRICS && settings.lyricsKeepScreenOn
    DisposableEffect(keepScreenOn, localView) {
        val window = localContext.findActivity()?.window
        if (window != null) {
            if (keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            if (window != null && keepScreenOn) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
    val fallbackPrimary = remember(track.accent) { parseHexColor(track.accent) }
    val fallbackSecondary = remember(track.accentSecondary) { parseHexColor(track.accentSecondary, Color(0xFF4F46E5)) }
    val targetPrimary = activePalette?.primary ?: fallbackPrimary
    val targetSecondary = activePalette?.secondary ?: fallbackSecondary
    val primaryColor by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(420, easing = UtEasing),
        label = "np_primary_color",
    )
    val secondaryColor by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = tween(420, easing = UtEasing),
        label = "np_secondary_color",
    )
    val expressiveTitleColor = remember(primaryColor) {
        lerp(Color(0xFFF3EAE7), primaryColor, 0.16f)
    }
    val expressivePillColor = remember(primaryColor) {
        lerp(Color.White, primaryColor, 0.25f).copy(alpha = 0.12f)
    }
    val expressivePillBorder = remember(primaryColor) {
        lerp(Color.White, primaryColor, 0.20f).copy(alpha = 0.26f)
    }
    val expressiveOnPillColor = remember(primaryColor) {
        lerp(Color(0xFFF7F2F0), primaryColor, 0.12f)
    }
    val expressiveActiveBtnBg = remember(primaryColor) {
        lerp(Color.White, primaryColor, 0.35f).copy(alpha = 0.24f)
    }
    val expressiveActiveBtnBorder = remember(primaryColor) {
        lerp(Color.White, primaryColor, 0.28f).copy(alpha = 0.54f)
    }
    val expressiveSurfaceBtn = Color.White.copy(alpha = 0.06f)
    val expressiveSurfaceBtnBorder = Color.White.copy(alpha = 0.15f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.bg)
            .testTag("now_playing_sheet"),
    ) {
        // Exact same dynamic vibrant backdrop & palette as the main app background
        AmbientBackdrop(
            enabled = settings.ambientBackground,
            artworkUrl = if (settings.ambientFollowsArtwork) track.artworkUrl else null,
            primaryColorHex = uiState.effectiveAccentHex,
            secondaryColorHex = if (settings.ambientFollowsArtwork) track.accentSecondary else "#6366f1",
            isDark = isDark,
            motion = settings.backgroundMotion,
            emphasize = false,
            initialPalette = activePalette,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top bar with minimize chevron
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag("np_minimize_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_minimize),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f))
                        .clickable { onCollapse() },
                )

                if (innerTab == NowPlayingTab.ART) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val eqActive = uiState.store.eq.enabled
                        IconButton(
                            onClick = onOpenEq,
                            modifier = Modifier.testTag("np_dock_eq_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Equalizer",
                                tint = if (eqActive) expressivePillColor else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("np_dock_more_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = stringResource(R.string.cd_more),
                                    tint = Color.White.copy(alpha = 0.84f),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                modifier = Modifier.width(220.dp),
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (innerTab == NowPlayingTab.LYRICS) "Show artwork" else "Synced lyrics") },
                                    leadingIcon = { Icon(Icons.Rounded.Lyrics, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        innerTab = if (innerTab == NowPlayingTab.LYRICS) NowPlayingTab.ART else NowPlayingTab.LYRICS
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (uiState.shuffle) "Shuffle: On" else "Shuffle: Off") },
                                    leadingIcon = { Icon(Icons.Rounded.Shuffle, null, tint = if (uiState.shuffle) accent else Color.Unspecified) },
                                    onClick = {
                                        onToggleShuffle()
                                        showMoreMenu = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Audio effects") },
                                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenEffects()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Equalizer") },
                                    leadingIcon = { Icon(Icons.Rounded.Equalizer, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenEq()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Block this track") },
                                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onBlockTrack(track.id)
                                    },
                                    modifier = Modifier.testTag("np_block_track"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Block artist") },
                                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onBlockArtist(track.artist)
                                    },
                                    modifier = Modifier.testTag("np_block_artist"),
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = { onVolumeChange(if (uiState.volume > 0f) 0f else 0.85f) },
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.volume <= 0.01f) Icons.AutoMirrored.Rounded.VolumeMute else Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "Toggle mute",
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Slider(
                                        value = uiState.volume,
                                        onValueChange = onVolumeChange,
                                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    IconButton(
                        onClick = { innerTab = NowPlayingTab.ART },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .testTag("np_close_inner_tab"),
                    ) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.cd_close), tint = Color.White)
                    }
                }
            }

            // Inner tab area
            AnimatedContent(
                targetState = innerTab,
                transitionSpec = {
                    (fadeIn(tween(240, easing = UtEasing)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = UtEasing)) +
                        slideInVertically(initialOffsetY = { it / 28 }, animationSpec = tween(260, easing = UtEasing))) togetherWith
                        (fadeOut(tween(160, easing = UtEasing)) + scaleOut(targetScale = 0.97f))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "np_inner_tab",
            ) { tab ->
                when (tab) {
                    NowPlayingTab.ART -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 22.dp),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            // Flexible centered artwork
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 310.dp)
                                        .fillMaxWidth(0.86f)
                                        .aspectRatio(1f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AlbumArtGlow(
                                        enabled = uiState.isPlaying,
                                        primaryColor = primaryColor,
                                        highlightColor = secondaryColor,
                                        motion = uiState.store.settings.backgroundMotion,
                                        modifier = Modifier.fillMaxSize(1.2f),
                                    )
                                    AnimatedContent(
                                        targetState = track,
                                        contentKey = { it.id },
                                        transitionSpec = {
                                            (fadeIn(tween(300, easing = UtEasing)) +
                                                scaleIn(initialScale = 0.93f, animationSpec = utSpring(0.84f, 320f))) togetherWith
                                                (fadeOut(tween(200, easing = UtEasing)) + scaleOut(targetScale = 0.95f))
                                        },
                                        label = "np_art_switch",
                                    ) { currentTrack ->
                                        TrackArtwork(
                                            track = currentTrack,
                                            isPlaying = false,
                                            iconSize = 56.dp,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    scaleX = artScale
                                                    scaleY = artScale
                                                }
                                                .clip(RoundedCornerShape(24.dp))
                                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                                                .clickable { innerTab = NowPlayingTab.LYRICS }
                                                .testTag("np_artwork_card"),
                                        )
                                    }
                                }
                            }

                            // Left-aligned editorial italic serif title + artist
                            AnimatedContent(
                                targetState = track,
                                contentKey = { it.id },
                                transitionSpec = {
                                    (fadeIn(tween(240, easing = UtEasing)) + slideInHorizontally { it / 6 }) togetherWith
                                        (fadeOut(tween(150)) + slideOutHorizontally { -it / 6 })
                                },
                                label = "np_meta_switch",
                                modifier = Modifier.fillMaxWidth(),
                            ) { currentTrack ->
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.Start,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = currentTrack.title,
                                        color = expressiveTitleColor,
                                        fontFamily = FontFamily.Serif,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 32.sp,
                                        letterSpacing = (-0.6).sp,
                                        lineHeight = 36.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Start,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = currentTrack.artist,
                                            color = expressiveTitleColor.copy(alpha = 0.72f),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            letterSpacing = 0.8.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        val votes = uiState.rydVotes
                                        if (settings.rydEnabled && votes != null && !currentTrack.youtubeVideoId.isNullOrBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.testTag("np_ryd_votes"),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ThumbUp,
                                                        contentDescription = "Likes",
                                                        tint = expressiveTitleColor.copy(alpha = 0.56f),
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = formatVoteCount(votes.likes),
                                                        color = expressiveTitleColor.copy(alpha = 0.56f),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ThumbDown,
                                                        contentDescription = "Dislikes",
                                                        tint = expressiveTitleColor.copy(alpha = 0.56f),
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = formatVoteCount(votes.dislikes),
                                                        color = expressiveTitleColor.copy(alpha = 0.56f),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            // Transparent inline synced lyrics directly above the PAUSE button row
                            InlinePopUpLyricBar(
                                lyrics = uiState.lyrics,
                                loadingLyrics = uiState.loadingLyrics,
                                activeIndex = activeLyricIndex,
                                syncedPosMs = syncedPosMs,
                                onOpenLyrics = { innerTab = NowPlayingTab.LYRICS },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.Transparent)
                                    .testTag("np_inline_lyrics_strip"),
                            )

                            Spacer(Modifier.height(8.dp))

                            // Transport Row 1: Wide pill [ PAUSE / PLAY ] + Circular [ >> ]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(82.dp)
                                        .clip(CircleShape)
                                        .background(expressivePillColor)
                                        .border(1.dp, expressivePillBorder, CircleShape)
                                        .clickable { onTogglePlay() }
                                        .testTag("np_play_pause_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val btnState = when {
                                        uiState.isBuffering -> 2
                                        uiState.isPlaying -> 1
                                        else -> 0
                                    }
                                    AnimatedContent(
                                        targetState = btnState,
                                        transitionSpec = {
                                            (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.88f, animationSpec = UtBounceSpring)) togetherWith
                                                (fadeOut(tween(110)) + scaleOut(targetScale = 0.9f))
                                        },
                                        label = "np_play_morph",
                                    ) { state ->
                                        when (state) {
                                            2 -> CircularProgressIndicator(
                                                color = expressiveOnPillColor,
                                                strokeWidth = 2.6.dp,
                                                modifier = Modifier.size(28.dp),
                                            )
                                            1 -> Text(
                                                text = "PAUSE",
                                                color = expressiveOnPillColor,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = 2.6.sp,
                                            )
                                            else -> Text(
                                                text = "PLAY",
                                                color = expressiveOnPillColor,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = 2.6.sp,
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(82.dp)
                                        .clip(CircleShape)
                                        .background(expressivePillColor)
                                        .border(1.dp, expressivePillBorder, CircleShape)
                                        .clickable(onClick = onNext)
                                        .testTag("np_next_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastForward,
                                        contentDescription = stringResource(R.string.cd_next),
                                        tint = expressiveOnPillColor,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // Transport Row 2: Circular [ << ] + Wavy Progress Bar + Timestamps
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(82.dp)
                                        .clip(CircleShape)
                                        .background(expressivePillColor)
                                        .border(1.dp, expressivePillBorder, CircleShape)
                                        .clickable(onClick = onPrev)
                                        .testTag("np_prev_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastRewind,
                                        contentDescription = stringResource(R.string.cd_prev),
                                        tint = expressiveOnPillColor,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                ) {
                                    ExpressiveWaveProgressBar(
                                        progress = progress,
                                        waveColor = expressiveTitleColor.copy(alpha = 0.90f),
                                        trackColor = expressiveTitleColor.copy(alpha = 0.24f),
                                        isPlaying = uiState.isPlaying,
                                        onSeek = onSeekFraction,
                                        onScrubChange = { scrubFraction = it },
                                        modifier = Modifier.testTag("np_progress_bar"),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = formatTime(effectivePosMs),
                                            color = expressiveTitleColor.copy(alpha = 0.72f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = formatTime(durMs),
                                            color = expressiveTitleColor.copy(alpha = 0.72f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    NowPlayingTab.LYRICS -> {
                        LyricsPane(
                            lyrics = uiState.lyrics,
                            loading = uiState.loadingLyrics,
                            activeIndex = activeLyricIndex,
                            syncedPosMs = syncedPosMs,
                            durationMs = durMs,
                            offsetMs = uiState.lyricOffsetMs,
                            accent = accent,
                            onAdjustOffset = onAdjustLyricOffset,
                            onSeekFraction = onSeekFraction,
                            translations = uiState.lyricTranslations,
                            romanizations = uiState.lyricRomanizations,
                            translating = uiState.lyricsTranslating,
                            textSize = settings.lyricsTextSize,
                            autoScrollDefault = settings.lyricsAutoScroll,
                            onCycleTextSize = {
                                onUpdateSettings { s ->
                                    s.copy(
                                        lyricsTextSize = when (s.lyricsTextSize) {
                                            LyricsTextSize.SMALL -> LyricsTextSize.MEDIUM
                                            LyricsTextSize.MEDIUM -> LyricsTextSize.LARGE
                                            LyricsTextSize.LARGE -> LyricsTextSize.SMALL
                                        },
                                    )
                                }
                            },
                        )
                    }

                    NowPlayingTab.QUEUE -> {
                        QueuePane(
                            queue = uiState.queue,
                            currentTrackId = track.id,
                            isPlaying = uiState.isPlaying,
                            accent = accent,
                            onPlayTrack = { t -> onPlayTrack(t, null) },
                            onReorder = onReorderQueue,
                            onRemove = onRemoveFromQueue,
                            onClear = onClearQueue,
                        )
                    }
                }
            }

            // 5-button rounded-square action row: [Queue] [Shuffle] [Repeat] [Like] [Add to playlist]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val queueActive = innerTab == NowPlayingTab.QUEUE
                val queueBg by animateColorAsState(
                    targetValue = if (queueActive) expressiveActiveBtnBg else expressiveSurfaceBtn,
                    animationSpec = UtColorTween,
                    label = "np_act_queue_bg",
                )
                val queueBorder by animateColorAsState(
                    targetValue = if (queueActive) expressiveActiveBtnBorder else expressiveSurfaceBtnBorder,
                    animationSpec = UtColorTween,
                    label = "np_act_queue_border",
                )
                val queueTint by animateColorAsState(
                    targetValue = if (queueActive) expressiveOnPillColor else expressiveTitleColor.copy(alpha = 0.84f),
                    animationSpec = UtColorTween,
                    label = "np_act_queue_tint",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(queueBg)
                        .border(1.dp, queueBorder, RoundedCornerShape(16.dp))
                        .clickable {
                            innerTab = if (innerTab == NowPlayingTab.QUEUE) NowPlayingTab.ART else NowPlayingTab.QUEUE
                        }
                        .testTag("np_dock_queue_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = stringResource(R.string.cd_queue),
                        tint = queueTint,
                        modifier = Modifier.size(22.dp),
                    )
                }

                val shuffleBg by animateColorAsState(
                    targetValue = if (uiState.shuffle) expressiveActiveBtnBg else expressiveSurfaceBtn,
                    animationSpec = UtColorTween,
                    label = "np_act_shuffle_bg",
                )
                val shuffleBorder by animateColorAsState(
                    targetValue = if (uiState.shuffle) expressiveActiveBtnBorder else expressiveSurfaceBtnBorder,
                    animationSpec = UtColorTween,
                    label = "np_act_shuffle_border",
                )
                val shuffleTint by animateColorAsState(
                    targetValue = if (uiState.shuffle) expressiveOnPillColor else expressiveTitleColor.copy(alpha = 0.84f),
                    animationSpec = UtColorTween,
                    label = "np_act_shuffle_tint",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(shuffleBg)
                        .border(1.dp, shuffleBorder, RoundedCornerShape(16.dp))
                        .clickable(onClick = onToggleShuffle)
                        .testTag("np_shuffle_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = shuffleTint,
                        modifier = Modifier.size(22.dp),
                    )
                }

                val repeatActive = uiState.repeat != RepeatMode.OFF
                val repeatBg by animateColorAsState(
                    targetValue = if (repeatActive) expressiveActiveBtnBg else expressiveSurfaceBtn,
                    animationSpec = UtColorTween,
                    label = "np_act_repeat_bg",
                )
                val repeatBorder by animateColorAsState(
                    targetValue = if (repeatActive) expressiveActiveBtnBorder else expressiveSurfaceBtnBorder,
                    animationSpec = UtColorTween,
                    label = "np_act_repeat_border",
                )
                val repeatTint by animateColorAsState(
                    targetValue = if (repeatActive) expressiveOnPillColor else expressiveTitleColor.copy(alpha = 0.84f),
                    animationSpec = UtColorTween,
                    label = "np_act_repeat_tint",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(repeatBg)
                        .border(1.dp, repeatBorder, RoundedCornerShape(16.dp))
                        .clickable(onClick = onCycleRepeat)
                        .testTag("np_repeat_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (uiState.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = stringResource(R.string.cd_repeat),
                        tint = repeatTint,
                        modifier = Modifier.size(22.dp),
                    )
                }

                val likeBg by animateColorAsState(
                    targetValue = if (isLiked) expressiveActiveBtnBg else expressiveSurfaceBtn,
                    animationSpec = UtColorTween,
                    label = "np_act_like_bg",
                )
                val likeBorder by animateColorAsState(
                    targetValue = if (isLiked) expressiveActiveBtnBorder else expressiveSurfaceBtnBorder,
                    animationSpec = UtColorTween,
                    label = "np_act_like_border",
                )
                val likeTint by animateColorAsState(
                    targetValue = if (isLiked) expressiveOnPillColor else expressiveTitleColor.copy(alpha = 0.84f),
                    animationSpec = UtColorTween,
                    label = "np_act_like_tint",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(likeBg)
                        .border(1.dp, likeBorder, RoundedCornerShape(16.dp))
                        .clickable { onToggleLike(track.id) }
                        .testTag("np_like_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(if (isLiked) R.string.cd_unlike else R.string.cd_like),
                        tint = likeTint,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(expressiveSurfaceBtn)
                            .border(1.dp, expressiveSurfaceBtnBorder, RoundedCornerShape(16.dp))
                            .clickable { showAddPlaylistMenu = true }
                            .testTag("np_dock_add_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryAdd,
                            contentDescription = "Add to playlist",
                            tint = expressiveTitleColor.copy(alpha = 0.84f),
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = showAddPlaylistMenu,
                        onDismissRequest = { showAddPlaylistMenu = false },
                        modifier = Modifier.width(210.dp),
                    ) {
                        DropdownMenuItem(
                            text = { Text("New playlist", fontWeight = FontWeight.SemiBold, color = accent) },
                            leadingIcon = { Icon(Icons.Rounded.Add, null, tint = accent) },
                            onClick = {
                                showAddPlaylistMenu = false
                                newPlaylistName = ""
                                showNewPlaylistDialog = true
                            },
                        )
                        uiState.store.playlists.forEach { pl ->
                            val alreadyIn = track.id in pl.trackIds
                            DropdownMenuItem(
                                text = { Text(pl.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = {
                                    if (alreadyIn) Icon(Icons.Rounded.Check, null, tint = accent)
                                },
                                onClick = {
                                    showAddPlaylistMenu = false
                                    if (!alreadyIn) onAddTrackToPlaylist(pl.id, track.id)
                                },
                            )
                        }
                    }
                }
            }

            if (showNewPlaylistDialog) {
                AlertDialog(
                    onDismissRequest = { showNewPlaylistDialog = false },
                    title = { Text("New playlist") },
                    text = {
                        OutlinedTextField(
                            value = newPlaylistName,
                            onValueChange = { newPlaylistName = it },
                            label = { Text("Playlist name") },
                            singleLine = true,
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val name = newPlaylistName.trim()
                                if (name.isNotEmpty()) {
                                    onCreatePlaylist(name, "")
                                    showNewPlaylistDialog = false
                                }
                            },
                        ) {
                            Text("Create", color = accent, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showNewPlaylistDialog = false }) {
                            Text("Cancel")
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricsPane(
    lyrics: List<LyricLine>,
    loading: Boolean,
    activeIndex: Int,
    syncedPosMs: Long,
    durationMs: Long,
    offsetMs: Long,
    accent: Color,
    onAdjustOffset: (Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
    translations: List<String> = emptyList(),
    romanizations: List<String> = emptyList(),
    translating: Boolean = false,
    textSize: LyricsTextSize = LyricsTextSize.MEDIUM,
    autoScrollDefault: Boolean = true,
    onCycleTextSize: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var autoScroll by remember(autoScrollDefault) { mutableStateOf(autoScrollDefault) }
    val activeFont = when (textSize) {
        LyricsTextSize.SMALL -> 19f
        LyricsTextSize.MEDIUM -> 23f
        LyricsTextSize.LARGE -> 27f
    }
    val inactiveFont = when (textSize) {
        LyricsTextSize.SMALL -> 15f
        LyricsTextSize.MEDIUM -> 19f
        LyricsTextSize.LARGE -> 23f
    }

    LaunchedEffect(activeIndex, autoScroll) {
        if (autoScroll && activeIndex >= 0 && activeIndex < lyrics.size) {
            runCatching { listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0)) }
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            autoScroll = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Timing offset controls + font size cycle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Lyrics", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onCycleTextSize)
                            .padding(horizontal = 7.dp, vertical = 5.dp)
                            .testTag("lyrics_text_size"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Aa", color = Color.White.copy(0.85f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    if (translating) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(14.dp),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onAdjustOffset(-500L) }, modifier = Modifier.testTag("lyrics_offset_minus")) {
                        Text("-0.5s", color = Color.White.copy(0.8f), fontSize = 12.sp)
                    }
                    Text(
                        text = String.format("%+.1fs", offsetMs / 1000f),
                        color = if (offsetMs != 0L) accent else Color.White.copy(0.6f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onAdjustOffset(0L) },
                    )
                    TextButton(onClick = { onAdjustOffset(500L) }, modifier = Modifier.testTag("lyrics_offset_plus")) {
                        Text("+0.5s", color = Color.White.copy(0.8f), fontSize = 12.sp)
                    }
                }
            }

            when {
                loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                }
                lyrics.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No lyrics available for this track.", color = Color.White.copy(0.6f), fontSize = 15.sp)
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        itemsIndexed(
                            items = lyrics,
                            key = { idx, l -> "lyr_${idx}_${l.startMs}" },
                            contentType = { _, _ -> "lyric_line" },
                        ) { idx, line ->
                            val isActive = idx == activeIndex
                            val lineScale by animateFloatAsState(
                                targetValue = if (isActive) 1.03f else 1.0f,
                                animationSpec = tween(220, easing = UtEasing),
                                label = "lyric_line_scale_$idx",
                            )
                            val inactiveAlpha by animateFloatAsState(
                                targetValue = if (idx < activeIndex) 0.42f else 0.56f,
                                animationSpec = tween(220, easing = UtEasing),
                                label = "lyric_line_alpha_$idx",
                            )
                            val translated = translations.getOrNull(idx)?.trim()
                                ?.takeIf { it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true) }
                            val romanized = romanizations.getOrNull(idx)?.trim()
                                ?.takeIf { it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true) && it != translated }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = lineScale
                                        scaleY = lineScale
                                    }
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSeekFraction((line.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f))
                                        autoScroll = true
                                    }
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (isActive) {
                                        WordHighlightText(
                                            line = line,
                                            positionMs = syncedPosMs,
                                            accent = accent,
                                            fontSize = activeFont,
                                            maxLines = 4,
                                        )
                                    } else {
                                        Text(
                                            text = line.text,
                                            color = Color.White.copy(alpha = inactiveAlpha),
                                            fontSize = inactiveFont.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            lineHeight = (inactiveFont * 1.36f).sp,
                                        )
                                    }
                                    if (romanized != null) {
                                        Text(
                                            text = romanized,
                                            color = Color.White.copy(alpha = if (isActive) 0.72f else 0.38f),
                                            fontSize = (inactiveFont * 0.78f).sp,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            lineHeight = (inactiveFont * 1.06f).sp,
                                        )
                                    }
                                    if (translated != null) {
                                        Text(
                                            text = translated,
                                            color = Color.White.copy(alpha = if (isActive) 0.88f else 0.48f),
                                            fontSize = (inactiveFont * 0.9f).sp,
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                            textAlign = TextAlign.Center,
                                            lineHeight = (inactiveFont * 1.22f).sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !autoScroll && activeIndex >= 0 && lyrics.isNotEmpty(),
            enter = fadeIn(tween(220, easing = UtEasing)) +
                slideInVertically(initialOffsetY = { it }, animationSpec = utSpring(0.82f, 380f)) +
                scaleIn(initialScale = 0.88f, animationSpec = utSpring(0.82f, 380f)),
            exit = fadeOut(tween(170, easing = UtEasing)) +
                slideOutVertically(targetOffsetY = { it }, animationSpec = tween(170, easing = UtEasing)) +
                scaleOut(targetScale = 0.9f, animationSpec = tween(170, easing = UtEasing)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(accent)
                    .clickable {
                        autoScroll = true
                        scope.launch {
                            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("lyrics_resync_button"),
            ) {
                Text("Re-sync", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun InlinePopUpLyricBar(
    lyrics: List<LyricLine>,
    loadingLyrics: Boolean,
    activeIndex: Int,
    syncedPosMs: Long,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .animateContentSize(animationSpec = tween(220, easing = UtEasing))
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenLyrics)
            .padding(top = 12.dp, bottom = 0.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        AnimatedContent(
            targetState = when {
                loadingLyrics -> -2
                activeIndex in lyrics.indices -> activeIndex
                else -> -1
            },
            transitionSpec = {
                (fadeIn(tween(220, easing = UtEasing)) + slideInVertically { it / 3 }) togetherWith
                    (fadeOut(tween(150)) + slideOutVertically { -it / 3 })
            },
            label = "np_inline_lyric",
        ) { stateIdx ->
            when {
                stateIdx == -2 -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        Text(
                            text = "Loading lyrics…",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open synced lyrics",
                            tint = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                stateIdx in lyrics.indices -> {
                    val line = lyrics[stateIdx]
                    PopUpLyricLineRow(
                        line = line,
                        positionMs = syncedPosMs,
                    )
                }
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        Text(
                            text = "Synced lyrics",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open synced lyrics",
                            tint = Color.White.copy(alpha = 0.48f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PopUpLyricLineRow(
    line: LyricLine,
    positionMs: Long,
) {
    val scrollState = rememberScrollState()
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    val wordX = remember(line) { IntArray(line.words.size) { -1 } }
    val wordW = remember(line) { IntArray(line.words.size) { 0 } }

    val activeWordIdx = remember(line, positionMs) {
        line.words.indexOfFirst { positionMs in it.startMs..it.endMs }
    }

    LaunchedEffect(activeWordIdx, viewportWidthPx, line) {
        if (activeWordIdx in line.words.indices && viewportWidthPx > 0 && scrollState.maxValue > 0) {
            val wx = wordX[activeWordIdx]
            val ww = wordW[activeWordIdx]
            if (wx >= 0) {
                val target = (wx - (viewportWidthPx - ww) / 2).coerceIn(0, scrollState.maxValue)
                scrollState.animateScrollTo(target, tween(240, easing = UtEasing))
            }
        } else if (activeWordIdx < 0 && scrollState.value > 0) {
            scrollState.animateScrollTo(0, tween(200, easing = UtEasing))
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (line.words.isEmpty()) {
            Text(
                text = line.text,
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(vertical = 4.dp),
            )
        } else {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .onSizeChanged { viewportWidthPx = it.width }
                    .horizontalScroll(scrollState)
                    .padding(top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                line.words.forEachIndexed { idx, w ->
                    val current = idx == activeWordIdx
                    val reached = positionMs >= w.startMs

                    val popY by animateFloatAsState(
                        targetValue = if (current) -3.5f else 0f,
                        animationSpec = spring(
                            dampingRatio = 0.56f,
                            stiffness = 900f,
                        ),
                        label = "lyric_word_y_$idx",
                    )
                    val popScale by animateFloatAsState(
                        targetValue = if (current) 1.13f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = 0.56f,
                            stiffness = 900f,
                        ),
                        label = "lyric_word_scale_$idx",
                    )
                    val wordColor by animateColorAsState(
                        targetValue = when {
                            current -> Color.White
                            reached -> Color.White.copy(alpha = 0.78f)
                            else -> Color.White.copy(alpha = 0.42f)
                        },
                        animationSpec = tween(70, easing = UtEasing),
                        label = "lyric_word_color_$idx",
                    )

                    Text(
                        text = w.text,
                        color = wordColor,
                        fontSize = 15.5.sp,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                        style = if (current) {
                            TextStyle(
                                shadow = Shadow(
                                    color = Color.White.copy(alpha = 0.32f),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 8f,
                                ),
                            )
                        } else {
                            TextStyle.Default
                        },
                        maxLines = 1,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                wordX[idx] = coords.positionInParent().x.toInt()
                                wordW[idx] = coords.size.width
                            }
                            .graphicsLayer {
                                translationY = popY.dp.toPx()
                                scaleX = popScale
                                scaleY = popScale
                                transformOrigin = TransformOrigin(0.5f, 0.8f)
                            },
                    )
                }
            }
        }

        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "Open synced lyrics",
            tint = Color.White.copy(alpha = 0.58f),
            modifier = Modifier
                .padding(top = 4.dp)
                .size(18.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordHighlightText(
    line: LyricLine,
    positionMs: Long,
    accent: Color,
    fontSize: Float,
    maxLines: Int,
) {
    if (line.words.isEmpty()) {
        Text(
            text = line.text,
            color = Color.White,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        line.words.forEachIndexed { idx, w ->
            val current = positionMs in w.startMs..w.endMs
            val reached = positionMs >= w.startMs

            val popY by animateFloatAsState(
                targetValue = if (current) -3.5f else 0f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = 520f),
                label = "pane_word_y_$idx",
            )
            val popScale by animateFloatAsState(
                targetValue = if (current) 1.12f else 1.0f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = 520f),
                label = "pane_word_scale_$idx",
            )
            val wordColor by animateColorAsState(
                targetValue = when {
                    current -> accent
                    reached -> Color.White
                    else -> Color.White.copy(alpha = 0.46f)
                },
                animationSpec = tween(140, easing = UtEasing),
                label = "pane_word_color_$idx",
            )

            Text(
                text = w.text,
                color = wordColor,
                fontSize = fontSize.sp,
                fontWeight = if (current) FontWeight.ExtraBold else FontWeight.Bold,
                modifier = Modifier.graphicsLayer {
                    translationY = popY.dp.toPx()
                    scaleX = popScale
                    scaleY = popScale
                    transformOrigin = TransformOrigin(0.5f, 0.8f)
                },
            )
        }
    }
}

@Composable
private fun QueuePane(
    queue: List<Track>,
    currentTrackId: String,
    isPlaying: Boolean,
    accent: Color,
    onPlayTrack: (Track) -> Unit,
    onReorder: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                targetState = queue.size,
                transitionSpec = {
                    (fadeIn(tween(180, easing = UtEasing)) + slideInVertically { it / 3 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically { -it / 3 })
                },
                label = "queue_count",
            ) { count ->
                Text("Up next · $count", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (queue.size > 1) {
                TextButton(onClick = onClear, modifier = Modifier.testTag("queue_clear_button")) {
                    Text("Clear", color = accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(
                items = queue,
                key = { idx, t -> "q_${idx}_${t.id}" },
                contentType = { _, _ -> "queue_track" },
            ) { idx, track ->
                val active = track.id == currentTrackId
                val qRowBg by animateColorAsState(
                    targetValue = if (active) accent.copy(alpha = 0.16f) else Color.Transparent,
                    animationSpec = UtColorTween,
                    label = "q_row_bg",
                )
                val qTitleColor by animateColorAsState(
                    targetValue = if (active) accent else Color.White,
                    animationSpec = UtColorTween,
                    label = "q_title_color",
                )
                Row(
                    modifier = Modifier
                        .animateItem()
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(qRowBg)
                        .clickable { onPlayTrack(track) }
                        .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TrackArtwork(
                        track = track,
                        isPlaying = active && isPlaying,
                        showEqBadge = true,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = qTitleColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist,
                            color = Color.White.copy(0.65f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (idx > 0) {
                        IconButton(onClick = { onReorder(idx, idx - 1) }) {
                            Icon(Icons.Rounded.ArrowUpward, "Move up", tint = Color.White.copy(0.7f), modifier = Modifier.size(18.dp))
                        }
                    }
                    if (idx < queue.lastIndex) {
                        IconButton(onClick = { onReorder(idx, idx + 1) }) {
                            Icon(Icons.Rounded.ArrowDownward, "Move down", tint = Color.White.copy(0.7f), modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = { onRemove(idx) }) {
                        Icon(Icons.Rounded.Close, "Remove from queue", tint = Color.White.copy(0.65f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private fun formatVoteCount(count: Long): String = when {
    count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format("%.1fK", count / 1_000.0)
    else -> count.toString()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
