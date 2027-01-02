/*
 * LyricsMotionEngine.kt — Utmusic lyrics motion engine v2.
 * Adapted from Metrolist (GPL-3.0):
 *   - scroll easing + analytic spring + stagger/flip shifter:
 *       Metrolist LyricsScrollAnimation.kt (YouLyPlus easing/spring, MIT)
 *   - line look animation: Metrolist Lines.kt
 *   - autosize-to-fit: Metrolist Lines.kt (fittedLyricStyle)
 *   - Braccato word animation: Metrolist Braccato.kt (Braccato, MIT)
 *   - pinch-to-zoom: Metrolist LyricsView.kt
 *   - reduced motion: MotionDurationScale == 0 -> snap instead of animate
 */
package com.usic.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.lyrics.sungFraction
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.LyricsAlignment
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.model.LyricsTextSize
import com.usic.player.ui.theme.LocalAlloFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ---------------------------------------------------------------------------
// 0. Reduced motion + text sizing constants
// ---------------------------------------------------------------------------

/** True when the system animator scale is 0 ("Remove animations"). */
@Composable
fun rememberLyricsReducedMotion(): Boolean {
    val scope = rememberCoroutineScope()
    val scale = scope.coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    return scale == 0f
}

const val LYRICS_TEXT_SIZE_MIN_SP = 12f
const val LYRICS_TEXT_SIZE_MAX_SP = 44f
const val LYRICS_TEXT_SIZE_DEFAULT_SP = 35f
const val LYRICS_AUTOSIZE_MIN_RATIO = 0.62f
const val LYRICS_AUTOSIZE_MAX_LINES = 6
private const val AUTO_SIZE_STEP_SP = 0.25f

/** S/M/L/XL presets map onto the continuous `lyricsTextSizeSp` setting. */
fun LyricsTextSize.defaultSp(): Float = when (this) {
    LyricsTextSize.SMALL -> 21f
    LyricsTextSize.MEDIUM -> 25f
    LyricsTextSize.LARGE -> 30f
    LyricsTextSize.XLARGE -> LYRICS_TEXT_SIZE_DEFAULT_SP
}

// ---------------------------------------------------------------------------
// 1. Scroll motion primitives (Metrolist / YouLyPlus)
// ---------------------------------------------------------------------------

/** Cubic-bezier curve Metrolist uses for lyric auto-scroll (YouLyPlus). */
val LyPlusScrollEasing: Easing = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)

/** Analytic spring response: reaches peak at [peakMs] with slight overshoot, then settles to 1. */
class LyPlusSpring(
    private val peakMs: Float,
    zeta: Float = 0.78f,
    settleRatio: Float = 1.5f,
) {
    private val tailMs = peakMs * settleRatio
    private val peakValue: Float
    val totalMs: Float = peakMs + tailMs

    init {
        val peakS = peakMs.coerceAtLeast(1f) / 1000.0
        val omegaD = PI / peakS
        val omega0 = omegaD / sqrt(1.0 - zeta * zeta)
        val decayRate = zeta * omega0
        val dt = 1.0 / 120.0
        var pv = 1.0
        var t = 0.0
        while (t <= peakS) {
            pv = 1.0 - exp(-decayRate * t) * (cos(omegaD * t) + (decayRate / omegaD) * sin(omegaD * t))
            t += dt
        }
        peakValue = pv.toFloat()
    }

    fun value(tMs: Float): Float = when {
        tMs <= 0f -> 0f
        tMs >= totalMs -> 1f
        tMs < peakMs -> peakValue * LyPlusScrollEasing.transform(tMs / peakMs)
        else -> {
            val u = (tMs - peakMs) / tailMs
            1f + (peakValue - 1f) * 0.5f * (1f + cos(PI.toFloat() * u))
        }
    }
}

private val lySpringCache = ConcurrentHashMap<Long, LyPlusSpring>()

fun lyPlusSpringFor(durationMs: Long, zeta: Float = 0.78f): LyPlusSpring {
    val durKey = (durationMs.coerceAtLeast(1L) + 5L) / 10L * 10L
    val clampedZeta = zeta.coerceIn(0.3f, 0.97f)
    val zetaKey = (clampedZeta * 100f).roundToInt().toLong()
    val key = (durKey shl 16) or (zetaKey and 0xFFFFL)
    return lySpringCache[key] ?: LyPlusSpring(durKey.toFloat(), clampedZeta).also { lySpringCache[key] = it }
}

// ---------------------------------------------------------------------------
// 2. Per-line scroll stagger / flip (Metrolist LyricsScrollAnimation.kt)
// ---------------------------------------------------------------------------

private const val MAX_STAGGER_STEPS = 12
private const val SUPPRESS_TAIL_MS = 250L
private const val DEFAULT_FLIP_DURATION_MS = 560L
private const val MIN_FLIP_DISTANCE_PX = 0.5f
private const val SCROLL_DELAY_INCREMENT_RATIO = 0.085f
private const val SHIFT_RING = 32
private const val LYRICS_FORCED_SCROLL_MS = 640L
private const val MAX_PRE_CENTER_STAGGER_LINES = 6
private const val FORCED_LEAD_VIEWPORT_RATIO = 0.35f

/** Step counter used by [LyricsScrollStagger]. */
class LyricsScrollStagger(
    private val scrollingDown: Boolean,
    private val referenceIndex: Int,
    val durationMs: Long,
    val delayIncrementMs: Float,
    private val linesBefore: IntArray,
    private val staggerAfterIndex: Int = referenceIndex,
    val zeta: Float = 0.78f,
    private val maxSteps: Int = MAX_STAGGER_STEPS,
) {
    fun steps(index: Int): Int {
        val last = linesBefore.size - 1
        if (last < 0) return 0
        val steps =
            if (scrollingDown) {
                if (index <= staggerAfterIndex) {
                    0
                } else {
                    linesBefore[(index + 1).coerceAtMost(last)] -
                        linesBefore[(staggerAfterIndex + 1).coerceIn(0, last)]
                }
            } else {
                if (index >= referenceIndex) {
                    0
                } else {
                    linesBefore[(referenceIndex + 1).coerceAtMost(last)] -
                        linesBefore[(index + 1).coerceAtMost(last)]
                }
            }
        return steps.coerceIn(0, maxSteps)
    }
}

/** Per-item visual flip layer: keeps the LazyColumn layout put and animates translationY. */
class LyricsItemFlip {
    var lastTop = Float.NaN
    var lastIndex = 0
    var stagedOffset by mutableFloatStateOf(0f)
    var seenResetSeq = 0L
    var seenShiftSeq = 0L
    var lastHeightPx = Float.NaN
    private var layers by mutableStateOf<List<FlipLayer>>(emptyList())

