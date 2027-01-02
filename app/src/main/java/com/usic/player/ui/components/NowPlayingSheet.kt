package com.usic.player.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.audio.CrossfadeMath
import com.usic.player.data.lyrics.sungFraction
import com.usic.player.model.AppSettingsState
import com.usic.player.model.CROSSFADE_PRESETS_MS
import com.usic.player.model.EqSettings
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.LyricsAlignment
import com.usic.player.model.LyricsTextSize
import com.usic.player.model.RepeatMode
import com.usic.player.model.Track
import com.usic.player.model.formatTime
import com.usic.player.ui.modals.InlineEqualizerPanel
import com.usic.player.ui.theme.GradientPalette
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class NowPlayingTab { ART, LYRICS, QUEUE }
private enum class InlineCenterPanel { ART, EQ, LYRICS }

// Matches half a 40ms poll tick + snappy word color transition so syllables land on the beat.
private const val LYRIC_LEAD_MS = 45L

private fun findActiveWordIndex(words: List<LyricWord>, positionMs: Long): Int {
    if (words.isEmpty()) return -1
    for (i in words.indices) {
        val w = words[i]
        val isLast = i == words.lastIndex
        if (positionMs >= w.startMs && (positionMs < w.endMs || (isLast && positionMs <= w.endMs))) {
            return i
        }
    }
    return -1
}

