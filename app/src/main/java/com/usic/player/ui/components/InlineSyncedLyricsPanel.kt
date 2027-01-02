package com.usic.player.ui.components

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
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.lyrics.sungFraction
import com.usic.player.model.AppSettingsState
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.LyricsAlignment
import com.usic.player.model.LyricsTextSize
import com.usic.player.ui.theme.LocalAlloFontFamily
import kotlinx.coroutines.launch
import kotlin.math.abs

private fun findInlineWordIndex(words: List<LyricWord>, positionMs: Long): Int {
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

/**
 * Transparent inline word-synced lyrics panel that swaps directly into the artwork/title/artist
 * area of the Now Playing sheet—matching the behavior and feel of the inline Equalizer panel.
 */
@Composable
fun InlineSyncedLyricsPanel(
    lyrics: List<LyricLine>,
    loading: Boolean,
    activeIndex: Int,
    syncedPosMs: Long,
    isPlaying: Boolean,
    durationMs: Long,
    offsetMs: Long,
    translations: List<String>,
    romanizations: List<String>,
    translating: Boolean,
    settings: AppSettingsState,
    accent: Color,
    onAdjustOffset: (Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit,
    onClose: () -> Unit,
    provider: String? = null,
    wordSynced: Boolean = false,
    onRefreshLyrics: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val safeDurMs = durationMs.coerceAtLeast(1L)
    var showDisplayControls by remember { mutableStateOf(false) }
    var autoScroll by remember(settings.lyricsAutoScroll) { mutableStateOf(settings.lyricsAutoScroll) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()

    // Pause auto-scroll only on real user drags, never on programmatic auto-scroll animations.
    LaunchedEffect(isUserDragging) {
        if (isUserDragging && autoScroll) {
            autoScroll = false
        }
    }

    val wordStyle = remember(settings.lyricsAnimationStyle) {
        LyricsAnimationStyle.fromKey(settings.lyricsAnimationStyle)
    }
    val reducedMotion = rememberLyricsReducedMotion()
    val scrollShifter = rememberLyricsScrollFlip(lyrics)
    var pinchZoom by remember { mutableStateOf(1f) }
    val baseTextSizeSp = (settings.lyricsTextSizeSp * pinchZoom)
        .coerceIn(LYRICS_TEXT_SIZE_MIN_SP, LYRICS_TEXT_SIZE_MAX_SP)
    val lineSpacing = settings.lyricsLineSpacing.coerceIn(1.0f, 1.8f)
    val activeGap = remember(lyrics, activeIndex) { lyricGapForActiveLine(lyrics, activeIndex) }
    val activeGapVisible = activeGap != null && syncedPosMs in activeGap.gapStartMs..activeGap.gapEndMs

    LyricsAutoScrollEffect(
        listState = listState,
        lyrics = lyrics,
        activeIndex = activeIndex,
        positionMs = syncedPosMs,
        enabled = autoScroll && !loading,
        shifter = scrollShifter,
        reducedMotion = reducedMotion,
        anchorFraction = lyricsTextPositionAnchor(settings.lyricsTextPosition),
    )

    val alignment = settings.lyricsAlignment

    val targetActiveFont = baseTextSizeSp
    val targetInactiveFont = baseTextSizeSp * 0.8f
    val activeFont by animateFloatAsState(
        targetValue = targetActiveFont,
        animationSpec = tween(200, easing = UtEasing),
        label = "inline_lyrics_active_font",
    )
    val inactiveFont by animateFloatAsState(
        targetValue = targetInactiveFont,
        animationSpec = tween(200, easing = UtEasing),
        label = "inline_lyrics_inactive_font",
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("inline_synced_lyrics_panel"),
    ) {
        // Minimal transparent header: Lyrics label + "Aa" toggle + Close ("X") button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 0.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Lyrics",
                    color = Color.White.copy(alpha = 0.92f),
                    fontFamily = LocalAlloFontFamily.current,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                val aaBg by animateColorAsState(
                    targetValue = if (showDisplayControls) accent.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.10f),
                    animationSpec = UtColorTween,
                    label = "il_aa_bg",
                )
                val aaBorder by animateColorAsState(
                    targetValue = if (showDisplayControls) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.20f),
                    animationSpec = UtColorTween,
                    label = "il_aa_border",
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showDisplayControls = !showDisplayControls }
                        .testTag("inline_lyrics_aa_toggle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(aaBg)
                            .border(1.dp, aaBorder, RoundedCornerShape(9.dp))
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Aa",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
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
                            .tapScale(pressedScale = 0.85f)
                            .testTag("inline_lyrics_refresh"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh lyrics",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .tapScale(pressedScale = 0.85f)
                        .testTag("inline_lyrics_close"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Back to artwork",
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        // Expandable compact frosted controls for font size, alignment, auto-scroll, and timing offset
        AnimatedVisibility(
            visible = showDisplayControls,
            enter = expandVertically(tween(220, easing = UtEasing)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180, easing = UtEasing)) + fadeOut(tween(130)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, lerp(Color.White, accent, 0.3f).copy(alpha = 0.20f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(
                            LyricsTextSize.SMALL to "S",
                            LyricsTextSize.MEDIUM to "M",
                            LyricsTextSize.LARGE to "L",
                            LyricsTextSize.XLARGE to "XL",
                        ).forEach { (opt, label) ->
                            val selected = abs(settings.lyricsTextSizeSp - opt.defaultSp()) < 0.51f
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        pinchZoom = 1f
                                        onUpdateSettings {
                                            it.copy(lyricsTextSize = opt, lyricsTextSizeSp = opt.defaultSp())
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) accent.copy(alpha = 0.34f) else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (selected) accent.copy(alpha = 0.72f) else Color.Transparent,
                                            RoundedCornerShape(8.dp),
                                        )
                                        .padding(horizontal = 9.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                                        fontSize = 11.5.sp,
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
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) accent.copy(alpha = 0.34f) else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (selected) accent.copy(alpha = 0.72f) else Color.Transparent,
                                            RoundedCornerShape(8.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = cd,
                                        tint = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                                        modifier = Modifier.size(16.dp),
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
                    onSelectStyle = { st -> onUpdateSettings { it.copy(lyricsAnimationStyle = st.key) } },
                    onResetZoom = {
                        pinchZoom = 1f
                        onUpdateSettings { it.copy(lyricsTextSizeSp = LYRICS_TEXT_SIZE_DEFAULT_SP) }
                    },
                )

                LyricsTextControls(
                    textSizeSp = settings.lyricsTextSizeSp,
                    lineSpacing = settings.lyricsLineSpacing,
                    accent = accent,
                    onTextSizeChange = { sp ->
                        pinchZoom = 1f
                        onUpdateSettings { it.copy(lyricsTextSizeSp = sp) }
                    },
                    onLineSpacingChange = { sp -> onUpdateSettings { it.copy(lyricsLineSpacing = sp) } },
                )

                LyricsLayoutControls(
                    textPosition = settings.lyricsTextPosition,
                    clickToSeek = settings.lyricsClickToSeek,
                    progressiveBlur = settings.lyricsProgressiveBlur,
                    showTranslations = settings.lyricsShowTranslations,
                    showBackgroundLines = settings.lyricsShowBackgroundLines,
                    accent = accent,
                    onSelectTextPosition = { v -> onUpdateSettings { it.copy(lyricsTextPosition = v) } },
                    onToggleClickToSeek = { v -> onUpdateSettings { it.copy(lyricsClickToSeek = v) } },
                    onToggleProgressiveBlur = { v -> onUpdateSettings { it.copy(lyricsProgressiveBlur = v) } },
                    onToggleShowTranslations = { v -> onUpdateSettings { it.copy(lyricsShowTranslations = v) } },
                    onToggleBackgroundLines = { v -> onUpdateSettings { it.copy(lyricsShowBackgroundLines = v) } },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                LyricsTranslationControl(
                    currentLanguage = settings.lyricsTranslationLanguage,
                    showTranslations = settings.lyricsShowTranslations,
                    accent = accent,
                    onSelectLanguage = { code ->
                        onUpdateSettings { it.copy(lyricsTranslationLanguage = code) }
                    },
                    onToggleShow = { v -> onUpdateSettings { it.copy(lyricsShowTranslations = v) } },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Sync",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        TextButton(onClick = { onAdjustOffset(-200L) }) {
                            Text("-0.2s", color = Color.White.copy(alpha = 0.86f), fontSize = 11.5.sp)
                        }
                        Text(
                            text = String.format("%+.1fs", offsetMs / 1000f),
                            color = if (offsetMs != 0L) accent else Color.White.copy(alpha = 0.72f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onAdjustOffset(0L) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                        TextButton(onClick = { onAdjustOffset(200L) }) {
                            Text("+0.2s", color = Color.White.copy(alpha = 0.86f), fontSize = 11.5.sp)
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
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Auto-scroll",
                                tint = if (autoScroll) Color.White else Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Auto",
                                color = if (autoScroll) Color.White else Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // Scrollable word-synced lyrics viewport with vertical edge fade mask
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.44f),
                                modifier = Modifier.size(38.dp),
                            )
                            Text(
                                text = "No lyrics available for this track",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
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
                            .lyricsProgressiveBlur(enabled = settings.lyricsProgressiveBlur && !loading)
                            .lyricsPinchZoom(
                                enabled = !loading,
                                onZoomDelta = { delta -> pinchZoom = (pinchZoom * delta).coerceIn(0.7f, 1.8f) },
                                onPinchEnd = {
                                    onUpdateSettings {
                                        it.copy(
                                            lyricsTextSizeSp = (it.lyricsTextSizeSp * pinchZoom)
                                                .coerceIn(LYRICS_TEXT_SIZE_MIN_SP, LYRICS_TEXT_SIZE_MAX_SP),
                                        )
                                    }
                                    pinchZoom = 1f
                                },
                            )
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val h = size.height.coerceAtLeast(1f)
                                val fadeTop = (42.dp.toPx() / h).coerceIn(0.04f, 0.16f)
                                val fadeBottom = (1f - 52.dp.toPx() / h).coerceIn(0.76f, 0.96f)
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
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (activeIndex < 0 && lyrics.first().startMs > 1800L) {
                            item(key = "il_intro_dots") {
                                val introGap = remember(lyrics) { lyricIntroGap(lyrics) }
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    InlineIntroPulseDots(boxAlign = boxAlign, accent = accent)
                                    if (introGap != null) {
                                        LyricsGapIndicator(
                                            gap = introGap,
                                            currentPositionMs = { syncedPosMs },
                                            visible = syncedPosMs in introGap.gapStartMs..introGap.gapEndMs,
                                            isPlaying = isPlaying,
                                            color = Color.White,
                                            reducedMotion = reducedMotion,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(
                            items = lyrics,
                            key = { idx, l -> "il_lyr_${idx}_${l.startMs}" },
                            contentType = { _, _ -> "il_lyric_line" },
                        ) { idx, line ->
                            val isActive = idx == activeIndex
                            val dist = if (activeIndex >= 0) abs(idx - activeIndex) else idx + 1
                            val translated = if (settings.lyricsShowTranslations) {
                                translations.getOrNull(idx)?.trim()
                                    ?.takeIf { it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true) }
                            } else null
                            val romanized = romanizations.getOrNull(idx)?.trim()
                                ?.takeIf {
                                    it.isNotEmpty() &&
                                        !it.equals(line.text.trim(), ignoreCase = true) &&
                                        it != translated
                                }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .lyricsScrollFlipItem(
                                        shifter = scrollShifter,
                                        index = idx,
                                        autoScroll = autoScroll && !loading,
                                    )
                                    .lyricsLineMotion(
                                        active = isActive,
                                        distance = dist,
                                        originX = originX,
                                        label = "il_line_$idx",
                                    )
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(
                                        if (settings.lyricsClickToSeek) {
                                            Modifier.clickable {
                                                onSeekFraction(
                                                    (line.startMs.toFloat() / safeDurMs.toFloat()).coerceIn(0f, 1f),
                                                )
                                                autoScroll = true
                                            }
                                        } else Modifier,
                                    )
                                    .padding(vertical = 3.dp)
                                    .testTag("inline_lyrics_line_$idx"),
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
                                        fontFamily = LocalAlloFontFamily.current,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeightMultiplier = lineSpacing,
                                        textAlign = textAlign,
                                    )
                                    val fittedInactiveFont = rememberFittedLyricFontSize(
                                        text = line.text,
                                        fontSizeSp = inactiveFont,
                                        minFontSizeSp = inactiveFont * LYRICS_AUTOSIZE_MIN_RATIO,
                                        maxLines = LYRICS_AUTOSIZE_MAX_LINES,
                                        widthPx = maxWidthPx,
                                        fontFamily = LocalAlloFontFamily.current,
                                        fontWeight = FontWeight.Bold,
                                        lineHeightMultiplier = lineSpacing,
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
                                                lineHeightMultiplier = lineSpacing,
                                                backgroundText = if (settings.lyricsShowBackgroundLines) {
                                                    line.backgroundText
                                                } else null,
                                            )
                                        } else {
                                            Text(
                                                text = line.text,
                                                color = Color.White,
                                                fontFamily = LocalAlloFontFamily.current,
                                                fontSize = fittedInactiveFont.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = textAlign,
                                                lineHeight = (fittedInactiveFont * lineSpacing).sp,
                                                maxLines = LYRICS_AUTOSIZE_MAX_LINES,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        if (romanized != null) {
                                            Text(
                                                text = romanized,
                                                color = Color.White.copy(alpha = if (isActive) 0.72f else 0.34f),
                                                fontSize = (inactiveFont * 0.72f).sp,
                                                fontWeight = FontWeight.Medium,
                                                textAlign = textAlign,
                                                lineHeight = (inactiveFont * 0.96f).sp,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        if (translated != null) {
                                            Text(
                                                text = translated,
                                                color = Color.White.copy(alpha = if (isActive) 0.88f else 0.44f),
                                                fontSize = (inactiveFont * 0.82f).sp,
                                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                textAlign = textAlign,
                                                lineHeight = (inactiveFont * 1.08f).sp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .lyricsTranslatingShimmer(active = translating),
                                            )
                                        }
                                        if (isActive && activeGap != null) {
                                            LyricsGapIndicator(
                                                gap = activeGap,
                                                currentPositionMs = { syncedPosMs },
                                                visible = activeGapVisible,
                                                isPlaying = isPlaying,
                                                color = Color.White,
                                                reducedMotion = reducedMotion,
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

            LyricsRefreshIndicator(
                visible = loading && lyrics.isNotEmpty(),
                accent = accent,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp),
            )

            // Floating Re-sync pill when user drags away from the active lyric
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
                    .padding(bottom = 10.dp),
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
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("inline_lyrics_resync"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Re-sync",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineActiveWordLine(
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
                    color = glowColor.copy(alpha = 0.28f),
                    offset = Offset.Zero,
                    blurRadius = 14f,
                ),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }

    val activeWordIdx = remember(line, positionMs) {
        findInlineWordIndex(line.words, positionMs)
    }

    val wordGap = (fontSize * 0.30f).dp.coerceIn(5.dp, 11.dp)

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(wordGap, flowHorizontal),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        line.words.forEachIndexed { idx, w ->
            val current = idx == activeWordIdx
            val reached = positionMs >= w.startMs

            val popY by animateFloatAsState(
                targetValue = if (current) -2f else 0f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 680f),
                label = "il_word_y_$idx",
            )
            val popScale by animateFloatAsState(
                targetValue = if (current) 1.05f else 1.0f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 680f),
                label = "il_word_scale_$idx",
            )
            val wordColor by animateColorAsState(
                targetValue = when {
                    current -> Color.White
                    reached -> Color.White.copy(alpha = 0.96f)
                    else -> Color.White.copy(alpha = 0.40f)
                },
                animationSpec = tween(100, easing = FastOutSlowInEasing),
                label = "il_word_color_$idx",
            )
            val wordShadow = if (current || reached) {
                Shadow(
                    color = glowColor.copy(alpha = if (current) 0.40f else 0.14f),
                    offset = Offset.Zero,
                    blurRadius = if (current) 16f else 8f,
                )
            } else {
                null
            }

            Text(
                text = w.text,
                style = if (current) {
                    inlineSyllableBrush(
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

private fun inlineSyllableBrush(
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
private fun InlineIntroPulseDots(
    boxAlign: Alignment,
    accent: Color,
) {
    val inf = rememberInfiniteTransition(label = "il_intro_dots")
    val a1 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "il_d1",
    )
    val a2 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(750, delayMillis = 180, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "il_d2",
    )
    val a3 by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(750, delayMillis = 360, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "il_d3",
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
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = alpha)),
                )
            }
        }
    }
}
