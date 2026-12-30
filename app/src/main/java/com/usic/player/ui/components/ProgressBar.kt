package com.usic.player.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.usic.player.model.ProgressBarStyle
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun UsicProgressBar(
    progress: Float,
    style: ProgressBarStyle,
    accent: Color,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    onScrubChange: ((Float?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress) }
    val displayFraction = (if (dragging) dragFraction else progress).coerceIn(0f, 1f)

    val waveShift = if (style == ProgressBarStyle.SQUIGGLE && isPlaying) {
        val inf = rememberInfiniteTransition(label = "squiggle")
        val shift by inf.animateFloat(
            initialValue = 0f,
            targetValue = (PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave_shift",
        )
        shift
    } else 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onSeek(f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = f
                        onScrubChange?.invoke(f)
                    },
                    onDragEnd = {
                        dragging = false
                        onScrubChange?.invoke(null)
                        onSeek(dragFraction)
                    },
                    onDragCancel = {
                        dragging = false
                        onScrubChange?.invoke(null)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = f
                        onScrubChange?.invoke(f)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height / 2f
            val activeX = size.width * displayFraction

            val trackH = if (dragging) 5.dp.toPx() else 3.8.dp.toPx()
            drawRoundRect(
                color = Color.White.copy(alpha = 0.22f),
                topLeft = Offset(0f, midY - trackH / 2f),
                size = Size(size.width, trackH),
                cornerRadius = CornerRadius(trackH, trackH),
            )

            if (style == ProgressBarStyle.SQUIGGLE && activeX > 1f) {
                val amp = if (isPlaying) 4.dp.toPx() else 0f
                val wavelength = 24.dp.toPx()
                val path = Path()
                val step = 2.dp.toPx()
                var x = 0f
                while (x <= activeX) {
                    val y = midY + sin((x / wavelength) * (PI * 2f).toFloat() - waveShift) * amp
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    x += step
                }
                // Glow halo behind wave
                drawPath(
                    path = path,
                    color = accent.copy(alpha = 0.35f),
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path = path,
                    color = accent,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            } else if (style == ProgressBarStyle.GLOW && activeX > 1f) {
                val tailPx = 36.dp.toPx()
                val tipBlendStart = ((activeX - tailPx) / activeX.coerceAtLeast(1f)).coerceIn(0f, 0.85f)
                val glowCenter = Offset(activeX, midY)

                // Soft luminous bloom around the leading edge
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (dragging) 0.55f else 0.42f),
                            accent.copy(alpha = 0.26f),
                            Color.Transparent,
                        ),
                        center = glowCenter,
                        radius = 20.dp.toPx(),
                    ),
                    radius = 20.dp.toPx(),
                    center = glowCenter,
                )

                // Soft bar halo
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        0f to accent.copy(alpha = 0.18f),
                        tipBlendStart to accent.copy(alpha = 0.36f),
                        1f to Color.White.copy(alpha = 0.55f),
                        startX = 0f,
                        endX = activeX,
                    ),
                    topLeft = Offset(0f, midY - trackH * 1.45f),
                    size = Size(activeX, trackH * 2.9f),
                    cornerRadius = CornerRadius(trackH * 2f, trackH * 2f),
                )

                // Crisp bar fading into white-hot tip
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        0f to accent.copy(alpha = 0.85f),
                        tipBlendStart to accent,
                        1f to Color.White,
                        startX = 0f,
                        endX = activeX,
                    ),
                    topLeft = Offset(0f, midY - trackH / 2f),
                    size = Size(activeX, trackH),
                    cornerRadius = CornerRadius(trackH, trackH),
                )
            } else if (activeX > 0.5f) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(0f, midY - trackH / 2f),
                    size = Size(activeX, trackH),
                    cornerRadius = CornerRadius(trackH, trackH),
                )
            }

            // Playhead aura & thumb (sleek minimal tip at rest for GLOW, clearer thumb while dragging or for PLAIN/SQUIGGLE)
            val thumbCenter = Offset(activeX, midY)
            if (style != ProgressBarStyle.GLOW) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.55f), accent.copy(alpha = 0.42f), Color.Transparent),
                        center = thumbCenter,
                        radius = 18.dp.toPx(),
                    ),
                    radius = 18.dp.toPx(),
                    center = thumbCenter,
                )
                val thumbR = if (dragging) 7.5.dp.toPx() else 6.dp.toPx()
                drawCircle(color = Color.White, radius = thumbR, center = thumbCenter)
            } else if (dragging) {
                drawCircle(color = Color.White, radius = 6.5.dp.toPx(), center = thumbCenter)
            }
        }
    }
}

