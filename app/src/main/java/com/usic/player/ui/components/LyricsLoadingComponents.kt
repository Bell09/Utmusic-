package com.usic.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usic.player.model.LyricsAlignment
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val PlaceholderLineWidths =
    listOf(0.72f, 0.54f, 0.86f, 0.62f, 0.78f, 0.46f, 0.68f, 0.58f)

private const val ENTRANCE_STAGGER_MS = 70L

/** Staggered Material-3-Expressive-style entrance: fade + rise 24dp + scale 0.96 -> 1. */
@Composable
fun Modifier.lyricsExpressiveEntrance(
    index: Int = 0,
    rise: Dp = 24.dp,
    durationMs: Int = 420,
): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(index) {
        progress.snapTo(0f)
        delay(index.coerceAtLeast(0) * ENTRANCE_STAGGER_MS)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        )
    }
    val risePx = with(LocalDensity.current) { rise.toPx() }
    return graphicsLayer {
        val value = progress.value.coerceIn(0f, 1f)
        alpha = value
        translationY = (1f - value) * risePx
        val scale = 0.96f + 0.04f * value
        scaleX = scale
        scaleY = scale
    }
}

/** A rounded skeleton pill with a moving shimmer highlight (Material skeleton style). */
@Composable
fun Modifier.lyricsLoadingPill(
    color: Color,
    highlight: Color = Color.White,
    periodMs: Int = 1300,
    delayMs: Int = 0,
): Modifier {
    val transition = rememberInfiniteTransition(label = "lyricsPillShimmer")
    val sweep by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMs, delayMillis = delayMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "lyricsPillSweep",
    )
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val highlightColor = highlight.copy(alpha = 0.32f)
            onDrawWithContent {
                val w = size.width.coerceAtLeast(1f)
                val corner = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(color = color, cornerRadius = corner)
                val center = w * sweep
                val band = w * 0.45f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, highlightColor, Color.Transparent),
                        start = Offset(center - band, 0f),
                        end = Offset(center + band, 0f),
                    ),
                    blendMode = BlendMode.SrcAtop,
                )
            }
        }
}

/**
 * Full lyrics loading skeleton:
 * 8 rounded pill lines with staggered expressive entrance + shimmer sweep.
 */
@Composable
fun LyricsLoadingPlaceholder(
    textColor: Color,
    alignment: LyricsAlignment = LyricsAlignment.CENTER,
    accent: Color = textColor,
    lineHeight: Dp = 22.dp,
    modifier: Modifier = Modifier,
) {
    val boxAlignment = when (alignment) {
        LyricsAlignment.START -> Alignment.CenterStart
        LyricsAlignment.CENTER -> Alignment.Center
        LyricsAlignment.END -> Alignment.CenterEnd
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .semantics(mergeDescendants = true) {
                contentDescription = "Loading lyrics"
                liveRegion = LiveRegionMode.Polite
            }
            .padding(horizontal = 14.dp, vertical = 56.dp),
        verticalArrangement = Arrangement.spacedBy(lineHeight * 0.55f),
    ) {
        PlaceholderLineWidths.forEachIndexed { index, widthFraction ->
            val baseAlpha = if (index == 0) 0.34f else 0.16f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .lyricsExpressiveEntrance(index),
                contentAlignment = boxAlignment,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(widthFraction)
                        .height(lineHeight * 0.62f)
                        .lyricsLoadingPill(
                            color = textColor.copy(alpha = baseAlpha),
                            highlight = accent,
                            delayMs = index * 90,
                        ),
                )
            }
        }
    }
}

/**
 * Self-contained Material 3 Expressive-style wavy loading indicator.
 * [contained] = true draws the wavy blob inside a rounded container (like M3 ContainedLoadingIndicator);
 * false draws only the wavy blob (use for tiny inline spinners).
 */
@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    containerColor: Color = Color.White.copy(alpha = 0.14f),
    contained: Boolean = true,
    contentDescription: String = "Loading",
) {
    val transition = rememberInfiniteTransition(label = "expressiveLoading")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "expressiveRotation",
    )
    val morph by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "expressiveMorph",
    )

    val containerModifier = modifier
        .semantics {
            this.contentDescription = contentDescription
            liveRegion = LiveRegionMode.Polite
        }
        .then(
            if (contained) {
                Modifier.background(containerColor, RoundedCornerShape(percent = 50))
            } else {
                Modifier
            },
        )

    Box(modifier = containerModifier, contentAlignment = Alignment.Center) {
        val blobPath = remember { Path() }
        Canvas(
            modifier = Modifier
                .fillMaxSize(if (contained) 0.58f else 1f),
        ) {
            val minDim = size.minDimension
            if (minDim <= 0f) return@Canvas
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseRadius = minDim * (0.37f + 0.03f * morph)
            val waveAmp = minDim * (0.09f + 0.055f * morph)
            val lobes = 7
            val steps = 72
            val rotRad = rotation * (PI / 180.0)

            blobPath.reset()
            for (i in 0 until steps) {
                val angle = (2.0 * PI * i) / steps
                val r = baseRadius + waveAmp * sin(lobes * angle + morph * PI * 0.5).toFloat()
                val x = (r * cos(angle + rotRad)).toFloat()
                val y = (r * sin(angle + rotRad)).toFloat()
                if (i == 0) blobPath.moveTo(x, y) else blobPath.lineTo(x, y)
            }
            blobPath.close()

            translate(left = cx, top = cy) {
                drawPath(path = blobPath, color = color)
            }
        }
    }
}

/**
 * Floating contained wavy loading pill shown over existing lyrics while a refresh/re-fetch runs.
 */
@Composable
fun LyricsRefreshIndicator(
    visible: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.80f, animationSpec = tween(220, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 0.80f, animationSpec = tween(160, easing = FastOutSlowInEasing)),
        modifier = modifier,
    ) {
        ExpressiveLoadingIndicator(
            modifier = Modifier.size(38.dp),
            color = accent,
            containerColor = Color.Black.copy(alpha = 0.45f),
            contained = true,
            contentDescription = "Refreshing lyrics",
        )
    }
}

/**
 * Subtle sweeping shimmer overlaid on translated lyric lines while translation is in progress.
 */
@Composable
fun Modifier.lyricsTranslatingShimmer(
    active: Boolean,
    color: Color = Color.White,
    periodMs: Int = 1200,
): Modifier {
    if (!active) return this
    val transition = rememberInfiniteTransition(label = "lyricsTranslateShimmer")
    val sweep by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "lyricsTranslateSweep",
    )
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val highlight = color.copy(alpha = 0.42f)
            onDrawWithContent {
                drawContent()
                val w = size.width.coerceAtLeast(1f)
                val center = w * sweep
                val band = w * 0.38f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, highlight, Color.Transparent),
                        start = Offset(center - band, 0f),
                        end = Offset(center + band, 0f),
                    ),
                    blendMode = BlendMode.SrcAtop,
                )
            }
        }
}
