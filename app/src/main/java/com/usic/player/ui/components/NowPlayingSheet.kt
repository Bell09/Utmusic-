package com.usic.player.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
    val primaryColor = activePalette?.primary ?: fallbackPrimary
    val secondaryColor = activePalette?.secondary ?: fallbackSecondary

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

                androidx.compose.animation.AnimatedVisibility(
                    visible = innerTab != NowPlayingTab.ART,
                    enter = fadeIn(UtQuickTween) + scaleIn(initialScale = 0.7f, animationSpec = UtBounceSpring),
                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.7f),
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    IconButton(
                        onClick = { innerTab = NowPlayingTab.ART },
                        modifier = Modifier.testTag("np_close_inner_tab"),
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
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Spacer(Modifier.height(4.dp))

                            // Square artwork with pulsing glow
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 330.dp)
                                    .fillMaxWidth(0.9f)
                                    .aspectRatio(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                AlbumArtGlow(
                                    enabled = uiState.isPlaying,
                                    primaryColor = primaryColor,
                                    highlightColor = secondaryColor,
                                    motion = uiState.store.settings.backgroundMotion,
                                    modifier = Modifier.fillMaxSize(1.22f),
                                )
                                AnimatedContent(
                                    targetState = track,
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
                                            .clip(RoundedCornerShape(22.dp))
                                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                                            .clickable { innerTab = NowPlayingTab.LYRICS }
                                            .testTag("np_artwork_card"),
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AnimatedContent(
                                    targetState = track,
                                    transitionSpec = {
                                        (fadeIn(tween(240, easing = UtEasing)) + slideInHorizontally { it / 6 }) togetherWith
                                            (fadeOut(tween(150)) + slideOutHorizontally { -it / 6 })
                                    },
                                    label = "np_meta_switch",
                                ) { currentTrack ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = currentTrack.title,
                                            color = Color.White,
                                            fontSize = 23.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.4).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                        Text(
                                            text = currentTrack.artist,
                                            color = Color.White.copy(alpha = 0.72f),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                        val votes = uiState.rydVotes
                                        if (settings.rydEnabled && votes != null && !currentTrack.youtubeVideoId.isNullOrBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.testTag("np_ryd_votes"),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ThumbUp,
                                                        contentDescription = "Likes",
                                                        tint = Color.White.copy(alpha = 0.62f),
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Text(
                                                        text = formatVoteCount(votes.likes),
                                                        color = Color.White.copy(alpha = 0.62f),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ThumbDown,
                                                        contentDescription = "Dislikes",
                                                        tint = Color.White.copy(alpha = 0.62f),
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Text(
                                                        text = formatVoteCount(votes.dislikes),
                                                        color = Color.White.copy(alpha = 0.62f),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Inline pop-up lyrics directly above progress bar + timestamps + quality badge
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(0.dp),
                            ) {
                                InlinePopUpLyricBar(
                                    lyrics = uiState.lyrics,
                                    loadingLyrics = uiState.loadingLyrics,
                                    activeIndex = activeLyricIndex,
                                    syncedPosMs = syncedPosMs,
                                    onOpenLyrics = { innerTab = NowPlayingTab.LYRICS },
                                    modifier = Modifier.testTag("np_inline_lyrics_strip"),
                                )
                                UsicProgressBar(
                                    progress = progress,
                                    style = uiState.store.settings.progressBarStyle,
                                    accent = accent,
                                    isPlaying = uiState.isPlaying,
                                    onSeek = onSeekFraction,
                                    onScrubChange = { scrubFraction = it },
                                    modifier = Modifier.testTag("np_progress_bar"),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = formatTime(effectivePosMs),
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Headphones,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.6f),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = track.qualityLabel,
                                            color = Color.White.copy(alpha = 0.6f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Text(
                                        text = "-${formatTime((durMs - effectivePosMs).coerceAtLeast(0L))}",
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            // 5-control transport row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 18.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val likeTint by animateColorAsState(
                                    targetValue = if (isLiked) accent else Color.White.copy(0.85f),
                                    animationSpec = UtColorTween,
                                    label = "np_like_tint",
                                )
                                IconButton(
                                    onClick = { onToggleLike(track.id) },
                                    modifier = Modifier.testTag("np_like_button"),
                                ) {
                                    AnimatedContent(
                                        targetState = isLiked,
                                        transitionSpec = {
                                            (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.65f, animationSpec = UtBounceSpring)) togetherWith
                                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.65f))
                                        },
                                        label = "np_like_morph",
                                    ) { liked ->
                                        Icon(
                                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = stringResource(if (liked) R.string.cd_unlike else R.string.cd_like),
                                            tint = likeTint,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onPrev,
                                    modifier = Modifier.testTag("np_prev_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = stringResource(R.string.cd_prev),
                                        tint = Color.White,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    accent.copy(alpha = if (uiState.isPlaying) 0.16f else 0.08f),
                                                    Color.White.copy(alpha = 0.06f),
                                                ),
                                            ),
                                        )
                                        .border(
                                            width = 1.5.dp,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    accent.copy(alpha = 0.92f),
                                                    secondaryColor.copy(alpha = 0.72f),
                                                ),
                                            ),
                                            shape = CircleShape,
                                        )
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
                                            (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.72f, animationSpec = UtBounceSpring)) togetherWith
                                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.72f))
                                        },
                                        label = "np_play_morph",
                                    ) { state ->
                                        when (state) {
                                            2 -> CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.5.dp,
                                                modifier = Modifier.size(28.dp),
                                            )
                                            1 -> Icon(
                                                imageVector = Icons.Rounded.Pause,
                                                contentDescription = stringResource(R.string.cd_pause),
                                                tint = Color.White.copy(alpha = 0.92f),
                                                modifier = Modifier.size(38.dp),
                                            )
                                            else -> Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = stringResource(R.string.cd_play),
                                                tint = Color.White.copy(alpha = 0.92f),
                                                modifier = Modifier.size(38.dp),
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = onNext,
                                    modifier = Modifier.testTag("np_next_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = stringResource(R.string.cd_next),
                                        tint = Color.White,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }

                                val repeatTint by animateColorAsState(
                                    targetValue = if (uiState.repeat == RepeatMode.OFF) Color.White.copy(0.55f) else accent,
                                    animationSpec = UtColorTween,
                                    label = "np_repeat_tint",
                                )
                                IconButton(
                                    onClick = onCycleRepeat,
                                    modifier = Modifier.testTag("np_repeat_button"),
                                ) {
                                    AnimatedContent(
                                        targetState = uiState.repeat,
                                        transitionSpec = {
                                            (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.7f, animationSpec = UtBounceSpring)) togetherWith
                                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.7f))
                                        },
                                        label = "np_repeat_morph",
                                    ) { mode ->
                                        Icon(
                                            imageVector = if (mode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.AllInclusive,
                                            contentDescription = stringResource(R.string.cd_repeat),
                                            tint = repeatTint,
                                            modifier = Modifier.size(26.dp),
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

            // Transparent floating bottom dock: [Aa] [Tune]   [Queue]   [+] [...]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                val lyricsActive = innerTab == NowPlayingTab.LYRICS
                val lyricsBg by animateColorAsState(
                    targetValue = if (lyricsActive) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                    animationSpec = UtColorTween,
                    label = "np_dock_lyrics_bg",
                )
                val lyricsBorder by animateColorAsState(
                    targetValue = if (lyricsActive) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f),
                    animationSpec = UtColorTween,
                    label = "np_dock_lyrics_border",
                )

                val eqActive = uiState.store.eq.enabled
                val eqBg by animateColorAsState(
                    targetValue = if (eqActive) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                    animationSpec = UtColorTween,
                    label = "np_dock_eq_bg",
                )
                val eqBorder by animateColorAsState(
                    targetValue = if (eqActive) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f),
                    animationSpec = UtColorTween,
                    label = "np_dock_eq_border",
                )
                val eqTint by animateColorAsState(
                    targetValue = if (eqActive) accent else Color.White.copy(alpha = 0.88f),
                    animationSpec = UtColorTween,
                    label = "np_dock_eq_tint",
                )

                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(lyricsBg)
                            .border(1.dp, lyricsBorder, CircleShape)
                            .clickable {
                                innerTab = if (innerTab == NowPlayingTab.LYRICS) NowPlayingTab.ART else NowPlayingTab.LYRICS
                            }
                            .testTag("np_dock_lyrics_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Aa",
                            color = if (lyricsActive) accent else Color.White.copy(alpha = 0.90f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(eqBg)
                            .border(1.dp, eqBorder, CircleShape)
                            .clickable(onClick = onOpenEq)
                            .testTag("np_dock_eq_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Equalizer",
                            tint = eqTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                val queueDockTint by animateColorAsState(
                    targetValue = if (innerTab == NowPlayingTab.QUEUE) accent else Color.White.copy(alpha = 0.72f),
                    animationSpec = UtColorTween,
                    label = "np_dock_queue_tint",
                )
                IconButton(
                    onClick = { innerTab = if (innerTab == NowPlayingTab.QUEUE) NowPlayingTab.ART else NowPlayingTab.QUEUE },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .testTag("np_dock_queue_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = stringResource(R.string.cd_queue),
                        tint = queueDockTint,
                        modifier = Modifier.size(23.dp),
                    )
                }

                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .clickable { showAddPlaylistMenu = true }
                                .testTag("np_dock_add_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add to playlist",
                                tint = Color.White.copy(alpha = 0.88f),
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

                    Box {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .clickable { showMoreMenu = true }
                                .testTag("np_dock_more_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = stringResource(R.string.cd_more),
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(22.dp),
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
                        itemsIndexed(lyrics, key = { idx, l -> "lyr_${idx}_${l.startMs}" }) { idx, line ->
                            val isActive = idx == activeIndex
                            val translated = translations.getOrNull(idx)?.trim()
                                ?.takeIf { it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true) }
                            val romanized = romanizations.getOrNull(idx)?.trim()
                                ?.takeIf { it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true) && it != translated }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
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
                                            color = Color.White.copy(alpha = if (idx < activeIndex) 0.42f else 0.56f),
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
            Text("Up next · ${queue.size}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
            itemsIndexed(queue, key = { idx, t -> "q_${idx}_${t.id}" }) { idx, track ->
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
