package com.usic.player.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.lyrics.sungFraction
import com.usic.player.model.AppSettingsState
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.LyricsAlignment
import com.usic.player.model.LyricsTextSize
import com.usic.player.model.ProgressBarStyle
import com.usic.player.model.Track
import com.usic.player.model.formatTime
import com.usic.player.ui.components.AmbientBackdrop
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.UsicProgressBar
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.components.utSpring
import com.usic.player.ui.theme.LocalAlloFontFamily
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val FULLSCREEN_LYRIC_LEAD_MS = 45L

private fun findCurrentWordIndex(words: List<LyricWord>, positionMs: Long): Int {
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

private fun Context.findHostActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Full-screen word-synced lyrics experience with real-time gradient sweep highlighting,
 * smooth auto-scrolling to the active reading zone, tap-to-seek, timing offset & typography controls,
 * and a minimal glass playback dock.
 */
@Composable
fun FullScreenLyricsScreen(
    track: Track,
    lyrics: List<LyricLine>,
    loading: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    lyricOffsetMs: Long,
    translations: List<String>,
    romanizations: List<String>,
    translating: Boolean,
    settings: AppSettingsState,
    accent: Color,
    primaryColorHex: String,
    secondaryColorHex: String,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onAdjustLyricOffset: (Long) -> Unit,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val keepScreenOn = settings.lyricsKeepScreenOn
    DisposableEffect(keepScreenOn, context) {
        val window = context.findHostActivity()?.window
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

    val safeDurMs = durationMs.coerceAtLeast(1L)
    val syncedPosMs = positionMs + lyricOffsetMs + FULLSCREEN_LYRIC_LEAD_MS
    val activeIndex = remember(lyrics, syncedPosMs) {
        if (lyrics.isEmpty()) -1
        else lyrics.indexOfLast { syncedPosMs >= it.startMs }
    }

    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    val displayPosMs = scrubFraction?.let { (it * safeDurMs).toLong() } ?: positionMs
    val progress = (displayPosMs.toFloat() / safeDurMs.toFloat()).coerceIn(0f, 1f)

    var showDisplayControls by remember { mutableStateOf(false) }
    var autoScroll by remember(settings.lyricsAutoScroll) { mutableStateOf(settings.lyricsAutoScroll) }
    var headerDragOffset by remember { mutableFloatStateOf(0f) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()

    // Pause auto-scroll only when the user actually drags the list, never during programmatic scrolling.
    LaunchedEffect(isUserDragging) {
        if (isUserDragging && autoScroll) {
            autoScroll = false
        }
    }

    // Smooth auto-scroll keeping the active lyric in the comfortable upper-center reading zone.
    LaunchedEffect(activeIndex, autoScroll, lyrics.size) {
        if (autoScroll && activeIndex in lyrics.indices) {
            val viewportH = listState.layoutInfo.viewportSize.height
            val targetOffset = if (viewportH > 0) -(viewportH / 4) else 0
            runCatching {
                listState.animateScrollToItem(index = activeIndex, scrollOffset = targetOffset)
            }
        }
    }

    val textSize = settings.lyricsTextSize
    val alignment = settings.lyricsAlignment

    val targetActiveFont = when (textSize) {
        LyricsTextSize.SMALL -> 24f
        LyricsTextSize.MEDIUM -> 29f
        LyricsTextSize.LARGE -> 34f
        LyricsTextSize.XLARGE -> 40f
    }
    val targetInactiveFont = when (textSize) {
        LyricsTextSize.SMALL -> 19f
        LyricsTextSize.MEDIUM -> 23f
        LyricsTextSize.LARGE -> 27f
        LyricsTextSize.XLARGE -> 31f
    }
    val activeFont by animateFloatAsState(
        targetValue = targetActiveFont,
        animationSpec = tween(200, easing = UtEasing),
        label = "fs_lyrics_active_font",
    )
    val inactiveFont by animateFloatAsState(
        targetValue = targetInactiveFont,
        animationSpec = tween(200, easing = UtEasing),
        label = "fs_lyrics_inactive_font",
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
    val originX = when (alignment) {
        LyricsAlignment.START -> 0f
        LyricsAlignment.CENTER -> 0.5f
        LyricsAlignment.END -> 1f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("fullscreen_lyrics_screen"),
    ) {
        // Atmospheric full-bleed backdrop matched to current artwork
        AmbientBackdrop(
            enabled = true,
            artworkUrl = track.artworkUrl,
            primaryColorHex = primaryColorHex,
            secondaryColorHex = secondaryColorHex,
            isDark = true,
            motion = settings.backgroundMotion,
        )

        // Deep contrast vignette so glowing word highlights remain effortless to read
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.56f),
                        0.45f to Color.Black.copy(alpha = 0.42f),
                        1f to Color.Black.copy(alpha = 0.68f),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Minimal top header (supports swipe-down to dismiss)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (headerDragOffset > 96f) {
                                    onDismiss()
                                }
                                headerDragOffset = 0f
                            },
                            onDragCancel = { headerDragOffset = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                if (dragAmount > 0f || headerDragOffset > 0f) {
                                    headerDragOffset = (headerDragOffset + dragAmount).coerceAtLeast(0f)
                                }
                            },
                        )
                    }
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrackArtwork(
                    track = track,
                    isPlaying = false,
                    iconSize = 18.dp,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (translating) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                }

                // "Aa" display & timing settings toggle (full 48.dp touch target)
                val aaBg by animateColorAsState(
                    targetValue = if (showDisplayControls) accent.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.10f),
                    animationSpec = UtColorTween,
                    label = "fs_aa_bg",
                )
                val aaBorder by animateColorAsState(
                    targetValue = if (showDisplayControls) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.20f),
                    animationSpec = UtColorTween,
                    label = "fs_aa_border",
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showDisplayControls = !showDisplayControls }
                        .testTag("fullscreen_lyrics_aa_toggle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(aaBg)
                            .border(1.dp, aaBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Aa",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .tapScale(pressedScale = 0.86f)
                        .testTag("fullscreen_lyrics_close"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close lyrics",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            // Expandable frosted controls for font size, alignment, auto-scroll, and timing offset
            AnimatedVisibility(
                visible = showDisplayControls,
                enter = expandVertically(tween(220, easing = UtEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180, easing = UtEasing)) + fadeOut(tween(130)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(1.dp, lerp(Color.White, accent, 0.3f).copy(alpha = 0.20f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf(
                                LyricsTextSize.SMALL to "S",
                                LyricsTextSize.MEDIUM to "M",
                                LyricsTextSize.LARGE to "L",
                                LyricsTextSize.XLARGE to "XL",
                            ).forEach { (opt, label) ->
                                val selected = textSize == opt
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onUpdateSettings { it.copy(lyricsTextSize = opt) } },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(32.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (selected) accent.copy(alpha = 0.34f) else Color.Transparent)
                                            .border(
                                                1.dp,
                                                if (selected) accent.copy(alpha = 0.72f) else Color.Transparent,
                                                RoundedCornerShape(9.dp),
                                            )
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            listOf(
                                Triple(LyricsAlignment.START, Icons.AutoMirrored.Rounded.FormatAlignLeft, "Align left"),
                                Triple(LyricsAlignment.CENTER, Icons.Rounded.FormatAlignCenter, "Align center"),
                                Triple(LyricsAlignment.END, Icons.AutoMirrored.Rounded.FormatAlignRight, "Align right"),
                            ).forEach { (opt, icon, cd) ->
                                val selected = alignment == opt
                                IconButton(
                                    onClick = { onUpdateSettings { it.copy(lyricsAlignment = opt) } },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (selected) accent.copy(alpha = 0.34f) else Color.Transparent)
                                            .border(
                                                1.dp,
                                                if (selected) accent.copy(alpha = 0.72f) else Color.Transparent,
                                                RoundedCornerShape(9.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = cd,
                                            tint = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Sync",
                                color = Color.White.copy(alpha = 0.70f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            TextButton(onClick = { onAdjustLyricOffset(-500L) }) {
                                Text("-0.5s", color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                            }
                            Text(
                                text = String.format("%+.1fs", lyricOffsetMs / 1000f),
                                color = if (lyricOffsetMs != 0L) accent else Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onAdjustLyricOffset(0L) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                            TextButton(onClick = { onAdjustLyricOffset(500L) }) {
                                Text("+0.5s", color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    val next = !autoScroll
                                    autoScroll = next
                                    onUpdateSettings { it.copy(lyricsAutoScroll = next) }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (autoScroll) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f))
                                    .border(
                                        1.dp,
                                        if (autoScroll) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.18f),
                                        CircleShape,
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Auto-scroll",
                                    tint = if (autoScroll) Color.White else Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Auto",
                                    color = if (autoScroll) Color.White else Color.White.copy(alpha = 0.65f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            // Full-screen scrolling lyrics area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp)
                                Text(
                                    text = "Loading synced lyrics…",
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                    lyrics.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.size(44.dp),
                                )
                                Text(
                                    text = "No lyrics available for this track",
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Synced lyrics will appear automatically when found.",
                                    color = Color.White.copy(alpha = 0.48f),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    val h = size.height.coerceAtLeast(1f)
                                    val fadeTop = (56.dp.toPx() / h).coerceIn(0.04f, 0.18f)
                                    val fadeBottom = (1f - 68.dp.toPx() / h).coerceIn(0.76f, 0.96f)
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            fadeTop to Color.Black,
                                            fadeBottom to Color.Black,
                                            1f to Color.Transparent,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = 88.dp,
                                bottom = 148.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(26.dp),
                        ) {
                            if (activeIndex < 0 && lyrics.first().startMs > 1800L) {
                                item(key = "fs_lyrics_intro_dots") {
                                    IntroPulseIndicator(
                                        boxAlign = boxAlign,
                                        accent = accent,
                                    )
                                }
                            }

                            itemsIndexed(
                                items = lyrics,
                                key = { idx, l -> "fs_lyr_${idx}_${l.startMs}" },
                                contentType = { _, _ -> "fs_lyric_line" },
                            ) { idx, line ->
                                val isActive = idx == activeIndex
                                val dist = if (activeIndex >= 0) abs(idx - activeIndex) else idx + 1
                                val targetScale = when {
                                    isActive -> 1.04f
                                    dist == 1 -> 0.99f
                                    else -> 0.955f
                                }
                                val targetAlpha = when {
                                    isActive -> 1f
                                    dist == 1 && idx > activeIndex -> 0.54f
                                    dist == 1 -> 0.42f
                                    dist == 2 -> 0.30f
                                    else -> 0.20f
                                }
                                val lineScale by animateFloatAsState(
                                    targetValue = targetScale,
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
                                    label = "fs_line_scale_$idx",
                                )
                                val inactiveAlpha by animateFloatAsState(
                                    targetValue = targetAlpha,
                                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                                    label = "fs_line_alpha_$idx",
                                )
                                val translated = translations.getOrNull(idx)?.trim()
                                    ?.takeIf { it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true) }
                                val romanized = romanizations.getOrNull(idx)?.trim()
                                    ?.takeIf {
                                        it.isNotEmpty() &&
                                            !it.equals(line.text.trim(), ignoreCase = true) &&
                                            it != translated
                                    }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = lineScale
                                            scaleY = lineScale
                                            transformOrigin = TransformOrigin(originX, 0.5f)
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onSeekFraction((line.startMs.toFloat() / safeDurMs.toFloat()).coerceIn(0f, 1f))
                                            autoScroll = true
                                        }
                                        .padding(vertical = 4.dp)
                                        .testTag("fullscreen_lyrics_line_$idx"),
                                    contentAlignment = boxAlign,
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = colAlign,
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (isActive) {
                                            FullScreenActiveWordLine(
                                                line = line,
                                                positionMs = syncedPosMs,
                                                accent = accent,
                                                fontSize = activeFont,
                                                alignment = alignment,
                                            )
                                        } else {
                                            Text(
                                                text = line.text,
                                                color = Color.White.copy(alpha = inactiveAlpha),
                                                fontFamily = LocalAlloFontFamily.current,
                                                fontSize = inactiveFont.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = textAlign,
                                                lineHeight = (inactiveFont * 1.28f).sp,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        if (romanized != null) {
                                            Text(
                                                text = romanized,
                                                color = Color.White.copy(alpha = if (isActive) 0.74f else 0.34f),
                                                fontSize = (inactiveFont * 0.70f).sp,
                                                fontWeight = FontWeight.Medium,
                                                textAlign = textAlign,
                                                lineHeight = (inactiveFont * 0.96f).sp,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        if (translated != null) {
                                            Text(
                                                text = translated,
                                                color = Color.White.copy(alpha = if (isActive) 0.90f else 0.44f),
                                                fontSize = (inactiveFont * 0.80f).sp,
                                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                textAlign = textAlign,
                                                lineHeight = (inactiveFont * 1.08f).sp,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating Re-sync pill when user scrolls away from live playback
                androidx.compose.animation.AnimatedVisibility(
                    visible = !autoScroll && activeIndex >= 0 && lyrics.isNotEmpty(),
                    enter = fadeIn(tween(220, easing = UtEasing)) +
                        slideInVertically(initialOffsetY = { it }, animationSpec = utSpring(0.82f, 380f)) +
                        scaleIn(initialScale = 0.88f, animationSpec = utSpring(0.82f, 380f)),
                    exit = fadeOut(tween(160, easing = UtEasing)) +
                        slideOutVertically(targetOffsetY = { it }, animationSpec = tween(160, easing = UtEasing)) +
                        scaleOut(targetScale = 0.9f, animationSpec = tween(160, easing = UtEasing)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tapScale(pressedScale = 0.93f)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.90f))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                            .clickable {
                                autoScroll = true
                                scope.launch {
                                    val viewportH = listState.layoutInfo.viewportSize.height
                                    val targetOffset = if (viewportH > 0) -(viewportH / 4) else 0
                                    listState.animateScrollToItem(activeIndex, targetOffset)
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("fullscreen_lyrics_resync"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Re-sync",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Minimal translucent bottom playback dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                UsicProgressBar(
                    progress = progress,
                    style = ProgressBarStyle.GLOW,
                    accent = accent,
                    isPlaying = isPlaying,
                    onSeek = onSeekFraction,
                    onScrubChange = { scrubFraction = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTime(displayPosMs),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = formatTime(safeDurMs),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onPrev,
                        modifier = Modifier
                            .tapScale(pressedScale = 0.85f)
                            .testTag("fullscreen_lyrics_prev"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .tapScale(pressedScale = 0.90f)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                            .clickable(onClick = onTogglePlay)
                            .testTag("fullscreen_lyrics_play_pause"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .tapScale(pressedScale = 0.85f)
                            .testTag("fullscreen_lyrics_next"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next track",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FullScreenActiveWordLine(
    line: LyricLine,
    positionMs: Long,
    accent: Color,
    fontSize: Float,
    alignment: LyricsAlignment,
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
    val glowColor = lerp(accent, Color.White, 0.35f)

    // Line-synced fallback with smooth real-time horizontal sweep
    if (line.words.isEmpty()) {
        val dur = (line.endMs - line.startMs).coerceAtLeast(1L)
        val frac = ((positionMs - line.startMs).toFloat() / dur).coerceIn(0f, 1f)
        val edgeStart = (frac - 0.12f).coerceIn(0f, 1f)
        val edgeEnd = (frac + 0.08f).coerceIn(0f, 1f)
        Text(
            text = line.text,
            style = TextStyle(
                brush = Brush.horizontalGradient(
                    0f to Color.White,
                    edgeStart to Color.White,
                    edgeEnd to Color.White.copy(alpha = 0.44f),
                    1f to Color.White.copy(alpha = 0.44f),
                ),
                fontFamily = LocalAlloFontFamily.current,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = textAlign,
                lineHeight = (fontSize * 1.24f).sp,
                shadow = Shadow(
                    color = glowColor.copy(alpha = 0.30f),
                    offset = Offset.Zero,
                    blurRadius = 14f,
                ),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }

    val activeWordIdx = remember(line, positionMs) {
        findCurrentWordIndex(line.words, positionMs)
    }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, flowHorizontal),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        line.words.forEachIndexed { idx, w ->
            val current = idx == activeWordIdx
            val reached = positionMs >= w.startMs

            val popY by animateFloatAsState(
                targetValue = if (current) -2.2f else 0f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 680f),
                label = "fs_word_y_$idx",
            )
            val popScale by animateFloatAsState(
                targetValue = if (current) 1.055f else 1.0f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 680f),
                label = "fs_word_scale_$idx",
            )
            val wordColor by animateColorAsState(
                targetValue = when {
                    current -> Color.White
                    reached -> Color.White.copy(alpha = 0.96f)
                    else -> Color.White.copy(alpha = 0.40f)
                },
                animationSpec = tween(100, easing = FastOutSlowInEasing),
                label = "fs_word_color_$idx",
            )
            val wordShadow = if (current || reached) {
                Shadow(
                    color = glowColor.copy(alpha = if (current) 0.42f else 0.14f),
                    offset = Offset.Zero,
                    blurRadius = if (current) 18f else 8f,
                )
            } else {
                null
            }

            Text(
                text = w.text,
                style = if (current) {
                    fullScreenSyllableBrush(
                        word = w,
                        positionMs = positionMs,
                        lit = Color.White,
                        dim = Color.White.copy(alpha = 0.40f),
                        fontFamily = LocalAlloFontFamily.current,
                        shadow = wordShadow,
                    ).copy(
                        fontSize = fontSize.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = (fontSize * 1.24f).sp,
                    )
                } else {
                    TextStyle(
                        color = wordColor,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = fontSize.sp,
                        fontWeight = if (reached) FontWeight.ExtraBold else FontWeight.Bold,
                        lineHeight = (fontSize * 1.24f).sp,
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

private fun fullScreenSyllableBrush(
    word: LyricWord,
    positionMs: Long,
    lit: Color,
    dim: Color,
    fontFamily: FontFamily?,
    shadow: Shadow?,
): TextStyle {
    val at = if (word.syllables.isNotEmpty()) {
        sungFraction(word, positionMs)
    } else {
        val dur = (word.endMs - word.startMs).coerceAtLeast(1L)
        ((positionMs - word.startMs).toFloat() / dur).coerceIn(0f, 1f)
    }
    val edgeStart = (at - 0.12f).coerceIn(0f, 1f)
    val edgeEnd = (at + 0.08f).coerceIn(0f, 1f)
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

@Composable
private fun IntroPulseIndicator(
    boxAlign: Alignment,
    accent: Color,
) {
    val inf = rememberInfiniteTransition(label = "fs_intro_dots")
    val a1 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "d1",
    )
    val a2 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(750, delayMillis = 180, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "d2",
    )
    val a3 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(750, delayMillis = 360, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "d3",
    )
    val dotColor = lerp(Color.White, accent, 0.25f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = boxAlign,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(a1, a2, a3).forEach { alpha ->
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = alpha)),
                )
            }
        }
    }
}
