package com.usic.player.ui.components

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive loading helpers.
 *
 * Wrapper behavior (semantics, labels, and color conventions) adapted from Metrolist
 * (GPL-3.0), which wraps the native Material 3 Expressive loading APIs in
 * `WavyProgressIndicators.kt` and `RefreshIndicator.kt`.
 */

/**
 * Native Material 3 Expressive loading indicator.
 * [contained] = true draws [ContainedLoadingIndicator] (wavy shape inside a circular container);
 * false draws the bare [LoadingIndicator] (use for small inline spinners).
 *
 * Requires Material3 1.5.0+ (Compose BOM 2026.11.01+).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    containerColor: Color = Color.White.copy(alpha = 0.14f),
    contained: Boolean = true,
    contentDescription: String = "Loading",
) {
    val semanticsModifier = modifier.semantics {
        this.contentDescription = contentDescription
        liveRegion = LiveRegionMode.Polite
    }
    if (contained) {
        ContainedLoadingIndicator(
            modifier = semanticsModifier,
            containerColor = containerColor,
            indicatorColor = color,
        )
    } else {
        LoadingIndicator(
            modifier = semanticsModifier,
            color = color,
        )
    }
}

/** Convenience wrapper for the contained Material 3 Expressive loading indicator. */
@Composable
fun ContainedExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    containerColor: Color = Color.White.copy(alpha = 0.14f),
    contentDescription: String = "Loading",
) {
    ExpressiveLoadingIndicator(
        modifier = modifier,
        color = color,
        containerColor = containerColor,
        contained = true,
        contentDescription = contentDescription,
    )
}

/** Centered contained loading indicator for full-screen or large content areas. */
@Composable
fun ExpressiveLoadingScreen(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    containerColor: Color = Color.White.copy(alpha = 0.14f),
    contentDescription: String = "Loading",
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        ExpressiveLoadingIndicator(
            modifier = Modifier.size(48.dp),
            color = color,
            containerColor = containerColor,
            contained = true,
            contentDescription = contentDescription,
        )
    }
}

/** Material 3 Expressive indeterminate linear wavy progress indicator. */
@Composable
fun WavyLinearProgressIndicator(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.12f),
) {
    LinearWavyProgressIndicator(
        modifier = modifier,
        color = color,
        trackColor = trackColor,
    )
}

private fun Modifier.tintWithSweepGradient(
    colors: List<Color>,
    progressProvider: () -> Float,
): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    val played = progressProvider().coerceIn(0.18f, 1f)
    val c0 = colors.first()
    val c1 = colors[colors.size / 2]
    val c2 = colors.last()
    val sweepBrush = Brush.sweepGradient(
        0.0f to c0,
        (played * 0.58f).coerceIn(0.05f, 0.90f) to c1,
        played to c2,
        1.0f to c2,
        center = center,
    )
    rotate(degrees = -90f, pivot = center) {
        drawRect(
            brush = sweepBrush,
            topLeft = Offset(-size.width * 0.5f, -size.height * 0.5f),
            size = Size(size.width * 2f, size.height * 2f),
            blendMode = BlendMode.SrcIn,
        )
    }
}

