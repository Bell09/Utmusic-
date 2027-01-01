/*
 * LyricsMotionEngine.kt — Utmusic lyrics motion engine (smooth auto-scroll, line & word
 * animations, text-size zoom). Adapted from Metrolist (GPL-3.0):
 *   - scroll easing + analytic spring: Metrolist LyricsScrollAnimation.kt (YouLyPlus, MIT)
 *   - line look animation: Metrolist Lines.kt
 *   - pinch-to-zoom text size: Metrolist LyricsView.kt
 */
package com.usic.player.ui.components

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.lyrics.sungFraction
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricWord
import com.usic.player.model.LyricsAlignment
import com.usic.player.ui.theme.LocalAlloFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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
// 2. Smooth auto scroll with deadline pre-scroll (Metrolist-style)
// ---------------------------------------------------------------------------

/** Fraction of the lyrics viewport height where the active line is parked. */
const val LYRICS_SCROLL_ANCHOR = 0.33f

private fun LazyListState.targetScrollDelta(index: Int, anchorFraction: Float): Float? {
    val info = layoutInfo
    val visible = info.visibleItemsInfo
    val viewportHeight = info.viewportSize.height
    if (visible.isEmpty() || viewportHeight <= 0) return null
    val desiredTop = info.viewportStartOffset + viewportHeight * anchorFraction
    visible.firstOrNull { it.index == index }?.let { return it.offset - desiredTop }
    val first = visible.first()
    val last = visible.last()
    val avg = visible.sumOf { it.size }.toFloat() / visible.size
    return if (index > last.index) {
        last.offset + last.size + (index - last.index - 1) * avg - desiredTop
    } else {
        first.offset - (first.index - index) * avg - desiredTop
    }
}

private suspend fun LazyListState.smoothScrollToLine(
    index: Int,
    anchorFraction: Float,
    durationMs: Int,
) {
    val delta = targetScrollDelta(index, anchorFraction) ?: return
    if (abs(delta) < 0.5f) return
    scroll {
        animateScrollBy(
            value = delta,
            animationSpec = tween(durationMillis = durationMs, easing = LyPlusScrollEasing),
        )
    }
}

/**
 * Metrolist-style lyric auto scroll:
 *  - eased pixel scroll (LyPlusScrollEasing) instead of the default LazyList spring;
 *  - deadline pre-scroll: starts moving to the next line early so it is already parked
 *    at the anchor slot the moment it becomes active;
 *  - instant snap on first placement and on jumps > 5 lines.
 *
 * Set [enabled] = false while the user drags; when it turns true again (tap / re-sync)
 * the active line glides back into place.
 */
@Composable
fun LyricsAutoScrollEffect(
    listState: LazyListState,
    lyrics: List<LyricLine>,
    activeIndex: Int,
    positionMs: Long,
    enabled: Boolean,
    anchorFraction: Float = LYRICS_SCROLL_ANCHOR,
    scrollDurationMs: (distance: Int) -> Int = { distance -> (400 + distance * 70).coerceIn(400, 760) },
) {
    val position by rememberUpdatedState(positionMs)
    val anchor by rememberUpdatedState(anchorFraction)
    val durationFor by rememberUpdatedState(scrollDurationMs)
    var centeredIndex by remember(lyrics) { mutableIntStateOf(Int.MIN_VALUE) }
    var needsInitialSnap by remember(lyrics) { mutableStateOf(true) }

    LaunchedEffect(listState, lyrics, enabled, activeIndex) {
        if (lyrics.isEmpty()) {
            centeredIndex = Int.MIN_VALUE
            needsInitialSnap = true
            return@LaunchedEffect
        }
        if (!enabled) {
            centeredIndex = Int.MIN_VALUE
            return@LaunchedEffect
        }
        if (activeIndex !in lyrics.indices) {
            if (needsInitialSnap) {
                if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
                needsInitialSnap = false
            }
            return@LaunchedEffect
        }
        var guard = 0
        while (listState.layoutInfo.viewportSize.height <= 0 && guard < 4) {
            withFrameNanos { }
            guard++
        }

        val reference =
            if (centeredIndex == Int.MIN_VALUE) listState.firstVisibleItemIndex else centeredIndex
        val distance = abs(activeIndex - reference)
        if (needsInitialSnap || distance > 5) {
            val offset = -(listState.layoutInfo.viewportSize.height * anchor).roundToInt()
            listState.scrollToItem(index = activeIndex, scrollOffset = offset)
            centeredIndex = activeIndex
            needsInitialSnap = false
        } else if (centeredIndex != activeIndex) {
            listState.smoothScrollToLine(activeIndex, anchor, durationFor(distance))
            centeredIndex = activeIndex
        }

        // Deadline pre-scroll toward the following lines.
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
            listState.smoothScrollToLine(next, anchor, dur)
            centeredIndex = next
            next = centeredIndex + 1
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Line transition animation (Metrolist LineLook: alpha + spring scale + blur)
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
    val springSpec = remember { lyPlusSpringFor(420L, 0.78f) }
    val scaleEasing = remember(springSpec) { Easing { f -> springSpec.value(f * springSpec.totalMs) } }
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "${label}_alpha",
    )
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(
            durationMillis = springSpec.totalMs.roundToInt().coerceAtLeast(1),
            easing = scaleEasing,
        ),
        label = "${label}_scale",
    )
    val blurRadius by animateFloatAsState(
        targetValue = targetBlur,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "${label}_blur",
    )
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
// 4. Word / text animation styles (Apple / Braccato / Expressive / Simple / None)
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