    private class FlipLayer(
        val offset: Float,
        val progress: Animatable<Float, AnimationVector1D>,
    ) {
        var job: Job? = null
        fun translation(): Float = offset * (1f - progress.value)
    }

    fun translation(): Float {
        val current = layers
        var sum = stagedOffset
        for (i in current.indices) sum += current[i].translation()
        return sum
    }

    fun clearLayers() {
        stagedOffset = 0f
        val current = layers
        if (current.isNotEmpty()) {
            layers = emptyList()
            for (i in current.indices) current[i].job?.cancel()
        }
    }

    fun reset(top: Float) {
        lastTop = top
        clearLayers()
    }

    fun add(
        scope: CoroutineScope,
        offset: Float,
        delayMs: Float,
        spring: LyPlusSpring,
        elapsedMs: Float = 0f,
    ) {
        if (abs(offset) < MIN_FLIP_DISTANCE_PX) return
        val wait = (delayMs - elapsedMs).coerceAtLeast(0f)
        val duration = spring.totalMs.roundToInt().coerceAtLeast(1)
        val easing = Easing { f -> spring.value(f * spring.totalMs) }
        val layer = FlipLayer(offset, Animatable(0f))
        layers = layers + layer
        layer.job =
            scope.launch {
                try {
                    layer.progress.animateTo(
                        1f,
                        tween(duration, wait.roundToInt(), easing),
                    )
                } finally {
                    layers = layers - layer
                }
            }
    }
}

@Stable
class LyricsScrollShifter {
    private val originNs = System.nanoTime()
    private var scope: CoroutineScope? = null
    private var suppressedUntilMs = 0f
    private var stagger: LyricsScrollStagger? = null
    private var txStartMs = 0f
    private var txEndMs = 0f
    private var lastDurationMs = DEFAULT_FLIP_DURATION_MS
    private var lastZeta = 0.78f
    private var resetSeq by mutableLongStateOf(0L)
    private val stagedFlips = LinkedHashSet<LyricsItemFlip>()
    private val shiftIndex = IntArray(SHIFT_RING) { -1 }
    private val shiftDelta = FloatArray(SHIFT_RING)
    private val shiftSeqAt = LongArray(SHIFT_RING)
    private var shiftSeq = 0L

    /** When true, flips snap (no animation). Synced from [rememberLyricsScrollFlip]. */
    var reducedMotion: Boolean = false

    var isStaging: Boolean = false
        private set

    val hasStagedOffsets: Boolean get() = stagedFlips.isNotEmpty()
    val scrollDurationMs: Long get() = lastDurationMs
    val scrollZeta: Float get() = lastZeta
    val isSuppressed: Boolean get() = nowMs() < suppressedUntilMs
    val isRunning: Boolean get() = stagger != null && nowMs() < txEndMs

    private fun nowMs(): Float = (System.nanoTime() - originNs) / 1_000_000f

    fun translationFor(flip: LyricsItemFlip): Float {
        if (reducedMotion) {
            flip.seenResetSeq = resetSeq
            stagedFlips.remove(flip)
            flip.clearLayers()
            return 0f
        }
        val currentReset = resetSeq
        if (flip.seenResetSeq != currentReset || nowMs() < suppressedUntilMs) {
            flip.seenResetSeq = currentReset
            stagedFlips.remove(flip)
            flip.clearLayers()
            return 0f
        }
        return flip.translation()
    }

    fun beginStaging() {
        if (nowMs() < suppressedUntilMs) return
        isStaging = true
    }

    private fun clearStaged() {
        isStaging = false
        if (stagedFlips.isNotEmpty()) {
            for (flip in stagedFlips) {
                flip.stagedOffset = 0f
            }
            stagedFlips.clear()
        }
    }

    fun cancelStaging() {
        commitStaged()
    }

    fun commitStaged() {
        isStaging = false
        if (stagedFlips.isEmpty()) return
        val sc = scope
        val now = nowMs()
        if (sc == null || now < suppressedUntilMs) {
            clearStaged()
            return
        }
        val running = stagger?.takeIf { now < txEndMs }
        val elapsedMs = if (running != null) (now - txStartMs).coerceAtLeast(0f) else 0f
        val duration = running?.durationMs ?: lastDurationMs
        val zeta = running?.zeta ?: lastZeta
        val spring = lyPlusSpringFor(duration, zeta)
        val toCommit = stagedFlips.toList()
        stagedFlips.clear()
        for (flip in toCommit) {
            val offset = flip.stagedOffset
            flip.stagedOffset = 0f
            if (reducedMotion) {
                flip.clearLayers()
                continue
            }
            if (abs(offset) >= MIN_FLIP_DISTANCE_PX) {
                val delayMs =
                    if (running != null) running.steps(flip.lastIndex) * running.delayIncrementMs else 0f
                flip.add(
                    scope = sc,
                    offset = offset,
                    delayMs = delayMs,
                    spring = spring,
                    elapsedMs = elapsedMs,
                )
            }
        }
    }

    fun arm(stagger: LyricsScrollStagger) {
        isStaging = false
        lastDurationMs = stagger.durationMs
        lastZeta = stagger.zeta
        val now = nowMs()
        if (now < suppressedUntilMs || reducedMotion) {
            clearStaged()
            return
        }
        this.stagger = stagger
        txStartMs = now
        txEndMs =
            now + MAX_STAGGER_STEPS * stagger.delayIncrementMs +
                lyPlusSpringFor(stagger.durationMs, stagger.zeta).totalMs
    }

    fun recordLayoutShift(index: Int, flip: LyricsItemFlip, heightPx: Float) {
        val prev = flip.lastHeightPx
        flip.lastHeightPx = heightPx
        if (prev.isNaN()) return
        val delta = heightPx - prev
        if (abs(delta) < MIN_FLIP_DISTANCE_PX) return
        shiftSeq++
        val slot = (shiftSeq % SHIFT_RING).toInt()
        shiftIndex[slot] = index
        shiftDelta[slot] = delta
        shiftSeqAt[slot] = shiftSeq
    }

    private fun consumeLayoutShift(index: Int, seenSeq: Long): Float {
        var sum = 0f
        for (slot in 0 until SHIFT_RING) {
            if (shiftSeqAt[slot] > seenSeq && shiftIndex[slot] in 0 until index) {
                sum += shiftDelta[slot]
            }
        }
        return sum
    }

