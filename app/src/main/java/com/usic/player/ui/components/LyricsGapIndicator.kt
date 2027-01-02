/*
 * LyricsGapIndicator.kt — Metrolist-style instrumental/vocal-break progress ring.
 * Adapted from Metrolist (GPL-3.0):
 *   - lyrics/IntervalIndicator.kt (show/hide animation and stepped progress semantics)
 *   - lyrics/LyricsListIndexing.kt (LYRICS_GAP_* thresholds)
 */
package com.usic.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usic.player.model.LyricLine
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val LYRICS_GAP_MIN_MS = 7000L
internal const val LYRICS_GAP_START_LAG_MS = 310L
internal const val LYRICS_GAP_END_LEAD_MS = 800L

private val GapEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
private const val GAP_SHOW_DELAY_MS = 300L
private const val GAP_FADE_MS = 200
private const val GAP_HIDE_FADE_DELAY_MS = 500L
private const val GAP_ENDED_MS = 800
internal const val LYRICS_GAP_CLOSE_MS = 850L
private const val PROGRESS_SEMANTICS_STEPS = 100

internal val LyricsGapIndicatorHeight = 72.dp

internal data class LyricGap(
    val gapStartMs: Long,
    val gapEndMs: Long,
    val afterLineIndex: Int,
)

/**
 * End of the sung portion of [line]. Line-synced Utmusic lyrics often stretch `line.endMs`
 * to the next line's start, so prefer the last word's end when word timings exist.
 */
internal fun lyricVocalEndMs(line: LyricLine): Long {
    val lineEnd = line.endMs.coerceAtLeast(line.startMs)
    val lastWordEnd = line.words.maxOfOrNull { it.endMs }
    return if (lastWordEnd != null && lastWordEnd > line.startMs) {
        minOf(lineEnd, lastWordEnd)
    } else {
        lineEnd
    }
}

internal fun lyricGapAfterLine(lyrics: List<LyricLine>, lineIndex: Int): LyricGap? {
    if (lineIndex !in lyrics.indices) return null
    val next = lyrics.getOrNull(lineIndex + 1) ?: return null
    val vocalEnd = lyricVocalEndMs(lyrics[lineIndex])
    if (next.startMs - vocalEnd < LYRICS_GAP_MIN_MS) return null
    val gapStart = vocalEnd + LYRICS_GAP_START_LAG_MS
    val gapEnd = next.startMs - LYRICS_GAP_END_LEAD_MS
    if (gapEnd <= gapStart) return null
    return LyricGap(gapStart, gapEnd, lineIndex)
}

internal fun lyricIntroGap(lyrics: List<LyricLine>): LyricGap? {
    val firstStart = lyrics.firstOrNull()?.startMs ?: return null
    if (firstStart < LYRICS_GAP_MIN_MS) return null
    val gapStart = 0L
    val gapEnd = firstStart - LYRICS_GAP_END_LEAD_MS
    if (gapEnd <= gapStart) return null
    return LyricGap(gapStart, gapEnd, -1)
}

internal fun lyricGapForActiveLine(lyrics: List<LyricLine>, activeIndex: Int): LyricGap? =
    if (activeIndex < 0) lyricIntroGap(lyrics) else lyricGapAfterLine(lyrics, activeIndex)

/** True while the gap ring's layout height is expanded, including its close animation. */
internal fun lyricGapRingExpanded(gap: LyricGap?, positionMs: Long): Boolean =
    gap != null &&
        positionMs >= gap.gapStartMs &&
        positionMs <= gap.gapEndMs + LYRICS_GAP_CLOSE_MS

/**
 * Circular wavy determinate ring shown between lyric lines during long instrumental breaks.
 * The ring expands/collapses its layout height, and the wave animates only while [isPlaying].
 */
