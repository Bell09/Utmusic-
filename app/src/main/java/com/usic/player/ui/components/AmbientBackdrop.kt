package com.usic.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.usic.player.data.PaletteExtractor
import com.usic.player.model.BackgroundMotion
import com.usic.player.ui.theme.GradientPalette
import com.usic.player.ui.theme.defaultGradientColors
import com.usic.player.ui.theme.fastOutSlowIn
import com.usic.player.ui.theme.gradientColorsFromHexPair
import com.usic.player.ui.theme.lerpColor
import com.usic.player.ui.theme.lerpPalette
import com.usic.player.ui.theme.motionSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val TWO_PI = (PI * 2.0).toFloat()
private const val COLOR_TRANSITION_MS = 650

@Composable
fun AmbientBackdrop(
    enabled: Boolean,
    artworkUrl: String?,
    primaryColorHex: String,
    secondaryColorHex: String,
    isDark: Boolean,
    motion: BackgroundMotion = BackgroundMotion.FLOWING,
    emphasize: Boolean = false,
    initialPalette: GradientPalette? = null,
    onPaletteChange: ((GradientPalette) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val fallback = remember(primaryColorHex, secondaryColorHex, isDark) {
        if (primaryColorHex.isNotBlank()) {
            gradientColorsFromHexPair(primaryColorHex, secondaryColorHex, isDark)
        } else {
            defaultGradientColors(isDark)
        }
    }

    var startPalette by remember { mutableStateOf(initialPalette ?: fallback) }
    var targetPalette by remember { mutableStateOf(initialPalette ?: fallback) }
    val transitionProgress = remember { Animatable(1f) }

    LaunchedEffect(enabled, artworkUrl, fallback, isDark, initialPalette) {
        if (initialPalette != null) {
            if (initialPalette != targetPalette) {
                startPalette = lerpPalette(startPalette, targetPalette, transitionProgress.value)
                targetPalette = initialPalette
                transitionProgress.snapTo(0f)
                onPaletteChange?.invoke(initialPalette)
                transitionProgress.animateTo(1f, tween(COLOR_TRANSITION_MS, easing = UtEasing))
            }
            return@LaunchedEffect
        }
        if (!enabled) {
            startPalette = fallback
            targetPalette = fallback
            transitionProgress.snapTo(1f)
            onPaletteChange?.invoke(fallback)
            return@LaunchedEffect
        }
        startPalette = lerpPalette(startPalette, targetPalette, transitionProgress.value)
        targetPalette = fallback
        transitionProgress.snapTo(0f)
        onPaletteChange?.invoke(fallback)

        if (!artworkUrl.isNullOrBlank()) {
            val extracted = PaletteExtractor.extractFromUrl(context, artworkUrl, isDark, fallback)
            if (extracted != targetPalette) {
                targetPalette = extracted
                onPaletteChange?.invoke(extracted)
            }
        }
        transitionProgress.animateTo(1f, tween(COLOR_TRANSITION_MS, easing = UtEasing))
    }

    if (!enabled) return

    val spec = remember(motion) { motionSpec(motion) }
    val orbit = spec.orbitScale
    val phase = if (orbit <= 0f) {
        0f
    } else {
        val cycleMs = (12_000f * spec.durationScale).toInt().coerceAtLeast(3_000)
        val infiniteTransition = rememberInfiniteTransition(label = "ambient_orbits")
        val animPhase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = TWO_PI,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = cycleMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orb_phase",
        )
        animPhase
    }

    Canvas(modifier = modifier.fillMaxSize().graphicsLayer()) {
        val t = fastOutSlowIn(transitionProgress.value.coerceIn(0f, 1f))
        val c = lerpPalette(startPalette, targetPalette, t)

        val w = size.width
        val h = size.height
        val maxDim = max(w, h)
        val p2 = phase * 2f
        val pulse = 1f + 0.12f * sin(p2)

        val orbAlpha = (
            (if (c.isDark) {
                if (emphasize) 0.86f else 0.72f
            } else {
                if (emphasize) 0.82f else 0.68f
            }) * spec.orbAlphaBoost
            ).coerceIn(0f, 0.95f)

        val scrimAlpha = if (c.isDark) {
            if (emphasize) 0.14f else 0.22f
        } else {
            if (emphasize) 0.08f else 0.16f
        }

        val bgStart = lerpColor(c.base, c.primary, if (c.isDark) 0.24f else 0.18f)
        val bgEnd = lerpColor(c.base, c.secondary, if (c.isDark) 0.22f else 0.16f)

        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(bgStart, c.base, bgEnd),
                start = Offset(w * (0.2f + 0.28f * cos(phase)), 0f),
                end = Offset(w * (0.8f - 0.28f * cos(phase)), h),
            ),
        )

        fun drawOrb(cx: Float, cy: Float, radius: Float, color: Color, alpha: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = radius.coerceAtLeast(1f),
                ),
                radius = radius.coerceAtLeast(1f),
                center = Offset(cx, cy),
            )
        }

        drawOrb(
            w * (0.26f + 0.36f * orbit * sin(phase)),
            h * (0.24f + 0.26f * orbit * cos(phase)),
            maxDim * 0.68f * pulse,
            c.primary,
            orbAlpha,
        )
        drawOrb(
            w * (0.76f + 0.34f * orbit * cos(phase + 1.1f)),
            h * (0.70f + 0.28f * orbit * sin(p2) * 0.85f),
            maxDim * 0.72f * (2f - pulse),
            c.secondary,
            orbAlpha * 0.9f,
        )
        drawOrb(
            w * (0.48f + 0.38f * orbit * sin(phase + 2.3f)),
            h * (0.48f + 0.32f * orbit * cos(p2 + 0.6f)),
            maxDim * 0.64f * pulse,
            c.tertiary,
            orbAlpha * 0.8f,
        )
        drawOrb(
            w * (0.60f + 0.30f * orbit * cos(p2 + 1.8f)),
            h * (0.30f + 0.26f * orbit * sin(phase + 0.7f)),
            maxDim * 0.50f * (2f - pulse),
            c.highlight,
            orbAlpha * (if (emphasize) 0.56f else 0.36f),
        )

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    c.base.copy(alpha = scrimAlpha * 0.45f),
                    c.base.copy(alpha = scrimAlpha * 0.95f),
                ),
            ),
        )
    }
}

@Composable
fun AlbumArtGlow(
    enabled: Boolean,
    primaryColor: Color,
    highlightColor: Color,
    motion: BackgroundMotion = BackgroundMotion.FLOWING,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val spec = remember(motion) { motionSpec(motion) }
    val infinite = rememberInfiniteTransition(label = "art_glow")
    val pulse by infinite.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween((3600f * spec.durationScale).toInt()),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow_scale",
    )
    val inner = remember(primaryColor, highlightColor) { lerpColor(primaryColor, highlightColor, 0.4f) }

    Canvas(modifier = modifier) {
        val radius = (size.minDimension * 0.72f) * pulse
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    inner.copy(alpha = 0.48f),
                    primaryColor.copy(alpha = 0.16f),
                    Color.Transparent,
                ),
                center = center,
                radius = radius.coerceAtLeast(1f),
            ),
            radius = radius.coerceAtLeast(1f),
            center = center,
        )
    }
}