    fun onPlacedWhileScrolling(
        flip: LyricsItemFlip,
        index: Int,
        top: Float,
        heightPx: Float,
    ) {
        val shift = consumeLayoutShift(index, flip.seenShiftSeq)
        flip.seenShiftSeq = shiftSeq
        flip.lastTop = top
        flip.lastIndex = index
        flip.seenResetSeq = resetSeq
        if (flip.stagedOffset != 0f) {
            flip.stagedOffset = 0f
            stagedFlips.remove(flip)
        }
        val sc = scope ?: return
        if (!reducedMotion && abs(shift) >= MIN_FLIP_DISTANCE_PX && !isStaging) {
            flip.add(
                scope = sc,
                offset = -shift,
                delayMs = 0f,
                spring = lyPlusSpringFor(lastDurationMs, lastZeta),
            )
        }
    }

    fun suppress(forMs: Long) {
        clearStaged()
        val tail = if (forMs > 0L) SUPPRESS_TAIL_MS else 0L
        suppressedUntilMs = maxOf(suppressedUntilMs, nowMs() + forMs + tail)
        stagger = null
        resetSeq++
    }

    fun clearSuppression() {
        suppressedUntilMs = 0f
    }

    fun onPlaced(
        flip: LyricsItemFlip,
        index: Int,
        top: Float,
        enabled: Boolean,
        heightPx: Float,
    ) {
        val now = nowMs()
        flip.seenResetSeq = resetSeq
        flip.seenShiftSeq = shiftSeq
        flip.lastHeightPx = heightPx
        flip.lastIndex = index
        if (!enabled || reducedMotion || now < suppressedUntilMs) {
            stagedFlips.remove(flip)
            flip.reset(top)
            return
        }
        val last = flip.lastTop
        flip.lastTop = top
        val sc = scope ?: return
        if (last.isNaN()) return
        val delta = last - top
        if (isStaging) {
            if (abs(delta) >= MIN_FLIP_DISTANCE_PX) {
                flip.stagedOffset += delta
                stagedFlips.add(flip)
            }
            return
        }
        val totalDelta = flip.stagedOffset + delta
        flip.stagedOffset = 0f
        stagedFlips.remove(flip)
        if (abs(totalDelta) < MIN_FLIP_DISTANCE_PX) return

        val running = stagger?.takeIf { now < txEndMs }
        val delayMs =
            if (running != null) running.steps(index) * running.delayIncrementMs else 0f
        val elapsedMs = if (running != null) (now - txStartMs).coerceAtLeast(0f) else 0f
        val duration = running?.durationMs ?: lastDurationMs
        val zeta = running?.zeta ?: lastZeta
        flip.add(
            scope = sc,
            offset = totalDelta,
            delayMs = delayMs,
            spring = lyPlusSpringFor(duration, zeta),
            elapsedMs = elapsedMs,
        )
    }

    suspend fun runClock() {
        coroutineScope {
            scope = this
            try {
                awaitCancellation()
            } finally {
                scope = null
            }
        }
    }
}

/** Creates the shifter for a lyrics list and keeps its scope alive while composed. */
@Composable
fun rememberLyricsScrollFlip(lyrics: List<LyricLine>): LyricsScrollShifter {
    val shifter = remember(lyrics) { LyricsScrollShifter() }
    val reducedMotion = rememberLyricsReducedMotion()
    shifter.reducedMotion = reducedMotion
    LaunchedEffect(shifter) { shifter.runClock() }
    return shifter
}

/**
 * Per-item flip modifier. Apply to each LazyColumn lyric item after `.fillMaxWidth()`.
 * Uses onPlaced + graphicsLayer translationY exactly like Metrolist's LyricsView item.
 */
@Composable
fun Modifier.lyricsScrollFlipItem(
    shifter: LyricsScrollShifter,
    index: Int,
    autoScroll: Boolean,
): Modifier {
    val flip = remember { LyricsItemFlip() }
    val currentIndex by rememberUpdatedState(index)
    val currentAutoScroll by rememberUpdatedState(autoScroll)
    return this
        .onPlaced { coords ->
            val top = coords.positionInParent().y
            val heightPx = coords.size.height.toFloat()
            if (currentAutoScroll) {
                shifter.onPlaced(flip, currentIndex, top, enabled = true, heightPx = heightPx)
            } else {
                shifter.recordLayoutShift(currentIndex, flip, heightPx)
                shifter.onPlacedWhileScrolling(flip, currentIndex, top, heightPx)
            }
        }
        .graphicsLayer {
            translationY = shifter.translationFor(flip)
        }
}

// ---------------------------------------------------------------------------
// 3. Auto scroll: instant scrollBy + staged stagger flips, with deadline
//    pre-scroll and reduced-motion snap (Metrolist-style)
// ---------------------------------------------------------------------------

/** Fraction of the lyrics viewport height where the active line is parked (Metrolist centers at 50%). */
const val LYRICS_SCROLL_ANCHOR = 0.5f

/** Metrolist keep-alive scroll zone, scaled by lyric text size. */
private const val LYRICS_KEEP_ALIVE_ZONE_BASE_DP = 350f
private const val LYRICS_KEEP_ALIVE_TEXT_SIZE_BASE_SP = 36f

/** Gap between lyric rows in both lyric views for clear XL grouping. */
val LYRICS_ITEM_SPACING = 24.dp

/**
 * Extra scroll range above and below the 50% anchor so the first and last lines can both be
 * centered, matching Metrolist's keep-alive zone.
 */
fun lyricsKeepAliveZoneDp(viewportHeight: Dp, textSizeSp: Float): Dp {
    val scaled = LYRICS_KEEP_ALIVE_ZONE_BASE_DP.dp *
        (textSizeSp / LYRICS_KEEP_ALIVE_TEXT_SIZE_BASE_SP).coerceAtLeast(1f)
    return minOf(scaled, viewportHeight)
}

/**
 * Measures the lyrics list with extra height above and below the visible viewport and offsets it
 * upward by the keep-alive zone, matching Metrolist's overscroll setup.
 */
fun Modifier.lyricsKeepAliveViewport(keepAlivePx: Int): Modifier = this.layout { measurable, constraints ->
    val viewportHeight = constraints.maxHeight
    val requestedHeight = (viewportHeight.toLong() + keepAlivePx.toLong() * 2L)
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()
    val placeable = measurable.measure(
        Constraints(
            minWidth = constraints.minWidth,
            maxWidth = constraints.maxWidth,
            minHeight = constraints.minHeight,
            maxHeight = requestedHeight,
        ),
    )
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(
            x = 0,
            y = -minOf(keepAlivePx, (placeable.height - constraints.maxHeight) / 2),
        )
    }
}

/**
 * Contiguous group of lyric lines active at [positionMs], containing [activeIndex].
 * Falls back to the single displayed line during gaps and for lyrics without end times.
 */