@Composable
internal fun LyricsGapIndicator(
    gap: LyricGap,
    currentPositionMs: () -> Long,
    visible: Boolean,
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = color.copy(alpha = 0.30f),
    waveColors: List<Color> = emptyList(),
    glowEnabled: Boolean = waveColors.size >= 2,
    isDarkSurface: Boolean = true,
    reducedMotion: Boolean = rememberLyricsReducedMotion(),
    animateClose: Boolean = true,
    onLayoutShift: (Float) -> Unit = {},
    ringSize: Dp = 36.dp,
    containerHeight: Dp = LyricsGapIndicatorHeight,
    bottomPadding: Dp = 16.dp,
) {
    val animAlpha = remember { Animatable(0f) }
    val animScale = remember { Animatable(if (visible) 1f else 0f) }
    var open by remember { mutableStateOf(visible) }

    LaunchedEffect(visible, animateClose, reducedMotion) {
        if (reducedMotion) {
            open = visible
            animAlpha.snapTo(if (visible) 1f else 0f)
            animScale.snapTo(if (visible) 1f else 0f)
            return@LaunchedEffect
        }
        if (visible) {
            open = true
            animScale.snapTo(1f)
            delay(GAP_SHOW_DELAY_MS)
            animAlpha.animateTo(1f, tween(GAP_FADE_MS, easing = GapEase))
        } else if (animateClose) {
            coroutineScope {
                if (animAlpha.value > 0f) {
                    launch {
                        delay(GAP_HIDE_FADE_DELAY_MS)
                        animAlpha.animateTo(0f, tween(GAP_FADE_MS, easing = GapEase))
                    }
                }
                launch {
                    animScale.snapTo(1f)
                    animScale.animateTo(
                        0f,
                        keyframes {
                            durationMillis = GAP_ENDED_MS
                            1f at 0 using GapEase
                            1.2f at (GAP_ENDED_MS * 35 / 100) using GapEase
                            0f at GAP_ENDED_MS
                        },
                    )
                }
            }
            delay(LYRICS_GAP_CLOSE_MS - GAP_ENDED_MS)
            open = false
        } else {
            animAlpha.snapTo(0f)
            animScale.snapTo(0f)
            open = false
        }
    }

    val expanded = visible || open
    val hasVisibleRing by remember { derivedStateOf { animAlpha.value > 0f } }
    val latestPositionMs by rememberUpdatedState(currentPositionMs)
    val exactProgress = remember(gap.gapStartMs, gap.gapEndMs) {
        {
            val span = gap.gapEndMs - gap.gapStartMs
            if (span > 0L) {
                ((latestPositionMs() - gap.gapStartMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
    }
    val progressStep = remember(exactProgress) {
        derivedStateOf { (exactProgress() * PROGRESS_SEMANTICS_STEPS).toInt() }
    }
    val drawingRing = remember { booleanArrayOf(false) }
    val lastLayoutH = remember { intArrayOf(-1) }

    Box(
        modifier = modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val layoutH = if (expanded) placeable.height else 0
                if (lastLayoutH[0] >= 0 && lastLayoutH[0] != layoutH) {
                    onLayoutShift((layoutH - lastLayoutH[0]).toFloat())
                }
                lastLayoutH[0] = layoutH
                layout(placeable.width, layoutH) { placeable.place(0, 0) }
            }
            .height(containerHeight)
            .padding(bottom = bottomPadding)
            .graphicsLayer {
                alpha = animAlpha.value
                clip = false
            },
        contentAlignment = Alignment.Center,
    ) {
        if (hasVisibleRing) {
            WavyCircularProgressIndicator(
                progress = {
                    if (drawingRing[0]) {
                        exactProgress()
                    } else {
                        progressStep.value
                        Snapshot.withoutReadObservation(exactProgress)
                    }
                },
                animateWave = isPlaying && visible,
                modifier = Modifier
                    .size(ringSize)
                    .graphicsLayer {
                        alpha = animAlpha.value
                        scaleX = animScale.value
                        scaleY = animScale.value
                    }
                    .drawWithContent {
                        exactProgress()
                        drawingRing[0] = true
                        try {
                            drawContent()
                        } finally {
                            drawingRing[0] = false
                        }
                    },
                color = color,
                trackColor = trackColor,
                waveColors = waveColors,
                glowEnabled = glowEnabled,
                isDarkSurface = isDarkSurface,
            )
        }
    }
}