/** Material 3 Expressive determinate circular wavy progress indicator with optional multi-stop gradient & normalized soft glow. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WavyCircularProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.3f),
    animateWave: Boolean = true,
    waveColors: List<Color> = emptyList(),
    glowEnabled: Boolean = false,
    isDarkSurface: Boolean = true,
) {
    if (waveColors.size < 2) {
        CircularWavyProgressIndicator(
            progress = progress,
            modifier = modifier,
            color = color,
            trackColor = trackColor,
            amplitude = { p ->
                if (animateWave) WavyProgressIndicatorDefaults.indicatorAmplitude(p) else 0f
            },
        )
        return
    }

    val density = LocalDensity.current
    val baseStrokeWidthPx = remember(density) { with(density) { 4.dp.toPx() } }
    val c0 = waveColors[0]
    val c1 = waveColors[waveColors.size / 2]
    val c2 = waveColors.last()
    val baseStroke = remember(baseStrokeWidthPx) {
        Stroke(width = baseStrokeWidthPx, cap = StrokeCap.Round)
    }
    val softGlowStroke = remember(baseStrokeWidthPx) {
        Stroke(width = baseStrokeWidthPx * 1.45f, cap = StrokeCap.Round)
    }

    Box(
        modifier = modifier.graphicsLayer { clip = false },
        contentAlignment = Alignment.Center,
    ) {
        // Gentle, normalized ambient tint behind the wavy ring
        if (glowEnabled) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { clip = false },
            ) {
                val p = progress().coerceIn(0f, 1f)
                if (p > 0.005f) {
                    val auraRadius = (size.maxDimension * 0.62f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to c1.copy(alpha = if (isDarkSurface) 0.11f else 0.06f),
                            0.55f to c0.copy(alpha = if (isDarkSurface) 0.05f else 0.025f),
                            1.0f to Color.Transparent,
                            center = center,
                            radius = auraRadius,
                        ),
                        radius = auraRadius,
                        center = center,
                    )
                }
            }
        }

        // Track ring alone
        CircularWavyProgressIndicator(
            progress = progress,
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent,
            trackColor = trackColor,
            stroke = baseStroke,
            trackStroke = baseStroke,
            amplitude = { p ->
                if (animateWave) WavyProgressIndicatorDefaults.indicatorAmplitude(p) else 0f
            },
        )

        // Single normalized smooth glow pass (no stacked chunky steps)
        if (glowEnabled) {
            val glowAlpha = if (isDarkSurface) 0.34f else 0.18f
            val glowModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier
                    .fillMaxSize()
                    .blur(radius = 5.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                    .graphicsLayer { alpha = glowAlpha }
                    .tintWithSweepGradient(
                        colors = listOf(c0, c1, c2),
                        progressProvider = progress,
                    )
            } else {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = glowAlpha * 0.45f }
                    .tintWithSweepGradient(
                        colors = listOf(c0, c1, c2),
                        progressProvider = progress,
                    )
            }
            CircularWavyProgressIndicator(
                progress = progress,
                modifier = glowModifier,
                color = Color.White,
                trackColor = Color.Transparent,
                stroke = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) baseStroke else softGlowStroke,
                trackStroke = baseStroke,
                amplitude = { p ->
                    if (animateWave) WavyProgressIndicatorDefaults.indicatorAmplitude(p) else 0f
                },
            )
        }

        // Crisp gradient active wave stroke
        CircularWavyProgressIndicator(
            progress = progress,
            modifier = Modifier
                .fillMaxSize()
                .tintWithSweepGradient(colors = waveColors, progressProvider = progress),
            color = Color.White,
            trackColor = Color.Transparent,
            stroke = baseStroke,
            trackStroke = baseStroke,
            amplitude = { p ->
                if (animateWave) WavyProgressIndicatorDefaults.indicatorAmplitude(p) else 0f
            },
        )
    }
}

/** Material 3 Expressive pull-to-refresh indicator tinted with the progress-bar gradient (no glow, no cutoff). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    color: Color = Color.White,
    elevation: Dp = 0.dp,
    glowColors: List<Color> = emptyList(),
    @Suppress("UNUSED_PARAMETER") glowEnabled: Boolean = false,
    @Suppress("UNUSED_PARAMETER") isDarkSurface: Boolean = true,
) {
    val pullFraction = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1.35f)
    if (pullFraction <= 0.01f && !isRefreshing) return

    val hasGradient = glowColors.size >= 2
    val c0 = if (hasGradient) glowColors[0] else color
    val c1 = if (hasGradient) glowColors[glowColors.size / 2] else color
    val c2 = if (hasGradient) glowColors.last() else color

    val density = LocalDensity.current
    val targetOffsetPx = remember(density) { with(density) { 44.dp.toPx() } }
    val startOffsetPx = remember(density) { with(density) { (-16).dp.toPx() } }
    val visualAlpha = (pullFraction * 1.4f).coerceIn(0f, 1f)
    val visualScale = (0.72f + 0.28f * pullFraction.coerceIn(0f, 1f))

    // Translate the padded layer itself so the SrcIn gradient never slices the morphing wave crest.
    Box(
        modifier = modifier
            .graphicsLayer {
                clip = false
                translationY = startOffsetPx + (targetOffsetPx - startOffsetPx) * pullFraction.coerceIn(0f, 1.25f)
                alpha = visualAlpha
                scaleX = visualScale
                scaleY = visualScale
            }
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicator(
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer {
                    clip = false
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    if (hasGradient) {
                        drawRect(
                            brush = Brush.linearGradient(
                                0.0f to c0,
                                0.55f to c1,
                                1.0f to c2,
                                start = Offset.Zero,
                                end = Offset(size.width, size.height),
                            ),
                            blendMode = BlendMode.SrcIn,
                        )
                    }
                },
            color = if (hasGradient) Color.White else color,
        )
    }
}