fun lyricActiveGroupIndices(
    lyrics: List<LyricLine>,
    activeIndex: Int,
    positionMs: Long,
): List<Int> {
    if (activeIndex !in lyrics.indices) return emptyList()
    if (lyrics.size == 1) return listOf(activeIndex)
    val active = BooleanArray(lyrics.size)
    var anyActive = false
    for (i in lyrics.indices) {
        val line = lyrics[i]
        val end = line.endMs
        if (end > line.startMs && line.startMs <= positionMs && positionMs < end) {
            active[i] = true
            anyActive = true
        }
    }
    if (!anyActive || !active[activeIndex]) return listOf(activeIndex)
    var start = activeIndex
    var end = activeIndex
    while (start > 0 && active[start - 1]) start--
    while (end < lyrics.lastIndex && active[end + 1]) end++
    return (start..end).toList()
}

private data class LyricsReflowSnapshot(
    val activeItemSize: Int,
    val visibleCount: Int,
    val visibleTotalSize: Int,
    val viewportWidth: Int,
    val viewportHeight: Int,
    val anchorFraction: Float,
    val keepAlivePx: Float,
    val gapInsetPx: Float,
    val itemSpacingPx: Float,
)

private fun LazyListState.targetScrollDelta(
    index: Int,
    activeIndices: List<Int>,
    anchorFraction: Float,
    itemSpacingPx: Float,
    viewportHeightPx: Float,
    keepAlivePx: Float,
    gapInsetPx: Float,
): Float? {
    val info = layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty() || viewportHeightPx <= 0f) return null
    val desiredCenter = info.viewportStartOffset + keepAlivePx + viewportHeightPx * anchorFraction
    val group = activeIndices.ifEmpty { listOf(index) }.toSet()
    val groupItems = visible.filter { it.index in group }
    if (groupItems.isNotEmpty() && groupItems.size == group.size) {
        val top = groupItems.minOf { it.offset }
        val bottom = groupItems.maxOf { it.offset + it.size } - gapInsetPx
        return (top + bottom) / 2f - desiredCenter
    }
    val target = visible.firstOrNull { it.index == index }
    if (target != null) {
        return target.offset + (target.size - gapInsetPx) / 2f - desiredCenter
    }
    val first = visible.first()
    val last = visible.last()
    val avg = visible.sumOf { it.size }.toFloat() / visible.size
    val avgStep = avg + itemSpacingPx
    val center = if (index > last.index) {
        last.offset + last.size + itemSpacingPx +
            (index - last.index - 1) * avgStep + avg / 2f
    } else {
        first.offset - (first.index - index) * avgStep + avg / 2f
    }
    return center - desiredCenter
}

/**
 * Metrolist-style lyric auto scroll:
 *  - active line group centered at the viewport anchor, with keep-alive padding on the list
 *  - instant `scrollBy` for the layout, per-line staggered spring flips for the visual motion
 *  - deadline pre-scroll so the next line is parked before it becomes active
 *  - instant snap on first placement and jumps > 5 lines
 *  - reduced motion (`MotionDurationScale == 0`) snaps the active line, no flips
 */
