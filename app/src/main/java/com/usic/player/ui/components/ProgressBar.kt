package com.usic.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.usic.player.model.ProgressBarStyle
import com.usic.player.ui.components.sliders.MaterialWavyStrokeWidth
import com.usic.player.ui.components.sliders.WavyIndicatorDefaults
import com.usic.player.ui.components.sliders.WavyProgress
import com.usic.player.ui.components.sliders.rememberWaveMotionEnabled
import com.usic.player.ui.theme.boostVibrantGlowColor
import com.usic.player.ui.theme.lerpColor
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
 * Material 3 Expressive wavy media progress bar ported from WavyProgress:
 * - Quadratic Bézier wave with PathMeasure segment clipping and 30fps lifecycle-aware phase.
 * - Spring amplitude flattening to straight when paused.
 * - 8dp round thumb with Material 3 track gap and stop indicator dot.
 */
internal data class ExpressiveWaveBarPalette(
    val start: Color,
    val mid: Color,
    val tip: Color,
    val indicator: Color,
)

internal fun resolveExpressiveWaveBarColors(
    primaryColor: Color,
    secondaryColor: Color,
    highlightColor: Color,
    isDarkSurface: Boolean,
): ExpressiveWaveBarPalette {
    val pHsl = com.usic.player.ui.theme.colorToHsl(primaryColor)
    val sHsl = com.usic.player.ui.theme.colorToHsl(secondaryColor)
    val hDist = kotlin.math.min(
        kotlin.math.abs(pHsl.h - sHsl.h) % 360f,
        360f - (kotlin.math.abs(pHsl.h - sHsl.h) % 360f),
    )
    // Guarantee liquid chromatic flow even for monochromatic album covers.
    val shiftedSecondary = if (hDist < 22f) {
        com.usic.player.ui.theme.hslToColor(
            h = (pHsl.h + 34f) % 360f,
            s = (pHsl.s * 1.05f).coerceIn(0.45f, 0.90f),
            l = pHsl.l,
        )
    } else {
        secondaryColor
    }
    val glowStart = boostVibrantGlowColor(primaryColor, isDarkSurface = isDarkSurface, minSat = 0.68f, maxSat = 0.92f, lightnessBoost = 0.02f)
    val glowMid = boostVibrantGlowColor(shiftedSecondary, isDarkSurface = isDarkSurface, minSat = 0.72f, maxSat = 0.94f, lightnessBoost = 0.07f)
    val glowEnd = boostVibrantGlowColor(highlightColor, isDarkSurface = isDarkSurface, minSat = 0.70f, maxSat = 0.94f, lightnessBoost = 0.13f)
    val barStart = lerpColor(glowStart, if (isDarkSurface) Color.White else glowMid, if (isDarkSurface) 0.10f else 0.08f)
    val barMid = lerpColor(glowMid, Color.White, if (isDarkSurface) 0.20f else 0.08f)
    val barTip = lerpColor(glowEnd, Color.White, if (isDarkSurface) 0.44f else 0.18f)
    val indicator = lerpColor(barStart, barMid, 0.50f)
    return ExpressiveWaveBarPalette(
        start = barStart,
        mid = barMid,
        tip = barTip,
        indicator = indicator,
    )
}

@Composable
fun ExpressiveWaveProgressBar(
    progress: Float,
    waveColor: Color,
    trackColor: Color,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    onScrubChange: ((Float?) -> Unit)? = null,
    bufferedFraction: Float = 0f,
    glowColors: List<Color> = emptyList(),
    isDarkSurface: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val motionEnabled = rememberWaveMotionEnabled()

    val trackThickness = MaterialWavyStrokeWidth
    val thumbRadius = maxOf(8.dp, trackThickness)
    val endPadPx = remember(density, thumbRadius) { with(density) { thumbRadius.toPx() } }

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val displayFraction = (if (dragging) dragFraction else progress).coerceIn(0f, 1f)

    val amplitude by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (motionEnabled) {
            ProgressIndicatorDefaults.ProgressAnimationSpec
        } else {
            snap()
        },
        label = "amplitude",
    )

    val stroke = remember(density, trackThickness) {
        with(density) {
            Stroke(
                width = trackThickness.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
    val waveHeight =
        WavyIndicatorDefaults.LinearContainerHeight *
            (trackThickness / MaterialWavyStrokeWidth)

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
        contentAlignment = Alignment.Center,
    ) {
        val rawC1 = glowColors.getOrNull(0) ?: waveColor
        val rawC2 = glowColors.getOrNull(1) ?: waveColor
        val rawC3 = glowColors.getOrNull(2) ?: lerpColor(rawC1, rawC2, 0.5f)

        val resolvedPalette = remember(rawC1, rawC2, rawC3, isDarkSurface) {
            resolveExpressiveWaveBarColors(
                primaryColor = rawC1,
                secondaryColor = rawC2,
                highlightColor = rawC3,
                isDarkSurface = isDarkSurface,
            )
        }
        val barTip = resolvedPalette.tip
        val barColors = remember(resolvedPalette) {
            listOf(resolvedPalette.start, resolvedPalette.mid, resolvedPalette.tip)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = thumbRadius)
                .height(maxOf(waveHeight, thumbRadius * 2)),
            contentAlignment = Alignment.Center,
        ) {
            WavyProgress(
                progress = { displayFraction },
                bufferedFraction = { bufferedFraction },
                amplitude = amplitude,
                color = barTip,
                trackColor = trackColor,
                stroke = stroke,
                gapSize = WavyIndicatorDefaults.LinearIndicatorTrackGapSize + thumbRadius,
                moving = motionEnabled && isPlaying && !dragging,
                thumbRadius = thumbRadius,
                waveColors = barColors,
                glowEnabled = true,
                isDarkSurface = isDarkSurface,
                modifier = Modifier.fillMaxWidth(),
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(thumbRadius * 2),
            ) {
                val thumbCenter = Offset(size.width * displayFraction, center.y)
                val tipRadius = if (dragging) 22.dp.toPx() else 18.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = if (isDarkSurface) 0.60f else 0.36f),
                        0.32f to barTip.copy(alpha = if (isDarkSurface) 0.42f else 0.26f),
                        1.0f to Color.Transparent,
                        center = thumbCenter,
                        radius = tipRadius,
                    ),
                    radius = tipRadius,
                    center = thumbCenter,
                )
                drawCircle(
                    color = barTip,
                    radius = thumbRadius.toPx(),
                    center = thumbCenter,
                )
            }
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
