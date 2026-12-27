package com.usic.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