@Composable
fun LyricsAutoScrollEffect(
    listState: LazyListState,
    lyrics: List<LyricLine>,
    activeIndex: Int,
    positionMs: Long,
    enabled: Boolean,
    shifter: LyricsScrollShifter,
    reducedMotion: Boolean = false,
    anchorFraction: Float = LYRICS_SCROLL_ANCHOR,
    activeIndices: List<Int> = emptyList(),
    viewportHeightPx: Float,
    keepAlivePx: Float = 0f,
    gapInsetPx: Float = 0f,
    itemSpacingPx: Float = 0f,
    scrollDurationMs: (distance: Int) -> Int = { distance -> (560 + distance * 85).coerceIn(560, 920) },
) {
    val position by rememberUpdatedState(positionMs)
    val anchor by rememberUpdatedState(anchorFraction)
    val viewportHeight by rememberUpdatedState(viewportHeightPx)
    val keepAlive by rememberUpdatedState(keepAlivePx)
    val gapInset by rememberUpdatedState(gapInsetPx)
    val spacingPx by rememberUpdatedState(itemSpacingPx)
    val durationFor by rememberUpdatedState(scrollDurationMs)
    val reduced by rememberUpdatedState(reducedMotion)
    val linesBefore = remember(lyrics) { IntArray(lyrics.size + 1) { it } }
    var centeredIndex by remember(lyrics) { mutableIntStateOf(Int.MIN_VALUE) }
    var centeredGroup by remember(lyrics) { mutableStateOf<List<Int>>(emptyList()) }
    var needsInitialSnap by remember(lyrics) { mutableStateOf(true) }

    LaunchedEffect(listState, lyrics, enabled, activeIndex, activeIndices) {
        if (lyrics.isEmpty()) {
            centeredIndex = Int.MIN_VALUE
            needsInitialSnap = true
            return@LaunchedEffect
        }
        if (!enabled) {
            centeredIndex = Int.MIN_VALUE
            shifter.cancelStaging()
            return@LaunchedEffect
        }
        if (activeIndex !in lyrics.indices) {
            shifter.cancelStaging()
            if (needsInitialSnap) {
                if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
                needsInitialSnap = false
            }
            return@LaunchedEffect
        }
        if (shifter.isStaging) shifter.cancelStaging()
        var guard = 0
        while (listState.layoutInfo.viewportSize.height <= 0 && guard < 4) {
            withFrameNanos { }
            guard++
        }
        val viewportH = viewportHeight
        if (viewportH <= 0f) return@LaunchedEffect

        val activeGroup = activeIndices.ifEmpty {
            lyricActiveGroupIndices(lyrics, activeIndex, position)
        }
        val groupChanged = centeredGroup != activeGroup
        val reference =
            if (centeredIndex == Int.MIN_VALUE) listState.firstVisibleItemIndex else centeredIndex
        val distance = abs(activeIndex - reference)

        suspend fun snapToActive() {
            shifter.suppress(0L)
            listState.scrollToItem(index = activeIndex, scrollOffset = 0)
            repeat(2) { withFrameNanos { } }
            val snapDelta = listState.targetScrollDelta(activeIndex, activeGroup, anchor, spacingPx, viewportH, keepAlive, gapInset)
            if (snapDelta != null && abs(snapDelta) > 0.5f) {
                listState.scrollBy(snapDelta)
            }
        }

        if (needsInitialSnap) {
            snapToActive()
            centeredIndex = activeIndex
            centeredGroup = activeGroup
            needsInitialSnap = false
        } else if (distance > 5) {
            val delta = listState.targetScrollDelta(activeIndex, activeGroup, anchor, spacingPx, viewportH, keepAlive, gapInset)
            if (reduced || delta == null || abs(delta) <= 0.5f) {
                snapToActive()
            } else {
                val direction = if (delta >= 0f) 1f else -1f
                val leadPx = direction * viewportH * FORCED_LEAD_VIEWPORT_RATIO
                listState.scrollBy(delta - leadPx)
                shifter.suppress(LYRICS_FORCED_SCROLL_MS)
                listState.animateScrollBy(
                    value = leadPx,
                    animationSpec = tween(
                        durationMillis = LYRICS_FORCED_SCROLL_MS.toInt(),
                        easing = LyPlusScrollEasing,
                    ),
                )
            }
            centeredIndex = activeIndex
            centeredGroup = activeGroup
        } else if (centeredIndex != activeIndex || groupChanged) {
            val delta = listState.targetScrollDelta(activeIndex, activeGroup, anchor, spacingPx, viewportH, keepAlive, gapInset)
            if (delta != null && abs(delta) > 0.5f) {
                if (reduced) {
                    shifter.cancelStaging()
                    listState.scrollBy(delta)
                } else {
                    // Stage layout for two frames so the new active line's font/translation
                    // reflow is folded into the scroll distance and its flips, like Metrolist.
                    shifter.clearSuppression()
                    shifter.beginStaging()
                    repeat(2) { withFrameNanos { } }
                    val settledDelta =
                        listState.targetScrollDelta(
                            activeIndex,
                            activeGroup,
                            anchor,
                            spacingPx,
                            viewportH,
                            keepAlive,
                            gapInset,
                        ) ?: delta
                    val scrollingDown =
                        if (activeIndex != centeredIndex) activeIndex > centeredIndex
                        else settledDelta > 0f
                    val visible = listState.layoutInfo.visibleItemsInfo
                    val firstVisible = visible.firstOrNull()?.index ?: activeIndex
                    val lastVisible = visible.lastOrNull()?.index ?: activeIndex
                    val boundedFirst =
                        maxOf(firstVisible, activeIndex - MAX_PRE_CENTER_STAGGER_LINES)
                    val boundedLast =
                        minOf(lastVisible, activeIndex + MAX_PRE_CENTER_STAGGER_LINES)
                    val staggerReference =
                        if (scrollingDown) boundedFirst else boundedLast
                    val dur = durationFor(distance)
                    val zeta = if (abs(settledDelta) > viewportH * 0.5f) 0.90f else 0.88f
                    val stagger = LyricsScrollStagger(
                        scrollingDown = scrollingDown,
                        referenceIndex = staggerReference,
                        staggerAfterIndex = boundedFirst,
                        durationMs = dur.toLong(),
                        delayIncrementMs = dur * SCROLL_DELAY_INCREMENT_RATIO,
                        linesBefore = linesBefore,
                        zeta = zeta,
                        maxSteps = MAX_STAGGER_STEPS,
                    )
                    shifter.arm(stagger)
                    if (abs(settledDelta) > 0.5f) {
                        listState.scrollBy(settledDelta)
                    }
                    shifter.commitStaged()
                }
            }
            centeredIndex = activeIndex
            centeredGroup = activeGroup
        }

        if (reduced) return@LaunchedEffect

        // Reflow pass: continuously re-anchor and spring-reflow whenever active item height,
        // viewport size, text size, line spacing, gap indicator, or position anchor changes.
        launch {
            snapshotFlow {
                val info = listState.layoutInfo
                val visible = info.visibleItemsInfo
                LyricsReflowSnapshot(
                    activeItemSize = visible.firstOrNull { it.index == activeIndex }?.size ?: 0,
                    visibleCount = visible.size,
                    visibleTotalSize = visible.sumOf { it.size },
                    viewportWidth = info.viewportSize.width,
                    viewportHeight = info.viewportSize.height,
                    anchorFraction = anchor,
                    keepAlivePx = keepAlive,
                    gapInsetPx = gapInset,
                    itemSpacingPx = spacingPx,
                )
            }.distinctUntilChanged().collect { snap ->
                if (centeredIndex != activeIndex || shifter.isStaging) return@collect
                val liveViewportH = viewportHeight
                if (liveViewportH <= 0f) return@collect
                val group = activeIndices.ifEmpty {
                    lyricActiveGroupIndices(lyrics, activeIndex, position)
                }
                val residual = listState.targetScrollDelta(
                    activeIndex,
                    group,
                    snap.anchorFraction,
                    snap.itemSpacingPx,
                    liveViewportH,
                    snap.keepAlivePx,
                    snap.gapInsetPx,
                )
                if (residual != null && abs(residual) > 1f) {
                    if (!shifter.isRunning && !shifter.isSuppressed) {
                        val visible = listState.layoutInfo.visibleItemsInfo
                        val firstVisible = visible.firstOrNull()?.index ?: activeIndex
                        val boundedFirst =
                            maxOf(firstVisible, activeIndex - MAX_PRE_CENTER_STAGGER_LINES)
                        val dur = (480L + (abs(residual) / liveViewportH * 220f).toLong())
                            .coerceIn(480L, 740L)
                        val stagger = LyricsScrollStagger(
                            scrollingDown = residual >= 0f,
                            referenceIndex = activeIndex,
                            staggerAfterIndex = boundedFirst,
                            durationMs = dur,
                            delayIncrementMs = dur * 0.045f,
                            linesBefore = linesBefore,
                            zeta = 0.88f,
                            maxSteps = MAX_STAGGER_STEPS,
                        )
                        shifter.beginStaging()
                        shifter.arm(stagger)
                        listState.scrollBy(residual)
                        shifter.commitStaged()
                    } else {
                        listState.scrollBy(residual)
                        shifter.commitStaged()
                    }
                }
            }
        }

        // Deadline pre-scroll toward following lines.
        var next = centeredIndex + 1
        while (isActive && next in lyrics.indices) {
            val dist = abs(next - centeredIndex.coerceAtLeast(0)).coerceAtLeast(1)
            val dur = durationFor(dist)
            val waitMs = lyrics[next].startMs - position - dur
            if (waitMs > 0L) {
                delay(waitMs.coerceAtMost(400L))
                continue
            }
            if (position > lyrics[next].endMs + 500L) break
            val nextGroup = lyricActiveGroupIndices(lyrics, next, lyrics[next].startMs)
            val delta = listState.targetScrollDelta(next, nextGroup, anchor, spacingPx, viewportH, keepAlive, gapInset)
            if (delta != null && abs(delta) > 0.5f) {
                val visible = listState.layoutInfo.visibleItemsInfo
                val firstVisible = visible.firstOrNull()?.index ?: next
                val lastVisible = visible.lastOrNull()?.index ?: next
                val boundedFirst = maxOf(firstVisible, next - MAX_PRE_CENTER_STAGGER_LINES)
                val boundedLast = minOf(lastVisible, next + MAX_PRE_CENTER_STAGGER_LINES)
                val scrollingDown = next > centeredIndex
                val stagger = LyricsScrollStagger(
                    scrollingDown = scrollingDown,
                    referenceIndex = if (scrollingDown) boundedFirst else boundedLast,
                    staggerAfterIndex = boundedFirst,
                    durationMs = dur.toLong(),
                    delayIncrementMs = dur * SCROLL_DELAY_INCREMENT_RATIO,
                    linesBefore = linesBefore,
                    zeta = 0.88f,
                    maxSteps = MAX_STAGGER_STEPS,
                )
                shifter.clearSuppression()
                shifter.beginStaging()
                shifter.arm(stagger)
                listState.scrollBy(delta)
                shifter.commitStaged()
            }
            centeredIndex = next
            centeredGroup = nextGroup
            next = centeredIndex + 1
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Line transition animation (Metrolist LineLook: alpha + spring scale + blur)
// ---------------------------------------------------------------------------

@Composable
fun Modifier.lyricsLineMotion(
    active: Boolean,
    distance: Int,
    originX: Float = 0.5f,
    focusedAlpha: Float = 0.38f,
    blurInactive: Boolean = true,
    label: String = "lyricsLineMotion",
): Modifier {
    val reducedMotion = rememberLyricsReducedMotion()
    val targetAlpha = if (active) 1f else focusedAlpha
    val targetScale = when {
        active -> 1f
        else -> when (distance) {
            0, 1 -> 0.97f
            2, 3 -> 0.93f
            4 -> 0.90f
            else -> 0.86f
        }
    }
    val targetBlur = if (blurInactive && !active) (distance.coerceIn(1, 4) * 0.4f) else 0f
    val springSpec = remember { lyPlusSpringFor(540L, 0.86f) }
    val scaleEasing = remember(springSpec) { Easing { f -> springSpec.value(f * springSpec.totalMs) } }
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "${label}_alpha",
    )
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(
            durationMillis = springSpec.totalMs.roundToInt().coerceAtLeast(1),
            easing = scaleEasing,
        ),
        label = "${label}_scale",
    )
    val animatedBlur by animateFloatAsState(
        targetValue = targetBlur,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "${label}_blur",
    )
    val alpha = if (reducedMotion) targetAlpha else animatedAlpha
    val scale = if (reducedMotion) targetScale else animatedScale
    val blurRadius = if (reducedMotion) 0f else animatedBlur
    return this
        .graphicsLayer {
            this.alpha = alpha.coerceIn(0f, 1f)
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(originX, 0.5f)
        }
        .blur(blurRadius.dp)
}

// ---------------------------------------------------------------------------
// 5. Word / text animation styles (Apple / Braccato / Expressive / Simple / None)
// ---------------------------------------------------------------------------

enum class LyricsAnimationStyle(val label: String) {
    APPLE("Apple"),
    BRACCATO("Braccato"),
    EXPRESSIVE("Expressive"),
    SIMPLE("Simple"),
    NONE("None");

    val key: String get() = name

    companion object {
        fun fromKey(value: String?): LyricsAnimationStyle {
            if (value.isNullOrBlank()) return APPLE
            return when (value.uppercase()) {
                "APPLE" -> APPLE
                "BRACCATO" -> BRACCATO
                "EXPRESSIVE", "GLOW", "SLIDE" -> EXPRESSIVE
                "SIMPLE", "FADE", "KARAOKE" -> SIMPLE
                "NONE" -> NONE
                else -> entries.firstOrNull { it.label.equals(value, ignoreCase = true) } ?: APPLE
            }
        }
    }
}

private fun highlightBrush(at: Float, lit: Color, dim: Color): Brush {
    val a = at.coerceIn(0f, 1f)
    val edgeStart = (a - 0.12f).coerceIn(0f, 1f)
    val edgeEnd = (a + 0.08f).coerceIn(0f, 1f)
    return Brush.horizontalGradient(
        0f to lit,
        edgeStart to lit,
        edgeEnd to dim,
        1f to dim,
    )
}

private fun wordFillFraction(word: LyricWord, positionMs: Long): Float =
    if (word.syllables.isNotEmpty()) {
        sungFraction(word, positionMs)
    } else {
        val dur = (word.endMs - word.startMs).coerceAtLeast(1L)
        ((positionMs - word.startMs).toFloat() / dur).coerceIn(0f, 1f)
    }

private const val BRACCATO_BOUNCE_MS = 320f

/**
 * Renders a lyric line with Metrolist-style word animation.
 *  - APPLE: gentle spring pop/lift per word + karaoke gradient fill + glow
 *  - BRACCATO: per-syllable bounce on onset + karaoke fill (position-driven, no lag)
 *  - EXPRESSIVE: bigger accent-tinted pop + strong glow
 *  - SIMPLE: flat karaoke gradient per word (no pop)
 *  - NONE: line-level karaoke sweep only
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimatedWordLyrics(
    line: LyricLine,
    positionMs: Long,
    accent: Color,
    fontSize: Float,
    alignment: LyricsAlignment,
    style: LyricsAnimationStyle = LyricsAnimationStyle.APPLE,
    maxLines: Int = 4,
    lineHeightMultiplier: Float = 1.28f,
    fillWidth: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberLyricsReducedMotion()
    val family = LocalAlloFontFamily.current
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
    val tokens = LocalUsicTokens.current
    val lineHeight = (fontSize * lineHeightMultiplier).sp
    val primaryTint = if (accent != Color.Unspecified) accent else colorScheme.primary
    val glowColor = lerp(primaryTint, colorScheme.tertiary, 0.25f)
    val dimAlpha = if (style == LyricsAnimationStyle.EXPRESSIVE) 0.46f else 0.42f
    val dimColor = lerp(colorScheme.onSurfaceVariant, primaryTint, 0.14f).copy(alpha = dimAlpha)
    val litColor = when (style) {
        LyricsAnimationStyle.EXPRESSIVE -> lerp(
            primaryTint,
            colorScheme.onSurface,
            if (tokens.isLight) 0.22f else 0.30f,
        )
        LyricsAnimationStyle.BRACCATO -> lerp(colorScheme.onSurface, primaryTint, 0.38f)
        else -> lerp(colorScheme.onSurface, colorScheme.secondary, 0.24f)
    }
    val rootModifier = if (fillWidth) modifier.fillMaxWidth() else modifier

    val lineProgress = run {
        val dur = (line.endMs - line.startMs).coerceAtLeast(1L)
        ((positionMs - line.startMs).toFloat() / dur).coerceIn(0f, 1f)
    }

    if (style == LyricsAnimationStyle.NONE || line.words.isEmpty()) {
        Text(
            text = line.text,
            style = TextStyle(
                brush = highlightBrush(lineProgress, litColor, dimColor),
                fontFamily = family,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = textAlign,
                lineHeight = lineHeight,
                shadow = Shadow(
                    color = glowColor.copy(alpha = 0.18f),
                    offset = Offset.Zero,
                    blurRadius = 9f,
                ),
            ),
            maxLines = maxLines,
            modifier = rootModifier,
        )
        return
    }

    val wordGap = (fontSize * 0.28f).dp.coerceIn(6.dp, 12.dp)
    FlowRow(
        modifier = rootModifier.padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(wordGap, flowHorizontal),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        maxLines = maxLines,
    ) {
        line.words.forEachIndexed { idx, word ->
            val started = positionMs >= word.startMs
            val ended = positionMs >= word.endMs
            val activeWord = started && !ended
            val at = wordFillFraction(word, positionMs)

            var scale = 1f
            var liftEm = 0f
            var glow = 0f
            when (style) {
                LyricsAnimationStyle.BRACCATO -> {
                    // Words with syllables bounce per syllable below; plain words fall back to word bounce.
                    if (word.syllables.isEmpty()) {
                        val t = ((positionMs - word.startMs).toFloat() / BRACCATO_BOUNCE_MS).coerceIn(0f, 1f)
                        val bounce = if (!reducedMotion && started && t < 1f) sin(t * PI.toFloat()) else 0f
                        scale = 1f + 0.11f * bounce
                        liftEm = -0.075f * bounce
                        glow = bounce * 0.8f + if (activeWord) 0.2f else 0f
                    }
                }
                LyricsAnimationStyle.APPLE -> {
                    val s by animateFloatAsState(
                        targetValue = if (activeWord && !reducedMotion) 1.045f else 1f,
                        animationSpec = spring(dampingRatio = 0.70f, stiffness = 520f),
                        label = "apple_word_scale_$idx",
                    )
                    val l by animateFloatAsState(
                        targetValue = if (activeWord && !reducedMotion) -0.035f else 0f,
                        animationSpec = spring(dampingRatio = 0.70f, stiffness = 520f),
                        label = "apple_word_lift_$idx",
                    )
                    val g by animateFloatAsState(
                        targetValue = if (activeWord) 1f else 0f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "apple_word_glow_$idx",
                    )
                    scale = s
                    liftEm = l
                    glow = g
                }
                LyricsAnimationStyle.EXPRESSIVE -> {
                    val s by animateFloatAsState(
                        targetValue = if (activeWord && !reducedMotion) 1.085f else 1f,
                        animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
                        label = "expressive_word_scale_$idx",
                    )
                    val l by animateFloatAsState(
                        targetValue = if (activeWord && !reducedMotion) -0.07f else 0f,
                        animationSpec = spring(dampingRatio = 0.60f, stiffness = 460f),
                        label = "expressive_word_lift_$idx",
                    )
                    val g by animateFloatAsState(
                        targetValue = if (activeWord) 1f else if (ended) 0.35f else 0f,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "expressive_word_glow_$idx",
                    )
                    scale = s
                    liftEm = l
                    glow = g
                }
                else -> Unit
            }

            val base = TextStyle(
                fontFamily = family,
                fontSize = fontSize.sp,
                fontWeight = if (started) FontWeight.ExtraBold else FontWeight.Bold,
                textAlign = textAlign,
                lineHeight = lineHeight,
            )
            val wordShadow = if (glow > 0.01f) {
                Shadow(
                    color = glowColor.copy(alpha = (0.26f * glow).coerceIn(0f, 0.30f)),
                    offset = Offset.Zero,
                    blurRadius = 10f,
                )
            } else {
                null
            }

            if (style == LyricsAnimationStyle.BRACCATO && word.syllables.isNotEmpty()) {
                // Per-syllable Braccato bounce, position-driven so it never lags behind the audio.
                Row(
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationY = liftEm * fontSize.sp.toPx()
                        transformOrigin = TransformOrigin(0.5f, 0.8f)
                    },
                ) {
                    word.syllables.forEachIndexed { sIdx, syl ->
                        val sStarted = positionMs >= syl.startMs
                        val sEnded = positionMs >= syl.endMs
                        val sActive = sStarted && !sEnded
                        val sDur = (syl.endMs - syl.startMs).coerceAtLeast(1L)
                        val sAt = ((positionMs - syl.startMs).toFloat() / sDur).coerceIn(0f, 1f)
                        val t = ((positionMs - syl.startMs).toFloat() / BRACCATO_BOUNCE_MS).coerceIn(0f, 1f)
                        val bounce =
                            if (!reducedMotion && sStarted && t < 1f) sin(t * PI.toFloat()) else 0f
                        val sScale = 1f + 0.11f * bounce
                        val sLiftEm = -0.075f * bounce
                        val sGlow = bounce * 0.8f + if (sActive) 0.2f else 0f
                        val sShadow = if (sGlow > 0.01f) {
                            Shadow(
                                color = glowColor.copy(alpha = (0.26f * sGlow).coerceIn(0f, 0.30f)),
                                offset = Offset.Zero,
                                blurRadius = 10f,
                            )
                        } else {
                            null
                        }
                        val sylBase = if (sStarted) base else base.copy(fontWeight = FontWeight.Bold)
                        val sylStyle = when {
                            sEnded -> sylBase.copy(color = litColor, shadow = sShadow)
                            sStarted -> sylBase.copy(
                                brush = highlightBrush(sAt, litColor, dimColor),
                                shadow = sShadow,
                            )
                            else -> sylBase.copy(color = dimColor)
                        }
                        Text(
                            text = syl.text,
                            style = sylStyle,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.graphicsLayer {
                                scaleX = sScale
                                scaleY = sScale
                                translationY = sLiftEm * fontSize.sp.toPx()
                                transformOrigin = TransformOrigin(0.5f, 0.8f)
                            },
                        )
                    }
                }
            } else {
                val wordStyle = when {
                    ended -> base.copy(color = litColor, shadow = wordShadow)
                    activeWord -> base.copy(
                        brush = highlightBrush(at, litColor, dimColor),
                        shadow = wordShadow,
                    )
                    else -> base.copy(color = dimColor)
                }
                Text(
                    text = word.text,
                    style = wordStyle,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationY = liftEm * fontSize.sp.toPx()
                        transformOrigin = TransformOrigin(0.5f, 0.8f)
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 6. Autosize-to-fit (Metrolist Lines.kt fittedLyricStyle)
// ---------------------------------------------------------------------------

/**
 * Picks the largest 0.25sp step that fits [maxLines] without visual overflow.
 * Returns null when the text overflows even at [minFontSize].
 */
fun fittedLyricTextStyle(
    text: String,
    style: TextStyle,
    minFontSize: TextUnit,
    maxLines: Int,
    constraints: Constraints,
    textMeasurer: TextMeasurer,
): TextStyle? {
    val maxFontSize = style.fontSize
    if (constraints.isZero || !maxFontSize.isSp || !minFontSize.isSp || minFontSize.value > maxFontSize.value) {
        return null
    }
    fun sizeAt(step: Int) = (minFontSize.value + step * AUTO_SIZE_STEP_SP).sp
    fun fits(step: Int) =
        !textMeasurer
            .measure(
                text = text,
                style = style.copy(fontSize = sizeAt(step)),
                maxLines = maxLines,
                constraints = constraints,
            ).hasVisualOverflow
    var low = 0
    var high = ((maxFontSize.value - minFontSize.value) / AUTO_SIZE_STEP_SP).toInt()
    if (fits(high)) return style
    if (!fits(low)) return null
    while (low < high) {
        val mid = (low + high + 1) ushr 1
        if (fits(mid)) low = mid else high = mid - 1
    }
    return style.copy(fontSize = sizeAt(low))
}

/** Composable wrapper around [fittedLyricTextStyle]; returns the fitted font size in sp. */
@Composable
fun rememberFittedLyricFontSize(
    text: String,
    fontSizeSp: Float,
    minFontSizeSp: Float,
    maxLines: Int,
    widthPx: Int,
    fontFamily: FontFamily? = null,
    fontWeight: FontWeight = FontWeight.Bold,
    lineHeightMultiplier: Float = 1.28f,
    textAlign: TextAlign = TextAlign.Start,
): Float {
    val measurer = rememberTextMeasurer()
    return remember(
        text,
        fontSizeSp,
        minFontSizeSp,
        maxLines,
        widthPx,
        fontFamily,
        fontWeight,
        lineHeightMultiplier,
        textAlign,
    ) {
        if (widthPx <= 0 || maxLines <= 0) return@remember fontSizeSp
        val base = TextStyle(
            fontFamily = fontFamily,
            fontSize = fontSizeSp.sp,
            fontWeight = fontWeight,
            textAlign = textAlign,
            lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
        )
        val fitted = fittedLyricTextStyle(
            text = text,
            style = base,
            minFontSize = minFontSizeSp.sp,
            maxLines = maxLines,
            constraints = Constraints(maxWidth = widthPx),
            textMeasurer = measurer,
        )
        fitted?.fontSize?.value ?: minFontSizeSp
    }
}

// ---------------------------------------------------------------------------
// 7. Text size: pinch-to-zoom + style/zoom/size/spacing controls
// ---------------------------------------------------------------------------

/** Two-finger pinch zoom that leaves normal scrolling untouched. */
@Composable
fun Modifier.lyricsPinchZoom(
    enabled: Boolean = true,
    onZoomDelta: (Float) -> Unit,
    onPinchEnd: () -> Unit = {},
): Modifier {
    val zoomState = rememberUpdatedState(onZoomDelta)
    val endState = rememberUpdatedState(onPinchEnd)
    return this.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var pinching = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.count { it.pressed } >= 2) {
                    pinching = true
                    val zoom = event.calculateZoom()
                    if (zoom.isFinite() && zoom > 0f && abs(zoom - 1f) > 0.001f) {
                        zoomState.value(zoom)
                    }
                }
                if (pinching) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            if (pinching) endState.value()
        }
    }
}