private fun Modifier.glowHalo(
    color: Color,
    alpha: Float = 0.18f,
    radiusDp: Dp = 22.dp,
): Modifier = drawBehind {
    if (alpha > 0.01f) {
        val r = radiusDp.toPx().coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                0f to color.copy(alpha = alpha),
                0.45f to color.copy(alpha = alpha * 0.42f),
                1f to Color.Transparent,
                center = center,
                radius = r,
            ),
            radius = r,
            center = center,
        )
    }
}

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
    onCyclePlaybackMode: (() -> Unit)? = null,
    onVolumeChange: (Float) -> Unit,
    onOpenEffects: () -> Unit,
    onOpenEq: () -> Unit,
    onAdjustLyricOffset: (Long) -> Unit,
    onRefreshLyrics: () -> Unit = {},
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onReorderQueue: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onAddTrackToPlaylist: (String, String) -> Unit = { _, _ -> },
    onCreatePlaylist: (String, String) -> Unit = { _, _ -> },
    onBlockTrack: (String) -> Unit = {},
    onBlockArtist: (String) -> Unit = {},
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit = {},
    spectrumProvider: () -> FloatArray = { FloatArray(0) },
    onUpdateEq: (EqSettings) -> Unit = {},
    externalMorphMode: Boolean = false,
    hideArtworkDuringMorph: Boolean = false,
    morphContentAlphaProvider: () -> Float = { 1f },
    morphTranslationYProvider: (() -> Float)? = null,
    onArtworkBoundsChanged: ((Rect) -> Unit)? = null,
    onArtTabActiveChanged: ((Boolean) -> Unit)? = null,
    onMorphDragStart: (() -> Unit)? = null,
    onMorphDragFraction: ((Float) -> Unit)? = null,
    onMorphDragEnd: ((dragFraction: Float, velocityY: Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val track = uiState.currentTrack ?: return
    val currentMorphDragStart by rememberUpdatedState(onMorphDragStart)
    val currentMorphDragFraction by rememberUpdatedState(onMorphDragFraction)
    val currentMorphDragEnd by rememberUpdatedState(onMorphDragEnd)
    var innerTab by remember { mutableStateOf(NowPlayingTab.ART) }
    var centerPanel by remember { mutableStateOf(InlineCenterPanel.ART) }
    val latestCenterPanel by rememberUpdatedState(centerPanel)
    var showMoreMenu by remember { mutableStateOf(false) }
    var showAddPlaylistMenu by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var showArtPeekMenu by remember { mutableStateOf(false) }
    var isArtPressed by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var scrubFraction by remember { mutableStateOf<Float?>(null) }

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val dismissThresholdPx = remember(density) { with(density) { 104.dp.toPx() } }
    val dismissOffset = remember { Animatable(0f) }
    val dismissScope = rememberCoroutineScope()
    var sheetHeightPx by remember { mutableFloatStateOf(with(density) { 800.dp.toPx() }) }
    var rootTopInRoot by remember { mutableFloatStateOf(0f) }
    var topBarBottomLocalY by remember { mutableFloatStateOf(with(density) { 120.dp.toPx() }) }
    var bottomQueueHandleTopLocalY by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var queueHandleDragPx by remember { mutableFloatStateOf(0f) }
    var isCollapsing by remember { mutableStateOf(false) }
    val dragShape = remember { RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp) }

    // Cover-art horizontal swipe-to-skip state
    val artSkipThresholdPx = remember(density) { with(density) { 76.dp.toPx() } }
    val artDragX = remember { Animatable(0f) }
    var artContainerWidthPx by remember { mutableFloatStateOf(with(density) { 290.dp.toPx() }) }
    var isSkippingArt by remember { mutableStateOf(false) }
    var pendingArtDirection by remember { mutableIntStateOf(0) } // 1 = next (swiped left), -1 = prev (swiped right)
    var artThresholdHapticFired by remember { mutableStateOf(false) }

    LaunchedEffect(track.id) {
        if (pendingArtDirection != 0) {
            delay(360L)
            pendingArtDirection = 0
        }
    }

    LaunchedEffect(innerTab, centerPanel) {
        onArtTabActiveChanged?.invoke(innerTab == NowPlayingTab.ART && centerPanel == InlineCenterPanel.ART)
    }

    val animateCollapse: (Float) -> Unit = remember(onCollapse, externalMorphMode) {
        { initialVelocity ->
            if (externalMorphMode) {
                onCollapse()
            } else if (!isCollapsing) {
                isCollapsing = true
                dismissScope.launch {
                    val target = sheetHeightPx.coerceAtLeast(dismissThresholdPx * 4f) * 1.04f
                    dismissOffset.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.90f, stiffness = 420f),
                        initialVelocity = initialVelocity.coerceIn(0f, 4500f),
                    )
                    onCollapse()
                }
            }
        }
    }

    BackHandler {
        when {
            showArtPeekMenu -> showArtPeekMenu = false
            innerTab != NowPlayingTab.ART -> innerTab = NowPlayingTab.ART
            centerPanel != InlineCenterPanel.ART -> centerPanel = InlineCenterPanel.ART
            else -> animateCollapse(0f)
        }
    }

    val isLiked = track.id in uiState.store.likedTrackIds
    val durMs = uiState.durationMs.coerceAtLeast(1L)
    val effectivePosMs = scrubFraction?.let { (it * durMs).toLong() } ?: uiState.positionMs
    val progress = (effectivePosMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
    val isTrackLoadingAtStart = uiState.isBuffering && uiState.positionMs == 0L

    val smoothedPosMs = rememberLyricsSmoothedPosition(
        rawPositionMs = uiState.positionMs,
        isPlaying = uiState.isPlaying,
        isBuffering = uiState.isBuffering,
        speed = uiState.activeFx.speed,
        durationMs = durMs,
        offsetMs = uiState.lyricOffsetMs,
        leadMs = LYRIC_LEAD_MS,
    )
    val syncedPosMs = if (isTrackLoadingAtStart) -1L else smoothedPosMs

    val activeLyricIndex = remember(uiState.lyrics, syncedPosMs, isTrackLoadingAtStart) {
        if (uiState.lyrics.isEmpty() || isTrackLoadingAtStart) -1
        else uiState.lyrics.indexOfLast { syncedPosMs >= it.startMs }
    }
    val activeLyricIndices = remember(uiState.lyrics, activeLyricIndex, syncedPosMs, isTrackLoadingAtStart) {
        if (isTrackLoadingAtStart) emptyList()
        else lyricActiveGroupIndices(uiState.lyrics, activeLyricIndex, syncedPosMs)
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
    val keepScreenOn = (innerTab == NowPlayingTab.LYRICS || centerPanel == InlineCenterPanel.LYRICS) && settings.lyricsKeepScreenOn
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
    val targetHighlight = activePalette?.highlight ?: lerp(targetPrimary, targetSecondary, 0.5f)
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
    val highlightColor by animateColorAsState(
        targetValue = targetHighlight,
        animationSpec = tween(420, easing = UtEasing),
        label = "np_highlight_color",
    )
    val expressiveTitleColor = remember(primaryColor) {
        lerp(Color(0xFFF3EAE7), primaryColor, 0.16f)
    }
    val expressiveOnPillColor = remember(primaryColor) {
        lerp(Color(0xFFFFFFFF), primaryColor, 0.14f)
    }
    val dynamicTextBrush = remember(primaryColor, secondaryColor) {
        Brush.linearGradient(
            colors = listOf(
                lerp(Color.White, primaryColor, 0.34f),
                lerp(Color(0xFFF6F2F4), secondaryColor, 0.30f),
                lerp(Color.White, primaryColor, 0.22f),
            ),
        )
    }
    val dynamicMutedTextBrush = remember(primaryColor, secondaryColor) {
        Brush.linearGradient(
            colors = listOf(
                lerp(Color.White, primaryColor, 0.38f).copy(alpha = 0.78f),
                lerp(Color(0xFFECE6EB), secondaryColor, 0.34f).copy(alpha = 0.72f),
            ),
        )
    }
    val waveGlowColors = remember(primaryColor, secondaryColor, highlightColor) {
        listOf(primaryColor, secondaryColor, highlightColor)
    }
    val waveBarPalette = remember(primaryColor, secondaryColor, highlightColor, isDark) {
        resolveExpressiveWaveBarColors(
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            highlightColor = highlightColor,
            isDarkSurface = isDark,
        )
    }
    val waveBarGradientColors = remember(waveBarPalette) {
        listOf(waveBarPalette.start, waveBarPalette.mid, waveBarPalette.tip)
    }
    val waveTrackColor = remember(primaryColor) {
        lerp(primaryColor, Color.White, 0.34f).copy(alpha = 0.24f)
    }
    val progressCircleColor = waveBarPalette.indicator
    val progressCircleTrackColor = remember(waveTrackColor) {
        waveTrackColor.copy(alpha = 0.32f)
    }

    val swipeToDismissModifier = Modifier.pointerInput(dismissThresholdPx, animateCollapse, externalMorphMode) {
        val velocityTracker = VelocityTracker()
        val maxPullUpPx = with(density) { 28.dp.toPx() }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val inSwipeZone = !isCollapsing && !showArtPeekMenu && innerTab != NowPlayingTab.QUEUE &&
                ((innerTab == NowPlayingTab.ART && latestCenterPanel == InlineCenterPanel.ART && down.position.y < bottomQueueHandleTopLocalY) ||
                    down.position.y <= topBarBottomLocalY)
            if (!inSwipeZone) return@awaitEachGesture

            var rawDragY = if (externalMorphMode) 0f else dismissOffset.value
            var dragStarted = false

            val dragStartChange = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                if (!dragStarted) {
                    dragStarted = true
                    velocityTracker.resetTracking()
                    if (externalMorphMode) currentMorphDragStart?.invoke()
                }
                rawDragY += over
                velocityTracker.addPosition(change.uptimeMillis, Offset(0f, rawDragY))
            } ?: return@awaitEachGesture

            val emitDragProgress = {
                if (externalMorphMode && currentMorphDragFraction != null) {
                    val frac = (rawDragY / (sheetHeightPx.coerceAtLeast(1f) * 0.88f)).coerceIn(-1f, 1f)
                    currentMorphDragFraction?.invoke(frac)
                } else {
                    val target = if (rawDragY >= 0f) {
                        rawDragY
                    } else {
                        -((-rawDragY) * 0.14f).coerceAtMost(maxPullUpPx)
                    }
                    dismissScope.launch {
                        dismissOffset.snapTo(target)
                    }
                }
            }
            emitDragProgress()

            val completed = verticalDrag(dragStartChange.id) { change ->
                if (isCollapsing) return@verticalDrag
                val dy = change.positionChange().y
                change.consume()
                rawDragY += dy
                // Feed cumulative offset so sheet translation never distorts fling velocity.
                velocityTracker.addPosition(change.uptimeMillis, Offset(0f, rawDragY))
                emitDragProgress()
            }

            if (isCollapsing) return@awaitEachGesture
            if (completed) {
                val velocityY = velocityTracker.calculateVelocity().y
                if (externalMorphMode && currentMorphDragEnd != null) {
                    val frac = (rawDragY / (sheetHeightPx.coerceAtLeast(1f) * 0.88f)).coerceIn(-1f, 1f)
                    currentMorphDragEnd?.invoke(frac, velocityY)
                } else if (dismissOffset.value > dismissThresholdPx || velocityY > 950f) {
                    animateCollapse(velocityY)
                } else {
                    dismissScope.launch {
                        dismissOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                            initialVelocity = velocityY.coerceIn(-2200f, 2200f),
                        )
                    }
                }
            } else {
                if (externalMorphMode && currentMorphDragEnd != null) {
                    currentMorphDragEnd?.invoke(0f, 0f)
                } else {
                    dismissScope.launch {
                        dismissOffset.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = 420f))
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootTopInRoot = coords.boundsInRoot().top
            }
            .onSizeChanged { size ->
                if (size.height > 0) sheetHeightPx = size.height.toFloat()
            }
            .then(swipeToDismissModifier),
    ) {
        // Live backdrop scrim that softens as the player is dragged away, revealing Home underneath
        if (!externalMorphMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val y = dismissOffset.value.coerceAtLeast(0f)
                        val total = sheetHeightPx.coerceAtLeast(1f)
                        val progress = (y / total).coerceIn(0f, 1f)
                        alpha = (0.48f * (1f - progress)).coerceIn(0f, 0.48f)
                    }
                    .background(Color.Black),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (externalMorphMode) {
                        translationY = morphTranslationYProvider?.invoke() ?: 0f
                    } else {
                        val raw = dismissOffset.value
                        val total = sheetHeightPx.coerceAtLeast(1f)
                        val progress = (raw.coerceAtLeast(0f) / total).coerceIn(0f, 1f)
                        val scale = if (raw >= 0f) {
                            1f - progress * 0.08f
                        } else {
                            1f + ((-raw) / total).coerceIn(0f, 0.03f) * 0.35f
                        }
                        translationY = raw
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - progress * 0.20f
                        transformOrigin = TransformOrigin(0.5f, 0.20f)
                        if (raw > 1f) {
                            shape = dragShape
                            clip = true
                        }
                    }
                }
                .background(tokens.bg)
                .testTag("now_playing_sheet"),
        ) {
            // Exact same liquid dynamic backdrop & palette as the main app background
            AmbientBackdrop(
                enabled = settings.ambientBackground,
                artworkUrl = if (settings.ambientFollowsArtwork) track.artworkUrl else null,
                primaryColorHex = uiState.effectiveAccentHex,
                secondaryColorHex = if (settings.ambientFollowsArtwork) track.accentSecondary else "#6366f1",
                isDark = isDark,
                motion = settings.backgroundMotion,
                emphasize = innerTab == NowPlayingTab.LYRICS || centerPanel == InlineCenterPanel.LYRICS,
                isPlaying = uiState.isPlaying,
                initialPalette = activePalette,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (externalMorphMode) {
                            val ca = morphContentAlphaProvider().coerceIn(0f, 1f)
                            alpha = ca
                            translationY = (1f - ca) * 26.dp.toPx()
                        }
                    }
                    .statusBarsPadding(),
            ) {
                // Top bar with minimize chevron (swipe down to minimize on Art/Lyrics, or return to Player from Queue)
                val queueTopTriggerPx = remember(density) { with(density) { 28.dp.toPx() } }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .onGloballyPositioned { coords ->
                            val shift = if (externalMorphMode) (morphTranslationYProvider?.invoke() ?: 0f) else dismissOffset.value
                            val contentShift = if (externalMorphMode) {
                                (1f - morphContentAlphaProvider().coerceIn(0f, 1f)) * with(density) { 26.dp.toPx() }
                            } else 0f
                            val localBottom = (coords.boundsInRoot().bottom - shift - contentShift) - rootTopInRoot
                            if (localBottom > 20f) topBarBottomLocalY = localBottom
                        }
                        .pointerInput(innerTab, queueTopTriggerPx) {
                            if (innerTab != NowPlayingTab.QUEUE) return@pointerInput
                            var totalDown = 0f
                            var returned = false
                            detectVerticalDragGestures(
                                onDragStart = {
                                    totalDown = 0f
                                    returned = false
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    totalDown += dragAmount
                                    if (!returned && totalDown >= queueTopTriggerPx) {
                                        returned = true
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        innerTab = NowPlayingTab.ART
                                    }
                                },
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .tapScale(pressedScale = 0.90f)
                            .graphicsLayer {
                                val p = (dismissOffset.value.coerceAtLeast(0f) / (dismissThresholdPx * 1.4f)).coerceIn(0f, 1f)
                                scaleX = 1f + p * 0.45f
                                scaleY = 1f + p * 0.22f
                                alpha = (0.28f + p * 0.56f).coerceIn(0.28f, 0.84f)
                            }
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White)
                            .clickable { animateCollapse(0f) },
                    )

                if (innerTab == NowPlayingTab.ART) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier
                                    .tapScale(pressedScale = 0.82f)
                                    .glowHalo(secondaryColor, alpha = 0.10f, radiusDp = 20.dp)
                                    .testTag("np_dock_more_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = stringResource(R.string.cd_more),
                                    tint = Color.White.copy(alpha = 0.84f),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            val glassMenuItemColors = MenuDefaults.itemColors(
                                textColor = Color.White,
                                leadingIconColor = Color.White.copy(alpha = 0.86f),
                                trailingIconColor = Color.White.copy(alpha = 0.86f),
                            )
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = Color.Black.copy(alpha = 0.44f),
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                                modifier = Modifier.width(220.dp),
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (centerPanel == InlineCenterPanel.LYRICS) "Show artwork" else "Synced lyrics") },
                                    leadingIcon = { Icon(Icons.Rounded.Lyrics, null) },
                                    colors = glassMenuItemColors,
                                    onClick = {
                                        showMoreMenu = false
                                        innerTab = NowPlayingTab.ART
                                        centerPanel = if (centerPanel == InlineCenterPanel.LYRICS) InlineCenterPanel.ART else InlineCenterPanel.LYRICS
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (uiState.shuffle) "Shuffle: On" else "Shuffle: Off") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            null,
                                            tint = if (uiState.shuffle) accent else Color.White.copy(alpha = 0.86f),
                                        )
                                    },
                                    colors = glassMenuItemColors,
                                    onClick = {
                                        onToggleShuffle()
                                        showMoreMenu = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        val rLabel = when (uiState.repeat) {
                                            RepeatMode.OFF -> "Repeat: Off"
                                            RepeatMode.ALL -> "Repeat: All"
                                            RepeatMode.ONE -> "Repeat: One"
                                        }
                                        Text(rLabel)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (uiState.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                            contentDescription = null,
                                            tint = if (uiState.repeat != RepeatMode.OFF) accent else Color.White.copy(alpha = 0.86f),
                                        )
                                    },
                                    colors = glassMenuItemColors,
                                    onClick = {
                                        onCycleRepeat()
                                        showMoreMenu = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Audio effects") },
                                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null) },
                                    colors = glassMenuItemColors,
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenEffects()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Equalizer") },
                                    leadingIcon = { Icon(Icons.Rounded.Equalizer, null) },
                                    colors = glassMenuItemColors,
                                    onClick = {
                                        showMoreMenu = false
                                        innerTab = NowPlayingTab.ART
                                        centerPanel = InlineCenterPanel.EQ
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        val label = CrossfadeMath.formatDuration(uiState.store.settings.crossfadeMs)
                                        Text("Crossfade: $label")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.GraphicEq,
                                            null,
                                            tint = if (uiState.store.settings.crossfadeMs > 0) accent else Color.White.copy(alpha = 0.86f),
                                        )
                                    },
                                    colors = glassMenuItemColors,
                                    onClick = {
                                        val curMs = uiState.store.settings.crossfadeMs
                                        val idx = CROSSFADE_PRESETS_MS.indexOfFirst { it >= curMs }
                                        val nextIdx = if (idx == -1 || CROSSFADE_PRESETS_MS[idx] == curMs) {
                                            (idx + 1).mod(CROSSFADE_PRESETS_MS.size)
                                        } else {
                                            idx
                                        }
                                        val nextMs = CROSSFADE_PRESETS_MS[nextIdx]
                                        onUpdateSettings { it.copy(crossfadeMs = nextMs) }
                                    },
                                    modifier = Modifier.testTag("np_crossfade_cycle"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Block this track") },
                                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                    colors = glassMenuItemColors,
                                    onClick = {
                                        showMoreMenu = false
                                        onBlockTrack(track.id)
                                    },
                                    modifier = Modifier.testTag("np_block_track"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Block artist") },
                                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                    colors = glassMenuItemColors,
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
                                            tint = Color.White.copy(alpha = 0.86f),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Slider(
                                        value = uiState.volume,
                                        onValueChange = onVolumeChange,
                                        colors = SliderDefaults.colors(
                                            thumbColor = accent,
                                            activeTrackColor = accent,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                } else if (innerTab == NowPlayingTab.LYRICS) {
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
                    when {
                        targetState == NowPlayingTab.QUEUE -> {
                            (fadeIn(tween(260, easing = UtEasing)) +
                                slideInVertically(initialOffsetY = { it / 3 }, animationSpec = tween(280, easing = UtEasing))) togetherWith
                                (fadeOut(tween(180, easing = UtEasing)) + scaleOut(targetScale = 0.96f))
                        }
                        initialState == NowPlayingTab.QUEUE -> {
                            (fadeIn(tween(220, easing = UtEasing)) + scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = UtEasing))) togetherWith
                                (fadeOut(tween(200, easing = UtEasing)) +
                                    slideOutVertically(targetOffsetY = { it / 3 }, animationSpec = tween(240, easing = UtEasing)))
                        }
                        else -> {
                            (fadeIn(tween(240, easing = UtEasing)) +
                                scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = UtEasing)) +
                                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = tween(260, easing = UtEasing))) togetherWith
                                (fadeOut(tween(160, easing = UtEasing)) + scaleOut(targetScale = 0.97f))
                        }
                    }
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
                                .padding(horizontal = 16.dp),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            // Swaps smoothly between (artwork + title + artist + lyrics), inline EQ, and inline synced lyrics
                            AnimatedContent(
                                targetState = centerPanel,
                                transitionSpec = {
                                    (fadeIn(tween(240, easing = UtEasing)) +
                                        scaleIn(initialScale = 0.95f, animationSpec = utSpring(0.86f, 360f))) togetherWith
                                        (fadeOut(tween(170, easing = UtEasing)) + scaleOut(targetScale = 0.96f))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                label = "np_center_panel_switch",
                            ) { activePanel ->
                                when (activePanel) {
                                    InlineCenterPanel.EQ -> {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(top = 4.dp, bottom = 6.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            InlineEqualizerPanel(
                                                eq = uiState.store.eq,
                                                isPlaying = uiState.isPlaying,
                                                spectrumProvider = spectrumProvider,
                                                accent = lerp(primaryColor, Color.White, 0.28f),
                                                secondaryColor = secondaryColor,
                                                onUpdateEq = onUpdateEq,
                                                onClose = { centerPanel = InlineCenterPanel.ART },
                                            )
                                        }
                                    }

                                    InlineCenterPanel.LYRICS -> {
                                        InlineSyncedLyricsPanel(
                                            lyrics = uiState.lyrics,
                                            loading = uiState.loadingLyrics,
                                            activeIndex = activeLyricIndex,
                                            activeIndices = activeLyricIndices,
                                            syncedPosMs = syncedPosMs,
                                            isPlaying = uiState.isPlaying,
                                            durationMs = durMs,
                                            offsetMs = uiState.lyricOffsetMs,
                                            translations = uiState.lyricTranslations,
                                            romanizations = uiState.lyricRomanizations,
                                            translating = uiState.lyricsTranslating,
                                            settings = settings,
                                            accent = accent,
                                            onAdjustOffset = onAdjustLyricOffset,
                                            onSeekFraction = onSeekFraction,
                                            onUpdateSettings = onUpdateSettings,
                                            onClose = { centerPanel = InlineCenterPanel.ART },
                                            provider = uiState.lyricsProvider,
                                            wordSynced = uiState.lyricsWordSynced,
                                            onRefreshLyrics = onRefreshLyrics,
                                            progressColor = progressCircleColor,
                                            progressTrackColor = progressCircleTrackColor,
                                            progressWaveColors = waveBarGradientColors,
                                            isDarkSurface = isDark,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(top = 2.dp, bottom = 4.dp),
                                        )
                                    }

                                    InlineCenterPanel.ART -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.Start,
                                    ) {
                                        // Flexible centered artwork with swipe-to-skip & long-press peek gestures
                                        val artPressScale by animateFloatAsState(
                                            targetValue = if (isArtPressed) 0.955f else 1f,
                                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
                                            label = "np_art_press_scale",
                                        )
                                        val swipeNextAction: (Float) -> Unit = { velocityX ->
                                            if (!isSkippingArt) {
                                                isSkippingArt = true
                                                pendingArtDirection = 1
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                dismissScope.launch {
                                                    artDragX.animateTo(
                                                        targetValue = -(artContainerWidthPx * 1.18f),
                                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 480f),
                                                        initialVelocity = velocityX.coerceIn(-4500f, 0f),
                                                    )
                                                    onNext()
                                                    artDragX.snapTo(0f)
                                                    isSkippingArt = false
                                                }
                                            }
                                        }
                                        val swipePrevAction: (Float) -> Unit = { velocityX ->
                                            if (!isSkippingArt) {
                                                isSkippingArt = true
                                                pendingArtDirection = -1
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                dismissScope.launch {
                                                    artDragX.animateTo(
                                                        targetValue = artContainerWidthPx * 1.18f,
                                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 480f),
                                                        initialVelocity = velocityX.coerceIn(0f, 4500f),
                                                    )
                                                    onPrev()
                                                    artDragX.snapTo(0f)
                                                    isSkippingArt = false
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .onSizeChanged { if (it.width > 0) artContainerWidthPx = it.width.toFloat() }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            // Directional peek badge behind artwork while dragging horizontally
                                            val currentDragX = artDragX.value
                                            val dragProgress = (abs(currentDragX) / artSkipThresholdPx.coerceAtLeast(1f)).coerceIn(0f, 1.25f)
                                            if (currentDragX > 10f) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.CenterStart)
                                                        .padding(start = 6.dp)
                                                        .graphicsLayer {
                                                            alpha = (dragProgress * 0.92f).coerceIn(0f, 1f)
                                                            val s = 0.82f + dragProgress.coerceAtMost(1f) * 0.22f
                                                            scaleX = s
                                                            scaleY = s
                                                            translationX = (dragProgress - 1f) * 10.dp.toPx()
                                                        }
                                                        .clip(RoundedCornerShape(20.dp))
                                                        .background(
                                                            if (dragProgress >= 1f) primaryColor.copy(alpha = 0.30f)
                                                            else Color.White.copy(alpha = 0.14f),
                                                        )
                                                        .border(
                                                            1.dp,
                                                            Color.White.copy(alpha = if (dragProgress >= 1f) 0.42f else 0.18f),
                                                            RoundedCornerShape(20.dp),
                                                        )
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.SkipPrevious,
                                                            contentDescription = "Previous track",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(24.dp),
                                                        )
                                                        Text(
                                                            text = "Prev",
                                                            color = Color.White.copy(alpha = 0.90f),
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                            } else if (currentDragX < -10f) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.CenterEnd)
                                                        .padding(end = 6.dp)
                                                        .graphicsLayer {
                                                            alpha = (dragProgress * 0.92f).coerceIn(0f, 1f)
                                                            val s = 0.82f + dragProgress.coerceAtMost(1f) * 0.22f
                                                            scaleX = s
                                                            scaleY = s
                                                            translationX = (1f - dragProgress) * 10.dp.toPx()
                                                        }
                                                        .clip(RoundedCornerShape(20.dp))
                                                        .background(
                                                            if (dragProgress >= 1f) primaryColor.copy(alpha = 0.30f)
                                                            else Color.White.copy(alpha = 0.14f),
                                                        )
                                                        .border(
                                                            1.dp,
                                                            Color.White.copy(alpha = if (dragProgress >= 1f) 0.42f else 0.18f),
                                                            RoundedCornerShape(20.dp),
                                                        )
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.SkipNext,
                                                            contentDescription = "Next track",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(24.dp),
                                                        )
                                                        Text(
                                                            text = "Next",
                                                            color = Color.White.copy(alpha = 0.90f),
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                            }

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
                                                    modifier = Modifier
                                                        .fillMaxSize(1.2f)
                                                        .graphicsLayer {
                                                            translationX = artDragX.value * 0.45f
                                                            alpha = (1f - (abs(artDragX.value) / artContainerWidthPx.coerceAtLeast(1f)) * 0.45f).coerceIn(0.4f, 1f)
                                                        },
                                                )
                                                AnimatedContent(
                                                    targetState = track,
                                                    contentKey = { it.id },
                                                    transitionSpec = {
                                                        if (pendingArtDirection != 0) {
                                                            val dir = pendingArtDirection
                                                            (fadeIn(tween(220, easing = UtEasing)) +
                                                                slideInHorizontally(
                                                                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
                                                                    initialOffsetX = { w -> dir * (w * 0.65f).toInt() },
                                                                ) +
                                                                scaleIn(initialScale = 0.92f, animationSpec = tween(220, easing = UtEasing))) togetherWith
                                                                (fadeOut(tween(150, easing = UtEasing)) +
                                                                    scaleOut(targetScale = 0.92f))
                                                        } else {
                                                            (fadeIn(tween(300, easing = UtEasing)) +
                                                                scaleIn(initialScale = 0.93f, animationSpec = utSpring(0.84f, 320f))) togetherWith
                                                                (fadeOut(tween(200, easing = UtEasing)) + scaleOut(targetScale = 0.95f))
                                                        }
                                                    },
                                                    label = "np_art_switch",
                                                ) { currentTrack ->
                                                    TrackArtwork(
                                                        track = currentTrack,
                                                        isPlaying = false,
                                                        iconSize = 56.dp,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .onGloballyPositioned { coords ->
                                                                if (onArtworkBoundsChanged != null && !isSkippingArt && abs(artDragX.value) < 1f && dismissOffset.value == 0f) {
                                                                    val r = coords.boundsInRoot()
                                                                    if (!r.isEmpty && r.width > 20f) onArtworkBoundsChanged(r)
                                                                }
                                                            }
                                                            .graphicsLayer {
                                                                val p = (dismissOffset.value.coerceAtLeast(0f) / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                                                val hRatio = (artDragX.value / artContainerWidthPx.coerceAtLeast(1f)).coerceIn(-1.2f, 1.2f)
                                                                val s = artScale * artPressScale * (1f - p * 0.08f) * (1f - abs(hRatio) * 0.07f)
                                                                scaleX = s
                                                                scaleY = s
                                                                translationX = artDragX.value
                                                                translationY = p * 12.dp.toPx()
                                                                rotationZ = hRatio * 8.5f
                                                                alpha = if (hideArtworkDuringMorph) 0f else (1f - abs(hRatio) * 0.28f).coerceIn(0.65f, 1f)
                                                            }
                                                            .clip(RoundedCornerShape(24.dp))
                                                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                                                            .pointerInput(artSkipThresholdPx, currentTrack.id) {
                                                                val velocityTracker = VelocityTracker()
                                                                var rawDragX = 0f
                                                                detectHorizontalDragGestures(
                                                                    onDragStart = {
                                                                        if (isSkippingArt || showArtPeekMenu) return@detectHorizontalDragGestures
                                                                        isArtPressed = false
                                                                        velocityTracker.resetTracking()
                                                                        rawDragX = artDragX.value
                                                                        artThresholdHapticFired = false
                                                                    },
                                                                    onHorizontalDrag = { change, dragAmount ->
                                                                        if (isSkippingArt || showArtPeekMenu) return@detectHorizontalDragGestures
                                                                        change.consume()
                                                                        rawDragX += dragAmount
                                                                        velocityTracker.addPosition(change.uptimeMillis, Offset(rawDragX, 0f))
                                                                        if (!artThresholdHapticFired && abs(rawDragX) >= artSkipThresholdPx) {
                                                                            artThresholdHapticFired = true
                                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        } else if (artThresholdHapticFired && abs(rawDragX) < artSkipThresholdPx * 0.85f) {
                                                                            artThresholdHapticFired = false
                                                                        }
                                                                        dismissScope.launch {
                                                                            artDragX.snapTo(rawDragX)
                                                                        }
                                                                    },
                                                                    onDragEnd = {
                                                                        if (isSkippingArt || showArtPeekMenu) return@detectHorizontalDragGestures
                                                                        val velocityX = velocityTracker.calculateVelocity().x
                                                                        when {
                                                                            artDragX.value < -artSkipThresholdPx || velocityX < -720f -> {
                                                                                swipeNextAction(velocityX)
                                                                            }
                                                                            artDragX.value > artSkipThresholdPx || velocityX > 720f -> {
                                                                                swipePrevAction(velocityX)
                                                                            }
                                                                            else -> {
                                                                                dismissScope.launch {
                                                                                    artDragX.animateTo(
                                                                                        targetValue = 0f,
                                                                                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                                                                                        initialVelocity = velocityX.coerceIn(-2400f, 2400f),
                                                                                    )
                                                                                }
                                                                            }
                                                                        }
                                                                        artThresholdHapticFired = false
                                                                    },
                                                                    onDragCancel = {
                                                                        artThresholdHapticFired = false
                                                                        if (!isSkippingArt) {
                                                                            dismissScope.launch {
                                                                                artDragX.animateTo(0f, spring(dampingRatio = 0.76f, stiffness = 420f))
                                                                            }
                                                                        }
                                                                    },
                                                                )
                                                            }
                                                            .pointerInput(currentTrack.id) {
                                                                detectTapGestures(
                                                                    onPress = {
                                                                        isArtPressed = true
                                                                        tryAwaitRelease()
                                                                        isArtPressed = false
                                                                    },
                                                                    onTap = {
                                                                        if (!isSkippingArt && abs(artDragX.value) < 6f) {
                                                                            centerPanel = InlineCenterPanel.LYRICS
                                                                        }
                                                                    },
                                                                    onLongPress = {
                                                                        if (!isSkippingArt && abs(artDragX.value) < 6f) {
                                                                            isArtPressed = false
                                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                            showArtPeekMenu = true
                                                                        }
                                                                    },
                                                                )
                                                            }
                                                            .testTag("np_artwork_card"),
                                                    )
                                                }
                                            }
                                        }

                                        // Left-aligned clean upright title + artist matching the MiniPlayer style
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
                                                    style = TextStyle(
                                                        brush = dynamicTextBrush,
                                                        fontFamily = LocalAlloFontFamily.current,
                                                        fontSize = 24.sp,
                                                        lineHeight = 28.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = (-0.2).sp,
                                                        textAlign = TextAlign.Start,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = currentTrack.artist,
                                                    style = TextStyle(
                                                        brush = dynamicMutedTextBrush,
                                                        fontFamily = LocalAlloFontFamily.current,
                                                        fontSize = 15.sp,
                                                        lineHeight = 18.sp,
                                                        fontWeight = FontWeight.Normal,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }

                                        Spacer(Modifier.height(6.dp))

                                        // Transparent inline synced lyrics directly above the PAUSE button row
                                        InlinePopUpLyricBar(
                                            lyrics = uiState.lyrics,
                                            loadingLyrics = uiState.loadingLyrics,
                                            trackLoadingAtStart = isTrackLoadingAtStart,
                                            activeIndex = activeLyricIndex,
                                            syncedPosMs = syncedPosMs,
                                            isPlaying = uiState.isPlaying,
                                            onOpenLyrics = { centerPanel = InlineCenterPanel.LYRICS },
                                            accent = accent,
                                            wordStyle = LyricsAnimationStyle.fromKey(settings.lyricsAnimationStyle),
                                            fontSizeSp = (15.5f * (settings.lyricsTextSizeSp / LYRICS_TEXT_SIZE_DEFAULT_SP))
                                                .coerceIn(13f, 20f),
                                            lineSpacing = settings.lyricsLineSpacing,
                                            showBackgroundLines = settings.lyricsShowBackgroundLines,
                                            progressColor = progressCircleColor,
                                            progressTrackColor = progressCircleTrackColor,
                                            progressWaveColors = waveBarGradientColors,
                                            isDarkSurface = isDark,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color.Transparent)
                                                .testTag("np_inline_lyrics_strip"),
                                        )
                                    }
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // Control Row 1 (matches reference screenshot):
                            // [Heart] [Add] [Shuffle] [EQ]      PLAY / PAUSE      [>>]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val likeTint by animateColorAsState(
                                    targetValue = if (isLiked) expressiveOnPillColor else expressiveTitleColor.copy(alpha = 0.78f),
                                    animationSpec = UtColorTween,
                                    label = "np_act_like_tint",
                                )
                                IconButton(
                                    onClick = { onToggleLike(track.id) },
                                    modifier = Modifier
                                        .tapScale(pressedScale = 0.80f)
                                        .glowHalo(primaryColor, alpha = if (isLiked) 0.24f else 0.10f, radiusDp = 22.dp)
                                        .testTag("np_like_button"),
                                ) {
                                    Icon(
                                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = stringResource(if (isLiked) R.string.cd_unlike else R.string.cd_like),
                                        tint = likeTint,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }

                                Box {
                                    IconButton(
                                        onClick = { showAddPlaylistMenu = true },
                                        modifier = Modifier
                                            .tapScale(pressedScale = 0.82f)
                                            .glowHalo(secondaryColor, alpha = 0.10f, radiusDp = 20.dp)
                                            .testTag("np_dock_add_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LibraryAdd,
                                            contentDescription = "Add to playlist",
                                            tint = expressiveTitleColor.copy(alpha = 0.78f),
                                            modifier = Modifier.size(23.dp),
                                        )
                                    }

                                    val glassPlaylistMenuItemColors = MenuDefaults.itemColors(
                                        textColor = Color.White,
                                        leadingIconColor = Color.White.copy(alpha = 0.86f),
                                    )
                                    DropdownMenu(
                                        expanded = showAddPlaylistMenu,
                                        onDismissRequest = { showAddPlaylistMenu = false },
                                        shape = RoundedCornerShape(18.dp),
                                        containerColor = Color.Black.copy(alpha = 0.44f),
                                        tonalElevation = 0.dp,
                                        shadowElevation = 0.dp,
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                                        modifier = Modifier.width(210.dp),
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("New playlist", fontWeight = FontWeight.SemiBold, color = accent) },
                                            leadingIcon = { Icon(Icons.Rounded.Add, null, tint = accent) },
                                            colors = glassPlaylistMenuItemColors,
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
                                                colors = glassPlaylistMenuItemColors,
                                                onClick = {
                                                    showAddPlaylistMenu = false
                                                    if (!alreadyIn) onAddTrackToPlaylist(pl.id, track.id)
                                                },
                                            )
                                        }
                                    }
                                }

                                val playbackMode = when {
                                    uiState.shuffle -> 1
                                    uiState.repeat == RepeatMode.ALL -> 2
                                    uiState.repeat == RepeatMode.ONE -> 3
                                    else -> 0
                                }
                                val modeActive = playbackMode != 0
                                val modeTint by animateColorAsState(
                                    targetValue = if (modeActive) expressiveOnPillColor else expressiveTitleColor.copy(alpha = 0.72f),
                                    animationSpec = UtColorTween,
                                    label = "np_act_mode_tint",
                                )
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (onCyclePlaybackMode != null) {
                                            onCyclePlaybackMode()
                                        } else {
                                            when {
                                                !uiState.shuffle && uiState.repeat == RepeatMode.OFF -> onToggleShuffle()
                                                uiState.shuffle -> {
                                                    onToggleShuffle()
                                                    onCycleRepeat()
                                                }
                                                else -> onCycleRepeat()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .tapScale(pressedScale = 0.82f)
                                        .glowHalo(primaryColor, alpha = if (modeActive) 0.24f else 0.10f, radiusDp = 22.dp)
                                        .testTag("np_shuffle_button"),
                                ) {
                                    AnimatedContent(
                                        targetState = playbackMode,
                                        transitionSpec = {
                                            (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.74f, animationSpec = UtBounceSpring)) togetherWith
                                                (fadeOut(tween(110)) + scaleOut(targetScale = 0.74f))
                                        },
                                        label = "np_mode_icon_morph",
                                    ) { mode ->
                                        val (modeIcon, modeDesc) = when (mode) {
                                            1 -> Icons.Rounded.Shuffle to "Shuffle on"
                                            2 -> Icons.Rounded.Repeat to "Repeat all"
                                            3 -> Icons.Rounded.RepeatOne to "Repeat one"
                                            else -> Icons.Rounded.Shuffle to "Playback mode"
                                        }
                                        Icon(
                                            imageVector = modeIcon,
                                            contentDescription = modeDesc,
                                            tint = modeTint,
                                            modifier = Modifier.size(23.dp),
                                        )
                                    }
                                }

                                val eqPanelOpen = centerPanel == InlineCenterPanel.EQ
                                val eqActive = uiState.store.eq.enabled || eqPanelOpen
                                val eqTint by animateColorAsState(
                                    targetValue = when {
                                        eqPanelOpen -> expressiveOnPillColor
                                        uiState.store.eq.enabled -> lerp(primaryColor, Color.White, 0.36f)
                                        else -> expressiveTitleColor.copy(alpha = 0.72f)
                                    },
                                    animationSpec = UtColorTween,
                                    label = "np_act_eq_tint",
                                )
                                IconButton(
                                    onClick = {
                                        centerPanel = if (eqPanelOpen) InlineCenterPanel.ART else InlineCenterPanel.EQ
                                    },
                                    modifier = Modifier
                                        .tapScale(pressedScale = 0.82f)
                                        .glowHalo(
                                            color = if (eqPanelOpen) secondaryColor else primaryColor,
                                            alpha = if (eqActive) 0.24f else 0.10f,
                                            radiusDp = 22.dp,
                                        )
                                        .testTag("np_dock_eq_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "Equalizer",
                                        tint = eqTint,
                                        modifier = Modifier.size(23.dp),
                                    )
                                }

                                // Borderless serif PLAY / PAUSE button with normalized dynamic glow
                                val playHaloAlpha by animateFloatAsState(
                                    targetValue = if (uiState.isPlaying) 0.22f else 0.14f,
                                    animationSpec = tween(260, easing = UtEasing),
                                    label = "np_play_halo_alpha",
                                )
                                val playGlowShadow = remember(primaryColor, uiState.isPlaying) {
                                    Shadow(
                                        color = lerp(primaryColor, Color.White, 0.16f).copy(alpha = if (uiState.isPlaying) 0.34f else 0.22f),
                                        offset = Offset.Zero,
                                        blurRadius = if (uiState.isPlaying) 14f else 10f,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .tapScale(pressedScale = 0.90f)
                                        .drawBehind {
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    0f to primaryColor.copy(alpha = playHaloAlpha),
                                                    0.48f to secondaryColor.copy(alpha = playHaloAlpha * 0.45f),
                                                    1f to Color.Transparent,
                                                    center = center,
                                                    radius = size.maxDimension * 0.52f,
                                                ),
                                                radius = size.maxDimension * 0.52f,
                                                center = center,
                                            )
                                        }
                                        .clip(RoundedCornerShape(12.dp))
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
                                                strokeWidth = 2.4.dp,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            1 -> Text(
                                                text = "PAUSE",
                                                style = TextStyle(
                                                    brush = dynamicTextBrush,
                                                    fontFamily = LocalAlloFontFamily.current,
                                                    fontSize = 16.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = 2.6.sp,
                                                    shadow = playGlowShadow,
                                                ),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                            else -> Text(
                                                text = "PLAY",
                                                style = TextStyle(
                                                    brush = dynamicTextBrush,
                                                    fontFamily = LocalAlloFontFamily.current,
                                                    fontSize = 16.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = 2.6.sp,
                                                    shadow = playGlowShadow,
                                                ),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = onNext,
                                    modifier = Modifier
                                        .tapScale(pressedScale = 0.80f)
                                        .glowHalo(primaryColor, alpha = 0.16f, radiusDp = 22.dp)
                                        .testTag("np_next_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastForward,
                                        contentDescription = stringResource(R.string.cd_next),
                                        tint = expressiveOnPillColor,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            // Control Row 2 (matches reference screenshot):
                            // [<<]   ●────────────────────•
                            //        0:00              3:12
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = onPrev,
                                    modifier = Modifier
                                        .tapScale(pressedScale = 0.80f)
                                        .glowHalo(primaryColor, alpha = 0.16f, radiusDp = 22.dp)
                                        .testTag("np_prev_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastRewind,
                                        contentDescription = stringResource(R.string.cd_prev),
                                        tint = expressiveOnPillColor,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                ) {
                                    ExpressiveWaveProgressBar(
                                        progress = progress,
                                        waveColor = primaryColor,
                                        trackColor = waveTrackColor,
                                        isPlaying = uiState.isPlaying,
                                        onSeek = onSeekFraction,
                                        onScrubChange = { scrubFraction = it },
                                        glowColors = waveGlowColors,
                                        isDarkSurface = isDark,
                                        modifier = Modifier.testTag("np_progress_bar"),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val timeGlowShadow = remember(primaryColor) {
                                            Shadow(
                                                color = primaryColor.copy(alpha = 0.18f),
                                                offset = Offset.Zero,
                                                blurRadius = 6f,
                                            )
                                        }
                                        Text(
                                            text = formatTime(effectivePosMs),
                                            style = TextStyle(
                                                brush = dynamicMutedTextBrush,
                                                fontFamily = LocalAlloFontFamily.current,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                shadow = timeGlowShadow,
                                            ),
                                        )
                                        Text(
                                            text = formatTime(durMs),
                                            style = TextStyle(
                                                brush = dynamicMutedTextBrush,
                                                fontFamily = LocalAlloFontFamily.current,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                shadow = timeGlowShadow,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    NowPlayingTab.LYRICS -> {
                        LyricsPane(
                            track = track,
                            lyrics = uiState.lyrics,
                            loading = uiState.loadingLyrics,
                            activeIndex = activeLyricIndex,
                            activeIndices = activeLyricIndices,
                            syncedPosMs = syncedPosMs,
                            isPlaying = uiState.isPlaying,
                            durationMs = durMs,
                            offsetMs = uiState.lyricOffsetMs,
                            accent = accent,
                            onAdjustOffset = onAdjustLyricOffset,
                            onSeekFraction = onSeekFraction,
                            translations = uiState.lyricTranslations,
                            romanizations = uiState.lyricRomanizations,
                            translating = uiState.lyricsTranslating,
                            textSize = settings.lyricsTextSize,
                            alignment = settings.lyricsAlignment,
                            provider = uiState.lyricsProvider,
                            wordSynced = uiState.lyricsWordSynced,
                            onRefreshLyrics = onRefreshLyrics,
                            onSetTextSize = { nextSize ->
                                onUpdateSettings { s ->
                                    s.copy(
                                        lyricsTextSize = nextSize,
                                        lyricsTextSizeSp = nextSize.defaultSp(),
                                    )
                                }
                            },
                            onSetAlignment = { nextAlign ->
                                onUpdateSettings { s -> s.copy(lyricsAlignment = nextAlign) }
                            },
                            wordStyle = LyricsAnimationStyle.fromKey(settings.lyricsAnimationStyle),
                            textZoom = settings.lyricsTextZoom,
                            onSetWordStyle = { st ->
                                onUpdateSettings { s -> s.copy(lyricsAnimationStyle = st.key) }
                            },
                            onSetTextZoom = { z ->
                                onUpdateSettings { s -> s.copy(lyricsTextZoom = z) }
                            },
                            textSizeSp = settings.lyricsTextSizeSp,
                            lineSpacing = settings.lyricsLineSpacing,
                            onSetTextSizeSp = { z ->
                                onUpdateSettings { s -> s.copy(lyricsTextSizeSp = z) }
                            },
                            onSetLineSpacing = { z ->
                                onUpdateSettings { s -> s.copy(lyricsLineSpacing = z) }
                            },
                            textPosition = settings.lyricsTextPosition,
                            clickToSeek = settings.lyricsClickToSeek,
                            progressiveBlur = settings.lyricsProgressiveBlur,
                            showTranslations = settings.lyricsShowTranslations,
                            backgroundLines = settings.lyricsShowBackgroundLines,
                            translationLanguage = settings.lyricsTranslationLanguage,
                            onSetTextPosition = { v -> onUpdateSettings { it.copy(lyricsTextPosition = v) } },
                            onSetClickToSeek = { v -> onUpdateSettings { it.copy(lyricsClickToSeek = v) } },
                            onSetProgressiveBlur = { v -> onUpdateSettings { it.copy(lyricsProgressiveBlur = v) } },
                            onSetShowTranslations = { v -> onUpdateSettings { it.copy(lyricsShowTranslations = v) } },
                            onSetBackgroundLines = { v -> onUpdateSettings { it.copy(lyricsShowBackgroundLines = v) } },
                            onSelectTranslationLanguage = { code ->
                                onUpdateSettings { it.copy(lyricsTranslationLanguage = code) }
                            },
                            progressColor = progressCircleColor,
                            progressTrackColor = progressCircleTrackColor,
                            progressWaveColors = waveBarGradientColors,
                            isDarkSurface = isDark,
                            onSaveLyrics = null,
                        )
                    }

                    NowPlayingTab.QUEUE -> {
                        QueuePane(
                            queue = uiState.queue,
                            autoFetchedQueueIds = uiState.autoFetchedQueueIds,
                            currentTrackId = track.id,
                            isPlaying = uiState.isPlaying,
                            accent = accent,
                            onPlayTrack = { t -> onPlayTrack(t, null) },
                            onReorder = onReorderQueue,
                            onRemove = onRemoveFromQueue,
                            onClear = onClearQueue,
                            onSwipeDownToPlayer = { innerTab = NowPlayingTab.ART },
                        )
                    }
                }
            }

            // Bottom drag pill below the player — swipe up (or tap) to reveal the Queue
            AnimatedVisibility(
                visible = innerTab == NowPlayingTab.ART && centerPanel == InlineCenterPanel.ART,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140)),
            ) {
                val queueOpenTriggerPx = remember(density) { with(density) { 26.dp.toPx() } }
                val pullProgress = ((-queueHandleDragPx) / queueOpenTriggerPx).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .onGloballyPositioned { coords ->
                            val shift = if (externalMorphMode) (morphTranslationYProvider?.invoke() ?: 0f) else dismissOffset.value
                            val contentShift = if (externalMorphMode) {
                                (1f - morphContentAlphaProvider().coerceIn(0f, 1f)) * with(density) { 26.dp.toPx() }
                            } else 0f
                            val localTop = (coords.boundsInRoot().top - shift - contentShift) - rootTopInRoot
                            if (localTop > 0f) bottomQueueHandleTopLocalY = localTop
                        }
                        .pointerInput(queueOpenTriggerPx) {
                            detectTapGestures {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                innerTab = NowPlayingTab.QUEUE
                            }
                        }
                        .pointerInput(queueOpenTriggerPx) {
                            var totalY = 0f
                            var opened = false
                            detectVerticalDragGestures(
                                onDragStart = {
                                    totalY = 0f
                                    opened = false
                                    queueHandleDragPx = 0f
                                },
                                onDragEnd = {
                                    if (!opened && totalY <= -queueOpenTriggerPx) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        innerTab = NowPlayingTab.QUEUE
                                    }
                                    queueHandleDragPx = 0f
                                },
                                onDragCancel = {
                                    queueHandleDragPx = 0f
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    totalY += dragAmount
                                    queueHandleDragPx = totalY.coerceIn(-queueOpenTriggerPx * 1.4f, 0f)
                                    if (!opened && totalY <= -queueOpenTriggerPx) {
                                        opened = true
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        innerTab = NowPlayingTab.QUEUE
                                    }
                                },
                            )
                        }
                        .testTag("np_bottom_queue_handle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationY = queueHandleDragPx * 0.35f
                                scaleX = 1f + pullProgress * 0.25f
                                alpha = (0.30f + pullProgress * 0.55f).coerceIn(0.30f, 0.85f)
                            }
                            .width(40.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(Color.White),
                    )
                }
            }

            Spacer(modifier = Modifier.navigationBarsPadding())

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

        // Long-press artwork peek quick-actions overlay
        AnimatedVisibility(
            visible = showArtPeekMenu,
            enter = fadeIn(tween(180, easing = UtEasing)),
            exit = fadeOut(tween(150, easing = UtEasing)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { showArtPeekMenu = false })
                    }
                    .testTag("np_art_peek_overlay"),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 28.dp)
                        .widthIn(max = 320.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(lerp(Color(0xFF14131A), primaryColor, 0.14f).copy(alpha = 0.94f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
                        .pointerInput(Unit) { detectTapGestures { } }
                        .padding(vertical = 12.dp),
                ) {
                    // Header: mini artwork, track info, quick like & play/pause
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(
                            track = track,
                            isPlaying = false,
                            iconSize = 20.dp,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist,
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onToggleLike(track.id) },
                            modifier = Modifier.testTag("np_peek_like"),
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (isLiked) "Unlike" else "Like",
                                tint = if (isLiked) primaryColor else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        IconButton(
                            onClick = { onTogglePlay() },
                            modifier = Modifier.testTag("np_peek_play_pause"),
                        ) {
                            Icon(
                                imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.10f)),
                    )
                    Spacer(Modifier.height(4.dp))

                    val crossfadeLabel = CrossfadeMath.formatDuration(uiState.store.settings.crossfadeMs)
                    val peekRows = listOf(
                        Triple("Add to playlist", Icons.Rounded.LibraryAdd, "np_peek_add_playlist"),
                        Triple("Equalizer", Icons.Rounded.Equalizer, "np_peek_equalizer"),
                        Triple("Crossfade: $crossfadeLabel", Icons.Rounded.GraphicEq, "np_peek_crossfade"),
                        Triple("Synced lyrics", Icons.Rounded.Lyrics, "np_peek_lyrics"),
                    )
                    peekRows.forEach { (label, icon, tag) ->
                        val activeTint = when (tag) {
                            "np_peek_equalizer" -> if (uiState.store.eq.enabled) lerp(primaryColor, Color.White, 0.25f) else Color.White
                            "np_peek_crossfade" -> if (uiState.store.settings.crossfadeMs > 0) lerp(primaryColor, Color.White, 0.25f) else Color.White
                            else -> Color.White
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clickable {
                                    when (tag) {
                                        "np_peek_add_playlist" -> {
                                            showArtPeekMenu = false
                                            showAddPlaylistMenu = true
                                        }
                                        "np_peek_equalizer" -> {
                                            showArtPeekMenu = false
                                            innerTab = NowPlayingTab.ART
                                            centerPanel = InlineCenterPanel.EQ
                                        }
                                        "np_peek_crossfade" -> {
                                            val curMs = uiState.store.settings.crossfadeMs
                                            val idx = CROSSFADE_PRESETS_MS.indexOfFirst { it >= curMs }
                                            val nextIdx = if (idx == -1 || CROSSFADE_PRESETS_MS[idx] == curMs) {
                                                (idx + 1).mod(CROSSFADE_PRESETS_MS.size)
                                            } else {
                                                idx
                                            }
                                            onUpdateSettings { it.copy(crossfadeMs = CROSSFADE_PRESETS_MS[nextIdx]) }
                                        }
                                        "np_peek_lyrics" -> {
                                            showArtPeekMenu = false
                                            innerTab = NowPlayingTab.ART
                                            centerPanel = InlineCenterPanel.LYRICS
                                        }
                                    }
                                }
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                                .testTag(tag),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = activeTint,
                                modifier = Modifier.size(21.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricsPane(
    track: Track,
    lyrics: List<LyricLine>,
    loading: Boolean,
    activeIndex: Int,
    syncedPosMs: Long,
    isPlaying: Boolean,
    durationMs: Long,
    offsetMs: Long,
    accent: Color,
    onAdjustOffset: (Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
    translations: List<String> = emptyList(),
    romanizations: List<String> = emptyList(),
    translating: Boolean = false,
    textSize: LyricsTextSize = LyricsTextSize.MEDIUM,
    alignment: LyricsAlignment = LyricsAlignment.CENTER,
    autoScrollDefault: Boolean = true,
    activeIndices: List<Int> = emptyList(),
    provider: String? = null,
    wordSynced: Boolean = false,
    onRefreshLyrics: (() -> Unit)? = null,
    onSetTextSize: (LyricsTextSize) -> Unit = {},
    onSetAlignment: (LyricsAlignment) -> Unit = {},
    wordStyle: LyricsAnimationStyle = LyricsAnimationStyle.APPLE,
    textZoom: Float = 1f,
    onSetWordStyle: (LyricsAnimationStyle) -> Unit = {},
    onSetTextZoom: (Float) -> Unit = {},
    textSizeSp: Float = LYRICS_TEXT_SIZE_DEFAULT_SP,
    lineSpacing: Float = 1.28f,
    onSetTextSizeSp: (Float) -> Unit = {},
    onSetLineSpacing: (Float) -> Unit = {},
    textPosition: String = LYRICS_TEXT_POSITION_CENTER,
    clickToSeek: Boolean = true,
    progressiveBlur: Boolean = false,
    showTranslations: Boolean = true,
    backgroundLines: Boolean = false,
    translationLanguage: String = "",
    onSetTextPosition: (String) -> Unit = {},
    onSetClickToSeek: (Boolean) -> Unit = {},
    onSetProgressiveBlur: (Boolean) -> Unit = {},
    onSetShowTranslations: (Boolean) -> Unit = {},
    onSetBackgroundLines: (Boolean) -> Unit = {},
    onSelectTranslationLanguage: (String) -> Unit = {},
    progressColor: Color = accent,
    progressTrackColor: Color = progressColor.copy(alpha = 0.30f),
    progressWaveColors: List<Color> = emptyList(),
    isDarkSurface: Boolean = true,
    onSaveLyrics: ((List<LyricLine>) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var autoScroll by remember(autoScrollDefault) { mutableStateOf(autoScrollDefault) }
    var showDisplayControls by remember { mutableStateOf(false) }
    var quoteStartIndex by remember(track.id) { mutableStateOf<Int?>(null) }
    val selection = rememberLyricsSelectionState()
    val context = LocalContext.current
    var showEditor by remember(track.id) { mutableStateOf(false) }
    val reducedMotion = rememberLyricsReducedMotion()
    val scrollShifter = rememberLyricsScrollFlip(lyrics)
    var pinchZoom by remember { mutableStateOf(1f) }
    val baseTextSizeSp = (textSizeSp * pinchZoom)
        .coerceIn(LYRICS_TEXT_SIZE_MIN_SP, LYRICS_TEXT_SIZE_MAX_SP)
    val clampedLineSpacing = lineSpacing.coerceIn(1.0f, 1.8f)
    val activeGap = remember(lyrics, activeIndex) { lyricGapForActiveLine(lyrics, activeIndex) }
    val activeGapVisible = activeGap != null && syncedPosMs in activeGap.gapStartMs..activeGap.gapEndMs
    val activeIndicesSet = remember(activeIndices, activeIndex, lyrics.size) {
        when {
            activeIndices.isNotEmpty() -> activeIndices.toSet()
            activeIndex in lyrics.indices -> setOf(activeIndex)
            else -> emptySet()
        }
    }

    val targetActiveFont = baseTextSizeSp
    val targetInactiveFont = baseTextSizeSp * 0.8f
    val activeFont by animateFloatAsState(
        targetValue = targetActiveFont,
        animationSpec = tween(180, easing = UtEasing),
        label = "lyrics_active_font",
    )
    val inactiveFont by animateFloatAsState(
        targetValue = targetInactiveFont,
        animationSpec = tween(180, easing = UtEasing),
        label = "lyrics_inactive_font",
    )

    val boxAlign = when (alignment) {
        LyricsAlignment.START -> Alignment.CenterStart
        LyricsAlignment.CENTER -> Alignment.Center
        LyricsAlignment.END -> Alignment.CenterEnd
    }
    val colAlign = when (alignment) {
        LyricsAlignment.START -> Alignment.Start
        LyricsAlignment.CENTER -> Alignment.CenterHorizontally
        LyricsAlignment.END -> Alignment.End
    }
    val textAlign = when (alignment) {
        LyricsAlignment.START -> TextAlign.Start
        LyricsAlignment.CENTER -> TextAlign.Center
        LyricsAlignment.END -> TextAlign.End
    }

    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()

    // Only pause auto-scroll on real user drags, never on programmatic auto-scroll animations.
    LaunchedEffect(isUserDragging) {
        if (isUserDragging && autoScroll) {
            autoScroll = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Timing offset controls + display options toggle ("Aa")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Lyrics", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    val toggleBg by animateColorAsState(
                        targetValue = if (showDisplayControls) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                        animationSpec = UtColorTween,
                        label = "lyrics_aa_bg",
                    )
                    val toggleBorder by animateColorAsState(
                        targetValue = if (showDisplayControls) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f),
                        animationSpec = UtColorTween,
                        label = "lyrics_aa_border",
                    )
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .tapScale(pressedScale = 0.90f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(toggleBg)
                            .border(1.dp, toggleBorder, RoundedCornerShape(10.dp))
                            .clickable { showDisplayControls = !showDisplayControls }
                            .padding(horizontal = 10.dp)
                            .testTag("lyrics_text_size"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Aa",
                            color = if (showDisplayControls) Color.White else Color.White.copy(0.86f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (lyrics.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .tapScale(pressedScale = 0.90f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                .clickable {
                                    quoteStartIndex = activeIndex.coerceIn(0, lyrics.lastIndex)
                                }
                                .padding(horizontal = 9.dp)
                                .testTag("lyrics_share_quote_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FormatQuote,
                                contentDescription = "Share lyric quote card",
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (translating) {
                        ExpressiveLoadingIndicator(
                            modifier = Modifier.size(16.dp),
                            color = accent,
                            containerColor = Color.Transparent,
                            contained = false,
                            contentDescription = "Translating lyrics",
                        )
                    } else if (!provider.isNullOrBlank()) {
                        Text(
                            text = if (wordSynced) "Word · $provider" else provider,
                            color = Color.White.copy(alpha = 0.50f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onRefreshLyrics != null && !loading) {
                        IconButton(
                            onClick = onRefreshLyrics,
                            modifier = Modifier
                                .tapScale(pressedScale = 0.86f)
                                .testTag("lyrics_refresh_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh lyrics",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    TextButton(onClick = { onAdjustOffset(-200L) }, modifier = Modifier.testTag("lyrics_offset_minus")) {
                        Text("-0.2s", color = Color.White.copy(0.8f), fontSize = 12.sp)
                    }
                    Text(
                        text = String.format("%+.1fs", offsetMs / 1000f),
                        color = if (offsetMs != 0L) accent else Color.White.copy(0.6f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onAdjustOffset(0L) },
                    )
                    TextButton(onClick = { onAdjustOffset(200L) }, modifier = Modifier.testTag("lyrics_offset_plus")) {
                        Text("+0.2s", color = Color.White.copy(0.8f), fontSize = 12.sp)
                    }
                }
            }

            // Expandable transparent font size & alignment controls bar
            AnimatedVisibility(
                visible = showDisplayControls,
                enter = expandVertically(animationSpec = tween(220, easing = UtEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = tween(180, easing = UtEasing)) + fadeOut(tween(130)),
            ) {
                Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, lerp(Color.White, accent, 0.35f).copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("lyrics_display_controls_bar"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Font size pills: S / M / L / XL
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val sizeItems = listOf(
                            LyricsTextSize.SMALL to "S",
                            LyricsTextSize.MEDIUM to "M",
                            LyricsTextSize.LARGE to "L",
                            LyricsTextSize.XLARGE to "XL",
                        )
                        sizeItems.forEach { (sizeOption, shortLabel) ->
                            val selected = abs(textSizeSp - sizeOption.defaultSp()) < 0.51f
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) accent.copy(alpha = 0.32f) else Color.Transparent,
                                animationSpec = UtColorTween,
                                label = "lyr_sz_bg_${sizeOption.name}",
                            )
                            val pillBorder by animateColorAsState(
                                targetValue = if (selected) accent.copy(alpha = 0.72f) else Color.Transparent,
                                animationSpec = UtColorTween,
                                label = "lyr_sz_bd_${sizeOption.name}",
                            )
                            val pillColor by animateColorAsState(
                                targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.66f),
                                animationSpec = UtColorTween,
                                label = "lyr_sz_fg_${sizeOption.name}",
                            )
                            Box(
                                modifier = Modifier
                                    .height(38.dp)
                                    .tapScale(pressedScale = 0.90f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(pillBg)
                                    .border(1.dp, pillBorder, RoundedCornerShape(10.dp))
                                    .clickable { onSetTextSize(sizeOption) }
                                    .padding(horizontal = 10.dp)
                                    .testTag("lyrics_size_${sizeOption.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = shortLabel,
                                    color = pillColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }

                    // Divider
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(Color.White.copy(alpha = 0.16f)),
                    )

                    // Alignment icon pills: Left / Center / Right
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val alignItems = listOf(
                            Triple(LyricsAlignment.START, Icons.AutoMirrored.Rounded.FormatAlignLeft, "Align left"),
                            Triple(LyricsAlignment.CENTER, Icons.Rounded.FormatAlignCenter, "Align center"),
                            Triple(LyricsAlignment.END, Icons.AutoMirrored.Rounded.FormatAlignRight, "Align right"),
                        )
                        alignItems.forEach { (alignOption, icon, cd) ->
                            val selected = alignment == alignOption
                            val btnBg by animateColorAsState(
                                targetValue = if (selected) accent.copy(alpha = 0.32f) else Color.Transparent,
                                animationSpec = UtColorTween,
                                label = "lyr_al_bg_${alignOption.name}",
                            )
                            val btnBorder by animateColorAsState(
                                targetValue = if (selected) accent.copy(alpha = 0.72f) else Color.Transparent,
                                animationSpec = UtColorTween,
                                label = "lyr_al_bd_${alignOption.name}",
                            )
                            val iconTint by animateColorAsState(
                                targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.64f),
                                animationSpec = UtColorTween,
                                label = "lyr_al_fg_${alignOption.name}",
                            )
                            IconButton(
                                onClick = { onSetAlignment(alignOption) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .tapScale(pressedScale = 0.86f)
                                    .testTag("lyrics_align_${alignOption.name.lowercase()}"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(btnBg)
                                        .border(1.dp, btnBorder, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = cd,
                                        tint = iconTint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                LyricsMotionControls(
                    selectedStyle = wordStyle,
                    accent = accent,
                    zoom = baseTextSizeSp / LYRICS_TEXT_SIZE_DEFAULT_SP,
                    onSelectStyle = onSetWordStyle,
                    onResetZoom = {
                        pinchZoom = 1f
                        onSetTextSizeSp(LYRICS_TEXT_SIZE_DEFAULT_SP)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                LyricsTextControls(
                    textSizeSp = textSizeSp,
                    lineSpacing = lineSpacing,
                    accent = accent,
                    onTextSizeChange = { sp ->
                        pinchZoom = 1f
                        onSetTextSizeSp(sp)
                    },
                    onLineSpacingChange = onSetLineSpacing,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                LyricsLayoutControls(
                    clickToSeek = clickToSeek,
                    progressiveBlur = progressiveBlur,
                    showTranslations = showTranslations,
                    showBackgroundLines = backgroundLines,
                    accent = accent,
                    onToggleClickToSeek = onSetClickToSeek,
                    onToggleProgressiveBlur = onSetProgressiveBlur,
                    onToggleShowTranslations = onSetShowTranslations,
                    onToggleBackgroundLines = onSetBackgroundLines,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                LyricsTranslationControl(
                    currentLanguage = translationLanguage,
                    showTranslations = showTranslations,
                    accent = accent,
                    onSelectLanguage = onSelectTranslationLanguage,
                    onToggleShow = onSetShowTranslations,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                if (onSaveLyrics != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { showEditor = true }) {
                            Text("Edit lyrics", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                }
            }

            when {
                loading && lyrics.isEmpty() -> {
                    LyricsLoadingPlaceholder(
                        textColor = Color.White,
                        alignment = alignment,
                        accent = accent,
                        lineHeight = inactiveFont.dp,
                    )
                }
                lyrics.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No lyrics available for this track.", color = Color.White.copy(0.6f), fontSize = 15.sp)
                    }
                }
                else -> {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                    ) {
                    val density = LocalDensity.current
                    val viewportHeight = maxHeight
                    val viewportHeightPx = with(density) { viewportHeight.toPx() }
                    val anchorFraction = lyricsTextPositionAnchor(textPosition)
                    val keepAliveZone = lyricsKeepAliveZoneDp(viewportHeight, baseTextSizeSp)
                    val keepAlivePx = with(density) { keepAliveZone.roundToPx() }
                    val gapInsetPx = if (lyricGapRingExpanded(activeGap, syncedPosMs)) {
                        with(density) { LyricsGapIndicatorHeight.roundToPx().toFloat() }
                    } else {
                        0f
                    }
                    val contentTopPadding = viewportHeight * anchorFraction + keepAliveZone
                    val contentBottomPadding = viewportHeight * (1f - anchorFraction) + keepAliveZone

                    LyricsAutoScrollEffect(
                        listState = listState,
                        lyrics = lyrics,
                        activeIndex = activeIndex,
                        positionMs = syncedPosMs,
                        enabled = autoScroll && !loading,
                        shifter = scrollShifter,
                        reducedMotion = reducedMotion,
                        anchorFraction = anchorFraction,
                        activeIndices = activeIndices,
                        viewportHeightPx = viewportHeightPx,
                        keepAlivePx = keepAlivePx.toFloat(),
                        gapInsetPx = gapInsetPx,
                        itemSpacingPx = with(density) { LYRICS_ITEM_SPACING.toPx() },
                    )

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .lyricsProgressiveBlur(enabled = progressiveBlur && !loading)
                            .lyricsPinchZoom(
                                enabled = !loading,
                                onZoomDelta = { delta -> pinchZoom = (pinchZoom * delta).coerceIn(0.7f, 1.8f) },
                                onPinchEnd = {
                                    onSetTextSizeSp(
                                        (textSizeSp * pinchZoom)
                                            .coerceIn(LYRICS_TEXT_SIZE_MIN_SP, LYRICS_TEXT_SIZE_MAX_SP),
                                    )
                                    pinchZoom = 1f
                                },
                            )
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val h = size.height.coerceAtLeast(1f)
                                val fadeTop = (36.dp.toPx() / h).coerceIn(0.02f, 0.16f)
                                val fadeBottom = (1f - 48.dp.toPx() / h).coerceIn(0.80f, 0.98f)
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        fadeTop to Color.Black,
                                        fadeBottom to Color.Black,
                                        1f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                            .lyricsKeepAliveViewport(keepAlivePx),
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = contentTopPadding,
                            bottom = contentBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(LYRICS_ITEM_SPACING),
                    ) {
                        if (activeIndex < 0 && activeGap != null) {
                            item(key = "lyr_intro_dots") {
                                LyricsGapIndicator(
                                    gap = activeGap,
                                    currentPositionMs = { syncedPosMs },
                                    visible = activeGapVisible && !selection.isActive,
                                    isPlaying = isPlaying,
                                    color = progressColor,
                                    trackColor = progressTrackColor,
                                    waveColors = progressWaveColors,
                                    glowEnabled = progressWaveColors.size >= 2,
                                    isDarkSurface = isDarkSurface,
                                    reducedMotion = reducedMotion,
                                    animateClose = !selection.isActive,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        itemsIndexed(
                            items = lyrics,
                            key = { idx, l -> "lyr_${idx}_${l.startMs}" },
                            contentType = { _, _ -> "lyric_line" },
                        ) { idx, line ->
                            val isActive = idx in activeIndicesSet
                            val dist = if (activeIndicesSet.isNotEmpty()) {
                                activeIndicesSet.minOf { abs(idx - it) }
                            } else 1
                            val translated = if (showTranslations) {
                                translations.getOrNull(idx)?.trim()
                                    ?.takeIf { it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true) }
                            } else null
                            val romanized = romanizations.getOrNull(idx)?.trim()
                                ?.takeIf { it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true) && it != translated }
                            val originX = when (alignment) {
                                LyricsAlignment.START -> 0f
                                LyricsAlignment.CENTER -> 0.5f
                                LyricsAlignment.END -> 1f
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (idx in selection.selected) accent.copy(alpha = 0.16f)
                                        else Color.Transparent,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .lyricsScrollFlipItem(
                                        shifter = scrollShifter,
                                        index = idx,
                                        autoScroll = autoScroll && !loading,
                                    )
                                    .lyricsLineMotion(
                                        active = isActive,
                                        distance = dist,
                                        originX = originX,
                                        label = "lyr_line_$idx",
                                    )
                                    .clip(RoundedCornerShape(10.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (clickToSeek) {
                                                onSeekFraction(
                                                    (line.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                                                )
                                                autoScroll = true
                                            }
                                        },
                                        onLongClick = {
                                            if (selection.isActive) selection.toggle(idx)
                                            else selection.enter(idx)
                                        },
                                    )
                                    .padding(vertical = 4.dp),
                                contentAlignment = boxAlign,
                            ) {
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val maxWidthPx = constraints.maxWidth
                                    val fittedActiveFont = rememberFittedLyricFontSize(
                                        text = line.text,
                                        fontSizeSp = activeFont,
                                        minFontSizeSp = activeFont * LYRICS_AUTOSIZE_MIN_RATIO,
                                        maxLines = LYRICS_AUTOSIZE_MAX_LINES,
                                        widthPx = maxWidthPx,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeightMultiplier = clampedLineSpacing,
                                        textAlign = textAlign,
                                    )
                                    val fittedInactiveFont = rememberFittedLyricFontSize(
                                        text = line.text,
                                        fontSizeSp = inactiveFont,
                                        minFontSizeSp = inactiveFont * LYRICS_AUTOSIZE_MIN_RATIO,
                                        maxLines = LYRICS_AUTOSIZE_MAX_LINES,
                                        widthPx = maxWidthPx,
                                        fontWeight = FontWeight.Bold,
                                        lineHeightMultiplier = clampedLineSpacing,
                                        textAlign = textAlign,
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = colAlign,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (isActive) {
                                            AnimatedGlyphLyrics(
                                                line = line,
                                                positionMs = syncedPosMs,
                                                accent = accent,
                                                fontSize = fittedActiveFont,
                                                alignment = alignment,
                                                style = wordStyle,
                                                maxLines = LYRICS_AUTOSIZE_MAX_LINES,
                                                lineHeightMultiplier = clampedLineSpacing,
                                                backgroundText = if (backgroundLines) line.backgroundText else null,
                                            )
                                        } else {
                                            Text(
                                                text = line.text,
                                                color = Color.White,
                                                fontSize = fittedInactiveFont.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = textAlign,
                                                lineHeight = (fittedInactiveFont * clampedLineSpacing).sp,
                                                maxLines = LYRICS_AUTOSIZE_MAX_LINES,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        if (romanized != null) {
                                            Text(
                                                text = romanized,
                                                color = Color.White.copy(alpha = if (isActive) 0.72f else 0.38f),
                                                fontSize = (inactiveFont * 0.78f).sp,
                                                fontWeight = FontWeight.Medium,
                                                textAlign = textAlign,
                                                lineHeight = (inactiveFont * 1.06f).sp,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        if (translated != null) {
                                            Text(
                                                text = translated,
                                                color = Color.White.copy(alpha = if (isActive) 0.88f else 0.48f),
                                                fontSize = (inactiveFont * 0.9f).sp,
                                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                textAlign = textAlign,
                                                lineHeight = (inactiveFont * 1.22f).sp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .lyricsTranslatingShimmer(active = translating),
                                            )
                                        }
                                        if (idx == activeIndex && activeGap != null) {
                                            LyricsGapIndicator(
                                                gap = activeGap,
                                                currentPositionMs = { syncedPosMs },
                                                visible = activeGapVisible && !selection.isActive,
                                                isPlaying = isPlaying,
                                                color = progressColor,
                                                trackColor = progressTrackColor,
                                                waveColors = progressWaveColors,
                                                glowEnabled = progressWaveColors.size >= 2,
                                                isDarkSurface = isDarkSurface,
                                                reducedMotion = reducedMotion,
                                                animateClose = !selection.isActive,
                                                modifier = Modifier.fillMaxWidth(),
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
        }

        LyricsRefreshIndicator(
            visible = loading && lyrics.isNotEmpty(),
            accent = accent,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp),
        )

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
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(accent)
                    .clickable {
                        autoScroll = true
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("lyrics_resync_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
                Text("Re-sync", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (selection.isActive) {
            LyricsSelectionBar(
                count = selection.selected.size,
                accent = accent,
                onCopy = { copyLyricsToClipboard(context, selection.selectedText(lyrics)) },
                onShare = { shareLyricsText(context, selection.selectedText(lyrics)) },
                onClose = { selection.clear() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 72.dp),
            )
        }
        if (showEditor && onSaveLyrics != null) {
            LyricsEditorDialog(
                lyrics = lyrics,
                onDismiss = { showEditor = false },
                onSave = { edited ->
                    onSaveLyrics(edited)
                    showEditor = false
                },
            )
        }
        if (quoteStartIndex != null && lyrics.isNotEmpty()) {
            LyricQuoteShareDialog(
                track = track,
                lyrics = lyrics,
                initialIndex = quoteStartIndex ?: 0,
                accent = accent,
                onDismiss = { quoteStartIndex = null },
            )
        }
    }
}

@Composable
private fun InlinePopUpLyricBar(
    lyrics: List<LyricLine>,
    loadingLyrics: Boolean,
    trackLoadingAtStart: Boolean = false,
    activeIndex: Int,
    syncedPosMs: Long,
    isPlaying: Boolean,
    onOpenLyrics: () -> Unit,
    accent: Color = Color.White,
    wordStyle: LyricsAnimationStyle = LyricsAnimationStyle.APPLE,
    fontSizeSp: Float = 15.5f,
    lineSpacing: Float = 1.28f,
    showBackgroundLines: Boolean = false,
    progressColor: Color = accent,
    progressTrackColor: Color = progressColor.copy(alpha = 0.30f),
    progressWaveColors: List<Color> = emptyList(),
    isDarkSurface: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberLyricsReducedMotion()
    val gapForActive = remember(lyrics, activeIndex) { lyricGapForActiveLine(lyrics, activeIndex) }
    val gapShowing = gapForActive != null && syncedPosMs >= gapForActive.gapStartMs
    val gapInRange = gapForActive != null && syncedPosMs in gapForActive.gapStartMs..gapForActive.gapEndMs
    val isInstrumentalBreak = activeIndex in lyrics.indices &&
        activeIndex < lyrics.lastIndex &&
        gapForActive == null &&
        syncedPosMs > lyricVocalEndMs(lyrics[activeIndex]) + 2_500L
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .animateContentSize(animationSpec = tween(260, easing = FastOutSlowInEasing))
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenLyrics)
            .padding(top = 12.dp, bottom = 0.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        AnimatedContent(
            targetState = when {
                loadingLyrics -> -2
                trackLoadingAtStart && lyrics.isNotEmpty() -> -4
                gapShowing || isInstrumentalBreak -> -3
                activeIndex in lyrics.indices -> activeIndex
                lyrics.isNotEmpty() -> -3
                else -> -1
            },
            transitionSpec = {
                val enter = slideInVertically(
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    initialOffsetY = { (it * 0.68f).toInt() },
                ) + fadeIn(tween(260, easing = FastOutSlowInEasing))
                val exit = slideOutVertically(
                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                    targetOffsetY = { (-it * 0.58f).toInt() },
                ) + fadeOut(tween(180, easing = FastOutSlowInEasing))
                (enter togetherWith exit).using(SizeTransform(clip = true))
            },
            label = "np_inline_lyric",
        ) { stateIdx ->
            when {
                stateIdx == -2 -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        ExpressiveLoadingIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White.copy(alpha = 0.70f),
                            containerColor = Color.Transparent,
                            contained = false,
                            contentDescription = "Loading lyrics",
                        )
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
                stateIdx == -4 -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Synced lyrics ready…",
                            color = Color.White.copy(alpha = 0.56f),
                            fontSize = 14.5.sp,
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
                stateIdx == -3 -> {
                    if (gapForActive != null && gapShowing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(vertical = 4.dp),
                        ) {
                            LyricsGapIndicator(
                                gap = gapForActive,
                                currentPositionMs = {
                                    syncedPosMs.coerceIn(gapForActive.gapStartMs, gapForActive.gapEndMs)
                                },
                                visible = gapInRange,
                                isPlaying = isPlaying,
                                color = progressColor,
                                trackColor = progressTrackColor,
                                waveColors = progressWaveColors,
                                glowEnabled = progressWaveColors.size >= 2,
                                isDarkSurface = isDarkSurface,
                                reducedMotion = reducedMotion,
                                ringSize = 22.dp,
                                containerHeight = 26.dp,
                                bottomPadding = 0.dp,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Open synced lyrics",
                                tint = Color.White.copy(alpha = 0.48f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        val pulse = rememberInfiniteTransition(label = "lyric_wait_pulse")
                        val noteAlpha by pulse.animateFloat(
                            initialValue = 0.42f,
                            targetValue = 0.90f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(900, easing = FastOutSlowInEasing),
                                repeatMode = AnimRepeatMode.Reverse,
                            ),
                            label = "lyric_wait_note_alpha",
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = "Instrumental",
                                tint = Color.White.copy(alpha = noteAlpha),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "•••",
                                color = Color.White.copy(alpha = noteAlpha * 0.8f),
                                fontSize = 14.sp,
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Bold,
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
                stateIdx in lyrics.indices -> {
                    val line = lyrics[stateIdx]
                    PopUpLyricLineRow(
                        line = line,
                        positionMs = syncedPosMs,
                        accent = accent,
                        style = wordStyle,
                        fontSize = fontSizeSp,
                        lineSpacing = lineSpacing,
                        backgroundText = if (showBackgroundLines) line.backgroundText else null,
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
    accent: Color,
    style: LyricsAnimationStyle,
    fontSize: Float,
    lineSpacing: Float,
    backgroundText: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        AnimatedGlyphLyrics(
            line = line,
            positionMs = positionMs,
            accent = accent,
            fontSize = fontSize,
            alignment = LyricsAlignment.START,
            style = style,
            maxLines = 2,
            lineHeightMultiplier = lineSpacing,
            fillWidth = false,
            backgroundText = backgroundText,
            modifier = Modifier.weight(1f, fill = false),
        )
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

/** Sweeps the highlight smoothly across a word (per-syllable when available, or across its duration). */
private fun syllableFill(
    word: LyricWord,
    positionMs: Long,
    lit: Color,
    dim: Color = Color.White.copy(alpha = 0.42f),
    fontFamily: FontFamily? = null,
    shadow: Shadow? = null,
): TextStyle {
    val at = if (word.syllables.isNotEmpty()) {
        sungFraction(word, positionMs)
    } else {
        val dur = (word.endMs - word.startMs).coerceAtLeast(1L)
        ((positionMs - word.startMs).toFloat() / dur).coerceIn(0f, 1f)
    }
    val edgeStart = (at - 0.10f).coerceIn(0f, 1f)
    val edgeEnd = (at + 0.06f).coerceIn(0f, 1f)
    return TextStyle(
        brush = Brush.horizontalGradient(
            0f to lit,
            edgeStart to lit,
            edgeEnd to dim,
            1f to dim,
        ),
        fontFamily = fontFamily,
        shadow = shadow,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordHighlightText(
    line: LyricLine,
    positionMs: Long,
    accent: Color,
    fontSize: Float,
    maxLines: Int,
    alignment: LyricsAlignment = LyricsAlignment.CENTER,
) {
    val flowHorizontal = when (alignment) {
        LyricsAlignment.START -> Alignment.Start
        LyricsAlignment.CENTER -> Alignment.CenterHorizontally
        LyricsAlignment.END -> Alignment.End
    }
    val textAlign = when (alignment) {
        LyricsAlignment.START -> TextAlign.Start
        LyricsAlignment.CENTER -> TextAlign.Center
        LyricsAlignment.END -> TextAlign.End
    }
    if (line.words.isEmpty()) {
        Text(
            text = line.text,
            style = TextStyle(
                color = Color.White,
                fontFamily = LocalAlloFontFamily.current,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = textAlign,
                shadow = Shadow(
                    color = accent.copy(alpha = 0.28f),
                    offset = Offset.Zero,
                    blurRadius = 12f,
                ),
            ),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }

    val activeWordIdx = remember(line, positionMs) {
        findActiveWordIndex(line.words, positionMs)
    }

    val wordGap = (fontSize * 0.30f).dp.coerceIn(5.dp, 11.dp)

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(wordGap, flowHorizontal),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        line.words.forEachIndexed { idx, w ->
            val current = idx == activeWordIdx
            val reached = positionMs >= w.startMs

            val popY by animateFloatAsState(
                targetValue = if (current) -1.8f else 0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 700f),
                label = "pane_word_y_$idx",
            )
            val popScale by animateFloatAsState(
                targetValue = if (current) 1.055f else 1.0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 700f),
                label = "pane_word_scale_$idx",
            )
            val wordColor by animateColorAsState(
                targetValue = when {
                    current -> accent
                    reached -> Color.White
                    else -> Color.White.copy(alpha = 0.44f)
                },
                animationSpec = tween(90, easing = FastOutSlowInEasing),
                label = "pane_word_color_$idx",
            )

            val wordShadow = if (current) {
                Shadow(
                    color = accent.copy(alpha = 0.28f),
                    offset = Offset.Zero,
                    blurRadius = 12f,
                )
            } else {
                null
            }
            Text(
                text = w.text,
                style = if (current) {
                    syllableFill(
                        word = w,
                        positionMs = positionMs,
                        lit = accent,
                        dim = Color.White.copy(alpha = 0.44f),
                        fontFamily = LocalAlloFontFamily.current,
                        shadow = wordShadow,
                    ).copy(
                        fontSize = fontSize.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                } else {
                    TextStyle(
                        color = wordColor,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = fontSize.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = wordShadow,
                    )
                },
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
    autoFetchedQueueIds: Set<String>,
    currentTrackId: String,
    isPlaying: Boolean,
    accent: Color,
    onPlayTrack: (Track) -> Unit,
    onReorder: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onSwipeDownToPlayer: () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val queueListState = rememberLazyListState()
    val dismissTriggerPx = remember(density) { with(density) { 56.dp.toPx() } }
    var pullOffsetY by remember { mutableFloatStateOf(0f) }
    var hapticFired by remember { mutableStateOf(false) }
    val animatedPullY by animateFloatAsState(
        targetValue = pullOffsetY,
        animationSpec = utSpring(0.82f, 440f),
        label = "queue_pull_y",
    )

    // Drag-to-reorder state
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowStepPx by remember(density) { mutableFloatStateOf(with(density) { 62.dp.toPx() }) }

    val nestedScrollConnection = remember(queueListState, dismissTriggerPx, onSwipeDownToPlayer) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pullOffsetY > 0f && available.y < 0f) {
                    val consumed = (-available.y).coerceAtMost(pullOffsetY)
                    pullOffsetY = (pullOffsetY - consumed).coerceAtLeast(0f)
                    if (pullOffsetY < dismissTriggerPx * 0.85f) hapticFired = false
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val atTop = queueListState.firstVisibleItemIndex == 0 &&
                    queueListState.firstVisibleItemScrollOffset == 0
                if (source == NestedScrollSource.UserInput && atTop && available.y > 0f) {
                    pullOffsetY = (pullOffsetY + available.y * 0.68f).coerceIn(0f, dismissTriggerPx * 2.2f)
                    if (!hapticFired && pullOffsetY >= dismissTriggerPx) {
                        hapticFired = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val atTop = queueListState.firstVisibleItemIndex == 0 &&
                    queueListState.firstVisibleItemScrollOffset == 0
                val shouldReturn = pullOffsetY >= dismissTriggerPx || (atTop && available.y > 750f)
                pullOffsetY = 0f
                hapticFired = false
                if (shouldReturn) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSwipeDownToPlayer()
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pullOffsetY = 0f
                hapticFired = false
                return Velocity.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
            .graphicsLayer {
                translationY = animatedPullY
                alpha = (1f - (animatedPullY / (dismissTriggerPx * 3.4f))).coerceIn(0.65f, 1f)
            }
            .testTag("queue_pane"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(dismissTriggerPx, onSwipeDownToPlayer) {
                    val velocityTracker = VelocityTracker()
                    var dragY = 0f
                    var headerHaptic = false
                    detectVerticalDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                            dragY = 0f
                            headerHaptic = false
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            dragY += dragAmount
                            velocityTracker.addPosition(change.uptimeMillis, Offset(0f, dragY))
                            pullOffsetY = dragY.coerceIn(0f, dismissTriggerPx * 2.2f)
                            if (!headerHaptic && pullOffsetY >= dismissTriggerPx) {
                                headerHaptic = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (headerHaptic && pullOffsetY < dismissTriggerPx * 0.85f) {
                                headerHaptic = false
                            }
                        },
                        onDragEnd = {
                            val vy = velocityTracker.calculateVelocity().y
                            val shouldReturn = pullOffsetY >= dismissTriggerPx || vy > 700f
                            pullOffsetY = 0f
                            if (shouldReturn) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSwipeDownToPlayer()
                            }
                        },
                        onDragCancel = {
                            pullOffsetY = 0f
                        },
                    )
                }
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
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
                Text(
                    text = "Drag handle to reorder · Swipe left to remove",
                    color = Color.White.copy(alpha = 0.48f),
                    fontSize = 11.sp,
                )
            }
            if (queue.size > 1) {
                TextButton(onClick = onClear, modifier = Modifier.testTag("queue_clear_button")) {
                    Text("Clear", color = accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        LazyColumn(
            state = queueListState,
            userScrollEnabled = draggedIndex == null,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(
                items = queue,
                key = { idx, t -> "q_${t.id}_$idx" },
                contentType = { _, _ -> "queue_track" },
            ) { idx, track ->
                val active = track.id == currentTrackId
                val isAutoSimilar = track.id in autoFetchedQueueIds
                val isDragged = draggedIndex == idx
                val qRowBg by animateColorAsState(
                    targetValue = when {
                        isDragged -> Color.White.copy(alpha = 0.14f)
                        active -> accent.copy(alpha = 0.16f)
                        else -> Color.Transparent
                    },
                    animationSpec = UtColorTween,
                    label = "q_row_bg",
                )
                val qTitleColor by animateColorAsState(
                    targetValue = if (active) accent else Color.White,
                    animationSpec = UtColorTween,
                    label = "q_title_color",
                )
                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        if (value == SwipeToDismissBoxValue.EndToStart && draggedIndex == null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRemove(idx)
                            true
                        } else {
                            false
                        }
                    },
                )

                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = false,
                    enableDismissFromEndToStart = draggedIndex == null,
                    backgroundContent = {
                        if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFE11D48).copy(alpha = 0.28f)),
                            )
                        }
                    },
                    modifier = Modifier
                        .animateItem()
                        .graphicsLayer {
                            if (isDragged) {
                                translationY = dragOffsetY
                                scaleX = 1.02f
                                scaleY = 1.02f
                                shadowElevation = 10f
                            }
                        }
                        .onSizeChanged { sz ->
                            if (sz.height > 0) {
                                rowStepPx = sz.height + with(density) { 6.dp.toPx() }
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(qRowBg)
                            .border(
                                width = if (isDragged) 1.dp else 0.dp,
                                color = if (isDragged) accent.copy(alpha = 0.55f) else Color.Transparent,
                                shape = RoundedCornerShape(12.dp),
                            )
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
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = track.title,
                                color = qTitleColor,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = track.artist,
                                    color = Color.White.copy(0.65f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isAutoSimilar) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(accent.copy(alpha = 0.16f))
                                            .border(0.6.dp, accent.copy(alpha = 0.40f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = "Auto-fetched similar song",
                                            tint = accent,
                                            modifier = Modifier.size(10.dp),
                                        )
                                        Text(
                                            text = "Similar",
                                            color = accent,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .pointerInput(queue.size, idx) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggedIndex = idx
                                            dragOffsetY = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        },
                                        onDragEnd = {
                                            draggedIndex = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggedIndex = null
                                            dragOffsetY = 0f
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            val curIdx = draggedIndex ?: idx
                                            dragOffsetY += dragAmount
                                            val threshold = rowStepPx * 0.55f
                                            if (dragOffsetY > threshold && curIdx < queue.lastIndex) {
                                                onReorder(curIdx, curIdx + 1)
                                                draggedIndex = curIdx + 1
                                                dragOffsetY -= rowStepPx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragOffsetY < -threshold && curIdx > 0) {
                                                onReorder(curIdx, curIdx - 1)
                                                draggedIndex = curIdx - 1
                                                dragOffsetY += rowStepPx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        },
                                    )
                                }
                                .testTag("queue_drag_handle_$idx"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = "Drag to reorder ${track.title}",
                                tint = if (isDragged) accent else Color.White.copy(0.65f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