/**
 * Renders a lyric line with Metrolist-style word animation.
 *  - APPLE: gentle spring pop/lift per word + karaoke gradient fill + glow
 *  - BRACCATO: per-word bounce on onset + karaoke fill (position-driven, no lag)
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
    modifier: Modifier = Modifier,
) {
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
    val lineHeight = (fontSize * 1.24f).sp
    val glowColor = lerp(accent, Color.White, 0.35f)
    val dimAlpha = if (style == LyricsAnimationStyle.EXPRESSIVE) 0.42f else 0.38f
    val dimColor = Color.White.copy(alpha = dimAlpha)
    val litColor = when (style) {
        LyricsAnimationStyle.EXPRESSIVE -> lerp(Color.White, accent, 0.35f)
        LyricsAnimationStyle.BRACCATO -> lerp(Color.White, accent, 0.15f)
        else -> Color.White
    }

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
                    color = glowColor.copy(alpha = 0.26f),
                    offset = Offset.Zero,
                    blurRadius = 14f,
                ),
            ),
            maxLines = maxLines,
            modifier = modifier.fillMaxWidth(),
        )
        return
    }

    val wordGap = (fontSize * 0.30f).dp.coerceIn(5.dp, 11.dp)
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(wordGap, flowHorizontal),
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                    val t = ((positionMs - word.startMs).toFloat() / 260f).coerceIn(0f, 1f)
                    val bounce = if (started && t < 1f) sin(t * PI.toFloat()) else 0f
                    scale = 1f + 0.11f * bounce
                    liftEm = -0.075f * bounce
                    glow = bounce * 0.8f + if (activeWord) 0.2f else 0f
                }
                LyricsAnimationStyle.APPLE -> {
                    val s by animateFloatAsState(
                        targetValue = if (activeWord) 1.045f else 1f,
                        animationSpec = spring(dampingRatio = 0.70f, stiffness = 520f),
                        label = "apple_word_scale_$idx",
                    )
                    val l by animateFloatAsState(
                        targetValue = if (activeWord) -0.035f else 0f,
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
                        targetValue = if (activeWord) 1.085f else 1f,
                        animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
                        label = "expressive_word_scale_$idx",
                    )
                    val l by animateFloatAsState(
                        targetValue = if (activeWord) -0.07f else 0f,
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
                    color = glowColor.copy(alpha = (0.42f * glow).coerceIn(0f, 0.5f)),
                    offset = Offset.Zero,
                    blurRadius = 16f,
                )
            } else {
                null
            }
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

// ---------------------------------------------------------------------------
// 5. Text size: pinch-to-zoom + style/zoom chips for the "Aa" controls panel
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

/** Animation-style chips + zoom pill (tap to reset to 100%). Drop into the "Aa" controls panel. */
@Composable
fun LyricsMotionControls(
    selectedStyle: LyricsAnimationStyle,
    accent: Color,
    zoom: Float,
    onSelectStyle: (LyricsAnimationStyle) -> Unit,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        LyricsAnimationStyle.entries.forEach { style ->
            val selected = style == selectedStyle
            Text(
                text = style.label,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) accent.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.07f))
                    .border(
                        1.dp,
                        if (selected) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(8.dp),
                    )
                    .clickable { onSelectStyle(style) }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
        Text(
            text = "${(zoom * 100).roundToInt()}%",
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .clickable(onClick = onResetZoom)
                .padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}