/** Continuous text size + line spacing sliders for the "Aa" controls panel. */
@Composable
fun LyricsTextControls(
    textSizeSp: Float,
    lineSpacing: Float,
    accent: Color,
    onTextSizeChange: (Float) -> Unit,
    onLineSpacingChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Size",
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(46.dp),
            )
            Slider(
                value = textSizeSp.coerceIn(LYRICS_TEXT_SIZE_MIN_SP, LYRICS_TEXT_SIZE_MAX_SP),
                onValueChange = { raw -> onTextSizeChange((raw * 2f).roundToInt() / 2f) },
                valueRange = LYRICS_TEXT_SIZE_MIN_SP..LYRICS_TEXT_SIZE_MAX_SP,
                colors = SliderDefaults.colors(
                    thumbColor = colorScheme.primary,
                    activeTrackColor = accent,
                    inactiveTrackColor = colorScheme.onSurface.copy(alpha = 0.16f),
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${textSizeSp.roundToInt()}sp",
                color = colorScheme.onSurface.copy(alpha = 0.85f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                modifier = Modifier.width(38.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Spacing",
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(46.dp),
            )
            Slider(
                value = lineSpacing.coerceIn(1.0f, 1.8f),
                onValueChange = { raw -> onLineSpacingChange((raw * 20f).roundToInt() / 20f) },
                valueRange = 1.0f..1.8f,
                colors = SliderDefaults.colors(
                    thumbColor = colorScheme.primary,
                    activeTrackColor = accent,
                    inactiveTrackColor = colorScheme.onSurface.copy(alpha = 0.16f),
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(lineSpacing * 100).roundToInt()}%",
                color = colorScheme.onSurface.copy(alpha = 0.85f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                modifier = Modifier.width(38.dp),
            )
        }
    }
}

/** Animation-style chips + zoom pill (tap to reset to default size). */
@Composable
fun LyricsMotionControls(
    selectedStyle: LyricsAnimationStyle,
    accent: Color,
    zoom: Float = 1f,
    onSelectStyle: (LyricsAnimationStyle) -> Unit,
    onResetZoom: () -> Unit = {},
    showZoom: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Motion",
            color = colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        LyricsAnimationStyle.entries.forEach { style ->
            val selected = style == selectedStyle
            Text(
                text = style.label,
                color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (selected) colorScheme.primaryContainer.copy(alpha = 0.88f)
                        else colorScheme.onSurface.copy(alpha = 0.07f),
                    )
                    .border(
                        1.dp,
                        if (selected) accent.copy(alpha = 0.72f)
                        else colorScheme.onSurface.copy(alpha = 0.14f),
                        RoundedCornerShape(8.dp),
                    )
                    .clickable { onSelectStyle(style) }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
        if (showZoom) {
            Text(
                text = "${(zoom * 100).roundToInt()}%",
                color = colorScheme.onSurface.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colorScheme.onSurface.copy(alpha = 0.07f))
                    .clickable(onClick = onResetZoom)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
    }
}
