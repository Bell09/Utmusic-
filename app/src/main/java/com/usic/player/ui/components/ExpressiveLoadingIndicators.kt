package com.usic.player.ui.components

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

/** Material 3 Expressive determinate circular wavy progress indicator. */
@Composable
fun WavyCircularProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.3f),
    animateWave: Boolean = true,
) {
    CircularWavyProgressIndicator(
        progress = progress,
        modifier = modifier,
        color = color,
        trackColor = trackColor,
        amplitude = { p ->
            if (animateWave) WavyProgressIndicatorDefaults.indicatorAmplitude(p) else 0f
        },
    )
}

/** Material 3 Expressive pull-to-refresh indicator. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.White,
    color: Color = Color.White,
    elevation: Dp = if (containerColor == Color.Transparent) 0.dp else PullToRefreshDefaults.Elevation,
) {
    PullToRefreshDefaults.LoadingIndicator(
        state = state,
        isRefreshing = isRefreshing,
        modifier = modifier,
        containerColor = containerColor,
        color = color,
        elevation = elevation,
    )
}
