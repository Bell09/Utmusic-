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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.lyrics.AgentInfo
import com.usic.player.data.lyrics.assignLyricLineAlignments
import com.usic.player.data.lyrics.sungFraction
import com.usic.player.model.AppSettingsState
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.LyricsAlignment
import com.usic.player.model.LyricsTextSize
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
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
    progressColor: Color = accent,
    progressTrackColor: Color = progressColor.copy(alpha = 0.30f),
    progressWaveColors: List<Color> = emptyList(),
    isDarkSurface: Boolean = true,
    activeIndices: List<Int> = emptyList(),
    agents: Map<String, AgentInfo> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val safeDurMs = durationMs.coerceAtLeast(1L)
    val colorScheme = MaterialTheme.colorScheme
    val tokens = LocalUsicTokens.current
    val inactiveLineColor = lerp(colorScheme.onSurfaceVariant, colorScheme.onSurface, 0.34f)
    var showDisplayControls by remember { mutableStateOf(false) }
    var autoScroll by remember { mutableStateOf(true) }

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
    val baseTextSizeSp = LYRICS_TEXT_SIZE_DEFAULT_SP
    val lineSpacing = 1.8f
    val activeGap = remember(lyrics, activeIndex) { lyricGapForActiveLine(lyrics, activeIndex) }
    val introGap = remember(lyrics) { lyricIntroGap(lyrics) }
    val activeGapVisible = activeGap != null && syncedPosMs in activeGap.gapStartMs..activeGap.gapEndMs
    val activeIndicesSet = remember(activeIndices, activeIndex, lyrics.size) {
        when {
            activeIndices.isNotEmpty() -> activeIndices.toSet()
            activeIndex in lyrics.indices -> setOf(activeIndex)
            else -> emptySet()
        }
    }

    val alignment = settings.lyricsAlignment

    // Metrolist "Align lyrics by singer": per-line overrides from agent tags.
    val lineAlignments = remember(lyrics, agents, settings.respectAgentPositioning, alignment) {
        assignLyricLineAlignments(
            lyrics = lyrics,
            agents = agents,
            respectAgentPositioning = settings.respectAgentPositioning,
            base = alignment,
        )
    }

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
                    color = tokens.textHeading,
                    fontFamily = LocalAlloFontFamily.current,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                val aaBg by animateColorAsState(
                    targetValue = if (showDisplayControls) colorScheme.primaryContainer.copy(alpha = 0.88f) else colorScheme.onSurface.copy(alpha = 0.08f),
                    animationSpec = UtColorTween,
                    label = "il_aa_bg",
                )
                val aaBorder by animateColorAsState(
                    targetValue = if (showDisplayControls) accent.copy(alpha = 0.72f) else colorScheme.onSurface.copy(alpha = 0.18f),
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
                            color = if (showDisplayControls) colorScheme.onPrimaryContainer else colorScheme.onSurface,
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
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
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
                            tint = colorScheme.onSurfaceVariant,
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
                        tint = colorScheme.onSurface.copy(alpha = 0.86f),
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
                    .background(colorScheme.surface.copy(alpha = if (tokens.isLight) 0.78f else 0.62f))
                    .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Alignment",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 4.dp),
                    )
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
                                        .background(if (selected) colorScheme.primaryContainer.copy(alpha = 0.88f) else Color.Transparent)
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
                                        tint = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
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
                    onSelectStyle = { st -> onUpdateSettings { it.copy(lyricsAnimationStyle = st.key) } },
                )

                LyricsLayoutControls(
                    clickToSeek = settings.lyricsClickToSeek,
                    progressiveBlur = settings.lyricsProgressiveBlur,
                    showTranslations = settings.lyricsShowTranslations,
                    showBackgroundLines = settings.lyricsShowBackgroundLines,
                    accent = accent,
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
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Sync",
                            color = colorScheme.onSurfaceVariant,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        TextButton(onClick = { onAdjustOffset(-200L) }) {
                            Text("-0.2s", color = colorScheme.onSurface.copy(alpha = 0.88f), fontSize = 11.5.sp)
                        }
                        Text(
                            text = String.format("%+.1fs", offsetMs / 1000f),
                            color = if (offsetMs != 0L) accent else colorScheme.onSurfaceVariant,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onAdjustOffset(0L) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                        TextButton(onClick = { onAdjustOffset(200L) }) {
                            Text("+0.2s", color = colorScheme.onSurface.copy(alpha = 0.88f), fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }

        // Scrollable word-synced lyrics viewport with vertical edge fade mask
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            val density = LocalDensity.current
            val viewportHeight = maxHeight
            val viewportHeightPx = with(density) { viewportHeight.toPx() }
            val anchorFraction = lyricsTextPositionAnchor(settings.lyricsTextPosition)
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

            when {
                loading && lyrics.isEmpty() -> {
                    LyricsLoadingPlaceholder(
                        textColor = colorScheme.onSurface,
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
                                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(38.dp),
                            )
                            Text(
                                text = "No lyrics available for this track",
                                color = colorScheme.onSurfaceVariant,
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
                            .lyricsProgressiveBlur(enabled = !loading)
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
                            }
                            .lyricsKeepAliveViewport(keepAlivePx),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = contentTopPadding,
                            bottom = contentBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(LYRICS_ITEM_SPACING),
                    ) {
                        if (activeIndex < 0 && introGap != null) {
                            item(key = "il_intro_dots") {
                                LyricsGapIndicator(
                                    gap = introGap,
                                    currentPositionMs = { syncedPosMs },
                                    visible = syncedPosMs in introGap.gapStartMs..introGap.gapEndMs,
                                    isPlaying = isPlaying,
                                    color = progressColor,
                                    trackColor = progressTrackColor,
                                    waveColors = progressWaveColors,
                                    glowEnabled = progressWaveColors.size >= 2,
                                    isDarkSurface = isDarkSurface,
                                    reducedMotion = reducedMotion,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        itemsIndexed(
                            items = lyrics,
                            key = { idx, l -> "il_lyr_${idx}_${l.startMs}" },
                            contentType = { _, _ -> "il_lyric_line" },
                        ) { idx, line ->
                            val isActive = idx in activeIndicesSet
                            val dist = if (activeIndicesSet.isNotEmpty()) {
                                activeIndicesSet.minOf { abs(idx - it) }
                            } else idx + 1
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

                            // Singer-aware per-line override; shadows the global alignment below.
                            val lineAlignment = lineAlignments[idx] ?: alignment
                            val boxAlign = when (lineAlignment) {
                                LyricsAlignment.START -> Alignment.CenterStart
                                LyricsAlignment.CENTER -> Alignment.Center
                                LyricsAlignment.END -> Alignment.CenterEnd
                            }
                            val colAlign = when (lineAlignment) {
                                LyricsAlignment.START -> Alignment.Start
                                LyricsAlignment.CENTER -> Alignment.CenterHorizontally
                                LyricsAlignment.END -> Alignment.End
                            }
                            val textAlign = when (lineAlignment) {
                                LyricsAlignment.START -> TextAlign.Start
                                LyricsAlignment.CENTER -> TextAlign.Center
                                LyricsAlignment.END -> TextAlign.End
                            }
                            val originX = when (lineAlignment) {
                                LyricsAlignment.START -> 0f
                                LyricsAlignment.CENTER -> 0.5f
                                LyricsAlignment.END -> 1f
                            }
                            val alignment = lineAlignment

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
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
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
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (isActive) {
                                            AnimatedGlyphLyrics(
                                                line = line,
                                                positionMs = syncedPosMs,
                                                accent = accent,
                                                fontSize = fittedActiveFont,
                                                alignment = alignment,
                                                style = wordStyle,
                                                maxLines = Int.MAX_VALUE,
                                                lineHeightMultiplier = lineSpacing,
                                                backgroundText = if (settings.lyricsShowBackgroundLines) {
                                                    line.backgroundText
                                                } else null,
                                            )
                                        } else {
                                            Text(
                                                text = line.text,
                                                color = inactiveLineColor,
                                                fontFamily = LocalAlloFontFamily.current,
                                                fontSize = fittedInactiveFont.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = textAlign,
                                                lineHeight = (fittedInactiveFont * lineSpacing).sp,
                                                maxLines = Int.MAX_VALUE,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        if (romanized != null) {
                                            Text(
                                                text = romanized,
                                                color = colorScheme.secondary.copy(alpha = if (isActive) 0.85f else 0.50f),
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
                                                color = lerp(colorScheme.onSurface, colorScheme.tertiary, 0.28f)
                                                    .copy(alpha = if (isActive) 0.92f else 0.56f),
                                                fontSize = (inactiveFont * 0.82f).sp,
                                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                textAlign = textAlign,
                                                lineHeight = (inactiveFont * 1.08f).sp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .lyricsTranslatingShimmer(active = translating),
                                            )
                                        }
                                        if (idx == activeIndex && activeGap != null) {
                                            LyricsGapIndicator(
                                                gap = activeGap,
                                                currentPositionMs = { syncedPosMs },
                                                visible = activeGapVisible,
                                                isPlaying = isPlaying,
                                                color = progressColor,
                                                trackColor = progressTrackColor,
                                                waveColors = progressWaveColors,
                                                glowEnabled = progressWaveColors.size >= 2,
                                                isDarkSurface = isDarkSurface,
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
                        .background(colorScheme.primary)
                        .border(1.dp, colorScheme.onPrimary.copy(alpha = 0.22f), CircleShape)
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
                        tint = colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Re-sync",
                        color = colorScheme.onPrimary,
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
    val colorScheme = MaterialTheme.colorScheme
    val litColor = lerp(colorScheme.onSurface, colorScheme.secondary, 0.24f)
    val dimColor = lerp(colorScheme.onSurfaceVariant, accent, 0.14f).copy(alpha = 0.44f)
    val glowColor = lerp(accent, colorScheme.tertiary, 0.25f)

    if (line.words.isEmpty()) {
        val dur = (line.endMs - line.startMs).coerceAtLeast(1L)
        val frac = ((positionMs - line.startMs).toFloat() / dur).coerceIn(0f, 1f)
        val edgeStart = (frac - 0.12f).coerceIn(0f, 1f)
        val edgeEnd = (frac + 0.08f).coerceIn(0f, 1f)
        Text(
            text = line.text,
            style = TextStyle(
                brush = Brush.horizontalGradient(
                    0f to litColor,
                    edgeStart to litColor,
                    edgeEnd to dimColor,
                    1f to dimColor,
                ),
                fontFamily = LocalAlloFontFamily.current,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = textAlign,
                lineHeight = (fontSize * 1.24f).sp,
                shadow = Shadow(
                    color = glowColor.copy(alpha = 0.18f),
                    offset = Offset.Zero,
                    blurRadius = 9f,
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
                    current -> litColor
                    reached -> litColor.copy(alpha = 0.96f)
                    else -> dimColor
                },
                animationSpec = tween(100, easing = FastOutSlowInEasing),
                label = "il_word_color_$idx",
            )
            val wordShadow = if (current || reached) {
                Shadow(
                    color = glowColor.copy(alpha = if (current) 0.24f else 0.09f),
                    offset = Offset.Zero,
                    blurRadius = if (current) 10f else 5f,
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
                        lit = litColor,
                        dim = dimColor,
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
