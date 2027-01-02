package com.usic.player.ui.components

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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

/** Material 3 Expressive determinate circular wavy progress indicator with optional multi-stop gradient & glow. */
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
    val glowStrokeWide = remember(baseStrokeWidthPx) {
        Stroke(width = baseStrokeWidthPx * 2.75f, cap = StrokeCap.Round)
    }
    val glowStrokeMid = remember(baseStrokeWidthPx) {
        Stroke(width = baseStrokeWidthPx * 1.70f, cap = StrokeCap.Round)
    }
    val sheenStroke = remember(baseStrokeWidthPx) {
        Stroke(width = (baseStrokeWidthPx * 0.28f).coerceAtLeast(1f), cap = StrokeCap.Round)
    }
    val sheenColors = remember(isDarkSurface) {
        listOf(
            Color.White.copy(alpha = if (isDarkSurface) 0.16f else 0.12f),
            Color.White.copy(alpha = if (isDarkSurface) 0.38f else 0.24f),
            Color.White.copy(alpha = if (isDarkSurface) 0.72f else 0.45f),
        )
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Soft ambient radial glow aura behind the ring
        if (glowEnabled) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = progress().coerceIn(0f, 1f)
                if (p > 0.005f) {
                    val auraRadius = (size.maxDimension * 0.85f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to c2.copy(alpha = if (isDarkSurface) 0.24f else 0.16f),
                            0.48f to c1.copy(alpha = if (isDarkSurface) 0.16f else 0.10f),
                            0.78f to c0.copy(alpha = if (isDarkSurface) 0.07f else 0.04f),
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

        // Multi-tier stroke glow matching WavyProgress
        if (glowEnabled) {
            val wideAlpha = if (isDarkSurface) 0.22f else 0.14f
            CircularWavyProgressIndicator(
                progress = progress,
                modifier = Modifier
                    .fillMaxSize()
                    .tintWithSweepGradient(
                        colors = listOf(
                            c0.copy(alpha = wideAlpha * 0.72f),
                            c1.copy(alpha = wideAlpha * 0.88f),
                            c2.copy(alpha = wideAlpha),
                        ),
                        progressProvider = progress,
                    ),
                color = Color.White,
                trackColor = Color.Transparent,
                stroke = glowStrokeWide,
                trackStroke = baseStroke,
                amplitude = { p ->
                    if (animateWave) WavyProgressIndicatorDefaults.indicatorAmplitude(p) else 0f
                },
            )
            val midAlpha = if (isDarkSurface) 0.36f else 0.22f
            CircularWavyProgressIndicator(
                progress = progress,
                modifier = Modifier
                    .fillMaxSize()
                    .tintWithSweepGradient(
                        colors = listOf(
                            c0.copy(alpha = midAlpha * 0.72f),
                            c1.copy(alpha = midAlpha * 0.88f),
                            c2.copy(alpha = midAlpha),
                        ),
                        progressProvider = progress,
                    ),
                color = Color.White,
                trackColor = Color.Transparent,
                stroke = glowStrokeMid,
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

        // Inner white specular sheen matching WavyProgress
        if (glowEnabled) {
            CircularWavyProgressIndicator(
                progress = progress,
                modifier = Modifier
                    .fillMaxSize()
                    .tintWithSweepGradient(colors = sheenColors, progressProvider = progress),
                color = Color.White,
                trackColor = Color.Transparent,
                stroke = sheenStroke,
                trackStroke = baseStroke,
                amplitude = { p ->
                    if (animateWave) WavyProgressIndicatorDefaults.indicatorAmplitude(p) else 0f
                },
            )
        }
    }
}

/** Material 3 Expressive pull-to-refresh indicator with optional progress-bar gradient & glow. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.White,
    color: Color = Color.White,
    elevation: Dp = if (containerColor == Color.Transparent) 0.dp else PullToRefreshDefaults.Elevation,
    glowColors: List<Color> = emptyList(),
    glowEnabled: Boolean = false,
    isDarkSurface: Boolean = true,
) {
    if (glowColors.size < 2) {
        PullToRefreshDefaults.LoadingIndicator(
            state = state,
            isRefreshing = isRefreshing,
            modifier = modifier,
            containerColor = containerColor,
            color = color,
            elevation = elevation,
        )
        return
    }

    val pullStrength = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1f)
    val c0 = glowColors[0]
    val c1 = glowColors[glowColors.size / 2]
    val c2 = glowColors.last()

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (glowEnabled && pullStrength > 0.02f) {
            // Soft outer neon aura matching the progress bar glow
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val s = 1.55f
                        scaleX = s
                        scaleY = s
                        alpha = pullStrength
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = (size.maxDimension * 0.56f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to c2.copy(alpha = if (isDarkSurface) 0.34f else 0.22f),
                            0.42f to c1.copy(alpha = if (isDarkSurface) 0.22f else 0.14f),
                            0.72f to c0.copy(alpha = if (isDarkSurface) 0.10f else 0.06f),
                            1.0f to Color.Transparent,
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                }
            }

            // Blurred glow silhouette of the morphing refresh shape on Android 12+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PullToRefreshDefaults.LoadingIndicator(
                    state = state,
                    isRefreshing = isRefreshing,
                    modifier = Modifier
                        .blur(radius = 8.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            alpha = (0.72f * pullStrength).coerceIn(0f, 1f)
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.linearGradient(
                                    0.0f to c0,
                                    0.58f to c1,
                                    1.0f to c2,
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height),
                                ),
                                blendMode = BlendMode.SrcIn,
                            )
                        },
                    containerColor = Color.Transparent,
                    color = Color.White,
                    elevation = 0.dp,
                )
            }
        }

        // Foreground morphing indicator tinted with the exact progress-bar gradient
        PullToRefreshDefaults.LoadingIndicator(
            state = state,
            isRefreshing = isRefreshing,
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.linearGradient(
                            0.0f to c0,
                            0.58f to c1,
                            1.0f to c2,
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                        blendMode = BlendMode.SrcIn,
                    )
                },
            containerColor = containerColor,
            color = Color.White,
            elevation = elevation,
        )
    }
}