/**
 * Material 3 Expressive wavy media progress bar:
 * - Animated sine wave for the played portion while playing that smoothly flattens to a
 *   straight line when paused without snapping its phase.
 * - Solid circular thumb dot with clean M3 Expressive gaps on both sides.
 * - Rounded flat unplayed track with a bright stop indicator dot at the right end-cap.
 */
@Composable
fun ExpressiveWaveProgressBar(
    progress: Float,
    waveColor: Color,
    trackColor: Color,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    onScrubChange: ((Float?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val endPadPx = remember(density) { with(density) { 8.dp.toPx() } }

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }

    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 150, easing = LinearEasing),
        label = "m3_expressive_progress",
    )
    val displayFraction = (if (dragging) dragFraction else smoothProgress).coerceIn(0f, 1f)

    // Smoothly bloom wave amplitude when playing and flatten completely to 0 when paused
    val waveAmplitudeScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "m3_expressive_wave_amp",
    )

    val thumbRadius by animateDpAsState(
        targetValue = if (dragging) 8.5.dp else 7.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "m3_expressive_thumb_radius",
    )

    // Continuous phase accumulator so pausing holds phase cleanly without jumping back to 0
    var wavePhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        val twoPi = (PI * 2.0).toFloat()
        val angularSpeed = (PI * 2.0 / 1.85).toFloat()
        while (true) {
            val now = withFrameNanos { it }
            val dtSec = (now - lastNanos).coerceIn(0L, 50_000_000L) / 1_000_000_000f
            lastNanos = now
            wavePhase = (wavePhase + dtSec * angularSpeed) % twoPi
        }
    }

    val wavePath = remember { Path() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(endPadPx) {
                detectTapGestures { offset ->
                    val usableW = (size.width - endPadPx * 2f).coerceAtLeast(1f)
                    val f = ((offset.x - endPadPx) / usableW).coerceIn(0f, 1f)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSeek(f)
                }
            }
            .pointerInput(endPadPx) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        val usableW = (size.width - endPadPx * 2f).coerceAtLeast(1f)
                        val f = ((offset.x - endPadPx) / usableW).coerceIn(0f, 1f)
                        dragFraction = f
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onScrubChange?.invoke(f)
                    },
                    onDragEnd = {
                        dragging = false
                        onScrubChange?.invoke(null)
                        onSeek(dragFraction)
                    },
                    onDragCancel = {
                        dragging = false
                        onScrubChange?.invoke(null)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val usableW = (size.width - endPadPx * 2f).coerceAtLeast(1f)
                        val f = ((change.position.x - endPadPx) / usableW).coerceIn(0f, 1f)
                        dragFraction = f
                        onScrubChange?.invoke(f)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height / 2f
            val leftEdge = endPadPx
            val rightEdge = (size.width - endPadPx).coerceAtLeast(leftEdge + 1f)
            val usableW = (rightEdge - leftEdge).coerceAtLeast(1f)
            val activeX = leftEdge + usableW * displayFraction

            val thumbR = thumbRadius.toPx()
            val gapPx = 4.5.dp.toPx()
            val strokeW = if (dragging) 4.4.dp.toPx() else 3.8.dp.toPx()

            // Unplayed flat rounded track with M3 stop indicator dot at right end-cap
            val inactiveStart = (activeX + thumbR + gapPx).coerceAtMost(rightEdge)
            if (inactiveStart < rightEdge - 1.dp.toPx()) {
                drawLine(
                    color = trackColor,
                    start = Offset(inactiveStart, midY),
                    end = Offset(rightEdge, midY),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = waveColor,
                    radius = 2.dp.toPx(),
                    center = Offset(rightEdge, midY),
                )
            }

            // Active wavy (when playing) or flat (when paused) track ending cleanly before thumb gap
            val activeEnd = (activeX - thumbR - gapPx).coerceAtLeast(leftEdge)
            if (activeEnd > leftEdge + 1.dp.toPx()) {
                val maxAmp = 3.6.dp.toPx()
                val amp = maxAmp * waveAmplitudeScale
                if (amp <= 0.15f) {
                    drawLine(
                        color = waveColor,
                        start = Offset(leftEdge, midY),
                        end = Offset(activeEnd, midY),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                } else {
                    val wavelength = 28.dp.toPx()
                    val twoPiOverWave = (PI * 2.0 / wavelength).toFloat()
                    val step = 1.dp.toPx()
                    wavePath.reset()
                    var x = leftEdge
                    var first = true
                    while (x < activeEnd) {
                        val y = midY + sin((x - leftEdge) * twoPiOverWave - wavePhase) * amp
                        if (first) {
                            wavePath.moveTo(x, y)
                            first = false
                        } else {
                            wavePath.lineTo(x, y)
                        }
                        x += step
                    }
                    val endY = midY + sin((activeEnd - leftEdge) * twoPiOverWave - wavePhase) * amp
                    if (first) {
                        wavePath.moveTo(leftEdge, endY)
                    } else {
                        wavePath.lineTo(activeEnd, endY)
                    }
                    drawPath(
                        path = wavePath,
                        color = waveColor,
                        style = Stroke(
                            width = strokeW,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }

            // Solid circular M3 Expressive scrubber thumb dot
            drawCircle(
                color = waveColor,
                radius = thumbR,
                center = Offset(activeX, midY),
            )
        }
    }
}

/**
 * Sleek borderless straight scrubber matching the user's reference player:
 * thin translucent track, subtle dot on the right end-cap, glowing gradient active fill,
 * and a crisp glowing circular thumb dot at the current position.
 */
@Composable
fun MinimalGlowProgressBar(
    progress: Float,
    activeColor: Color,
    secondaryColor: Color,
    trackColor: Color,
    onSeek: (Float) -> Unit,
    onScrubChange: ((Float?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress) }
    val displayFraction = (if (dragging) dragFraction else progress).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onSeek(f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = f
                        onScrubChange?.invoke(f)
                    },
                    onDragEnd = {
                        dragging = false
                        onScrubChange?.invoke(null)
                        onSeek(dragFraction)
                    },
                    onDragCancel = {
                        dragging = false
                        onScrubChange?.invoke(null)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = f
                        onScrubChange?.invoke(f)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height / 2f
            val horizontalPad = 7.dp.toPx()
            val rightEdge = size.width - 4.dp.toPx()
            val usableW = (rightEdge - horizontalPad).coerceAtLeast(1f)
            val activeX = horizontalPad + usableW * displayFraction
            val trackH = if (dragging) 3.4.dp.toPx() else 2.6.dp.toPx()

            // Flat translucent remaining line
            drawLine(
                color = trackColor,
                start = Offset(horizontalPad, midY),
                end = Offset(rightEdge, midY),
                strokeWidth = trackH,
                cap = StrokeCap.Round,
            )

            // Small right end-cap dot
            drawCircle(
                color = trackColor.copy(alpha = (trackColor.alpha * 1.9f).coerceAtMost(0.75f)),
                radius = 3.2.dp.toPx(),
                center = Offset(rightEdge, midY),
            )

            // Active dynamic-gradient line
            if (activeX > horizontalPad + 0.5f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        0f to secondaryColor.copy(alpha = 0.85f),
                        0.65f to activeColor,
                        1f to Color.White,
                        startX = horizontalPad,
                        endX = activeX,
                    ),
                    start = Offset(horizontalPad, midY),
                    end = Offset(activeX, midY),
                    strokeWidth = trackH,
                    cap = StrokeCap.Round,
                )
            }

            // Crisp white glowing thumb dot
            val thumbCenter = Offset(activeX, midY)
            val haloR = if (dragging) 17.dp.toPx() else 13.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (dragging) 0.58f else 0.40f),
                        activeColor.copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
                    center = thumbCenter,
                    radius = haloR,
                ),
                radius = haloR,
                center = thumbCenter,
            )
            drawCircle(
                color = Color.White,
                radius = if (dragging) 7.2.dp.toPx() else 6.dp.toPx(),
                center = thumbCenter,
            )
        }
    }
}
