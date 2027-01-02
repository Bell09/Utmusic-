package com.usic.player.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.usic.player.data.PaletteExtractor
import com.usic.player.model.BackgroundMotion
import com.usic.player.ui.theme.BackgroundMotionSpec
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
import kotlin.math.roundToInt
import kotlin.math.sin

private const val COLOR_TRANSITION_MS = 650

@Composable
fun AmbientBackdrop(
    enabled: Boolean,
    artworkUrl: String?,
    primaryColorHex: String,
    secondaryColorHex: String,
    isDark: Boolean,
    motion: BackgroundMotion = BackgroundMotion.LIQUID,
    emphasize: Boolean = false,
    // Screens that don't supply playback state still get the animated ambient background.
    isPlaying: Boolean = true,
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

    var prevArtBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var curArtBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val artTransition = remember { Animatable(1f) }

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

    LaunchedEffect(enabled, artworkUrl) {
        if (!artworkUrl.isNullOrBlank()) {
            // The Metrolist renderer (forced for every motion mode) loads, saturates and
            // blurs the raw artwork itself, so the legacy 96px pre-blur pipeline is unused.
            return@LaunchedEffect
        }
        if (!enabled || artworkUrl.isNullOrBlank()) {
            if (curArtBitmap != null) {
                prevArtBitmap = curArtBitmap
                curArtBitmap = null
                artTransition.snapTo(0f)
                artTransition.animateTo(1f, tween(COLOR_TRANSITION_MS, easing = UtEasing))
                prevArtBitmap = null
            }
            return@LaunchedEffect
        }
        val loaded = PaletteExtractor.loadBlurredArtwork(context, artworkUrl)
        if (loaded !== curArtBitmap) {
            prevArtBitmap = curArtBitmap
            curArtBitmap = loaded
            artTransition.snapTo(0f)
            artTransition.animateTo(1f, tween(COLOR_TRANSITION_MS, easing = UtEasing))
            prevArtBitmap = null
        }
    }

    if (!enabled) return

    val spec = remember(motion) { motionSpec(motion) }
    val emphasizeFraction by animateFloatAsState(
        targetValue = if (emphasize) 1f else 0f,
        animationSpec = tween(durationMillis = 550, easing = UtEasing),
        label = "liquid_emphasize",
    )
    val flowRateTarget = (if (isPlaying) 1.25f else 0.62f) * (if (emphasize) 1.12f else 1.0f)
    val smoothFlowRate by animateFloatAsState(
        targetValue = flowRateTarget,
        animationSpec = tween(durationMillis = 900, easing = UtEasing),
        label = "liquid_flow_rate",
    )
    val currentFlowRate by rememberUpdatedState(smoothFlowRate)
    val currentDurationScale by rememberUpdatedState(spec.durationScale)

    var liquidTime by remember { mutableFloatStateOf(0f) }
    val activeOrbit = spec.orbitScale > 0f
    LaunchedEffect(activeOrbit) {
        if (!activeOrbit) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    liquidTime += dt * (0.48f / currentDurationScale.coerceAtLeast(0.25f)) * currentFlowRate
                }
                lastNanos = frameNanos
            }
        }
    }

    val currentPalette = {
        val t = fastOutSlowIn(transitionProgress.value.coerceIn(0f, 1f))
        lerpPalette(startPalette, targetPalette, t)
    }

    // Metrolist's exact blurred-rotating-artwork liquid renderer (all API levels).
    // Forced for ALL BackgroundMotion modes when artwork exists; without artwork the
    // palette-based AMBIENT/FLOWING/LIQUID/VIBRANT renderers below remain as a fallback.
    val metroLiquid = !artworkUrl.isNullOrBlank()

    if (metroLiquid) {
        MetrolistLiquidBackground(
            artworkUrl = artworkUrl,
            modifier = modifier,
            isPlaying = isPlaying,
            isDark = isDark,
        )
        return
    }

    // No artwork URL: the palette/canvas plume fallback for all four motion modes.
    LiquidCanvasFallback(
        paletteProvider = currentPalette,
        timeProvider = { liquidTime },
        spec = spec,
        emphasizeProvider = { emphasizeFraction },
        curArt = curArtBitmap,
        prevArt = prevArtBitmap,
        artBlendProvider = { fastOutSlowIn(artTransition.value.coerceIn(0f, 1f)) },
        modifier = modifier,
    )
}

@Composable
private fun LiquidCanvasFallback(
    paletteProvider: () -> GradientPalette,
    timeProvider: () -> Float,
    spec: BackgroundMotionSpec,
    emphasizeProvider: () -> Float,
    curArt: Bitmap?,
    prevArt: Bitmap?,
    artBlendProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val wavePath1 = remember { Path() }
    val wavePath2 = remember { Path() }
    val curImage = remember(curArt) { curArt?.asImageBitmap() }
    val prevImage = remember(prevArt) { prevArt?.asImageBitmap() }
    val canvasModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        modifier
            .fillMaxSize()
            .blur(radius = 22.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            .graphicsLayer()
    } else {
        modifier.fillMaxSize().graphicsLayer()
    }

    Canvas(modifier = canvasModifier) {
        val c = paletteProvider()
        val phase = timeProvider()
        val emp = emphasizeProvider().coerceIn(0f, 1f)
        val orbit = spec.orbitScale
        val artBlend = artBlendProvider().coerceIn(0f, 1f)

        val w = size.width
        val h = size.height
        val maxDim = max(w, h)
        val p2 = phase * 1.45f
        val pulse = 1f + 0.14f * sin(p2)

        val baseOrb = if (c.isDark) 0.72f + 0.14f * emp else 0.68f + 0.14f * emp
        val orbAlpha = (baseOrb * spec.orbAlphaBoost).coerceIn(0f, 0.95f)
        val scrimAlpha = if (c.isDark) 0.22f - 0.08f * emp else 0.18f - 0.06f * emp

        val bgStart = lerpColor(c.base, c.primary, if (c.isDark) 0.26f else 0.19f)
        val bgEnd = lerpColor(c.base, c.secondary, if (c.isDark) 0.24f else 0.17f)

        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(bgStart, c.base, bgEnd),
                start = Offset(w * (0.20f + 0.28f * cos(phase * 0.65f)), 0f),
                end = Offset(w * (0.80f - 0.28f * cos(phase * 0.65f)), h),
            ),
        )

        fun drawLiquidPlume(
            cx: Float,
            cy: Float,
            radius: Float,
            scaleX: Float,
            scaleY: Float,
            angleDeg: Float,
            color: Color,
            alpha: Float,
        ) {
            val safeR = radius.coerceAtLeast(1f)
            withTransform({
                translate(left = cx, top = cy)
                rotate(degrees = angleDeg, pivot = Offset.Zero)
                scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero)
            }) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                        center = Offset.Zero,
                        radius = safeR,
                    ),
                    radius = safeR,
                    center = Offset.Zero,
                )
            }
        }

        drawLiquidPlume(
            cx = w * (0.28f + 0.34f * orbit * sin(phase * 0.55f)),
            cy = h * (0.25f + 0.26f * orbit * cos(phase * 0.43f)),
            radius = maxDim * 0.64f * pulse,
            scaleX = 1.32f,
            scaleY = 0.84f,
            angleDeg = (phase * 18f) % 360f,
            color = c.primary,
            alpha = orbAlpha,
        )
        drawLiquidPlume(
            cx = w * (0.74f - 0.32f * orbit * cos(phase * 0.47f + 1.2f)),
            cy = h * (0.68f + 0.26f * orbit * sin(phase * 0.61f + 0.6f)),
            radius = maxDim * 0.68f * (2f - pulse),
            scaleX = 0.88f,
            scaleY = 1.28f,
            angleDeg = (-phase * 14f + 35f) % 360f,
            color = c.secondary,
            alpha = orbAlpha * 0.90f,
        )
        drawLiquidPlume(
            cx = w * (0.48f + 0.35f * orbit * cos(phase * 0.68f + 2.4f)),
            cy = h * (0.46f - 0.28f * orbit * sin(phase * 0.52f + 1.9f)),
            radius = maxDim * 0.60f * pulse,
            scaleX = 1.22f,
            scaleY = 0.92f,
            angleDeg = (phase * 22f + 70f) % 360f,
            color = c.tertiary,
            alpha = orbAlpha * 0.80f,
        )
        drawLiquidPlume(
            cx = w * (0.58f - 0.26f * orbit * sin(phase * 0.39f + 0.8f)),
            cy = h * (0.32f - 0.24f * orbit * cos(phase * 0.64f + 2.7f)),
            radius = maxDim * 0.48f * (2f - pulse),
            scaleX = 1.35f,
            scaleY = 0.78f,
            angleDeg = (-phase * 20f + 115f) % 360f,
            color = c.highlight,
            alpha = orbAlpha * (0.38f + 0.22f * emp),
        )

        fun drawBlurredArtLayer(img: androidx.compose.ui.graphics.ImageBitmap, weight: Float) {
            if (weight <= 0.01f) return
            val tile1 = (maxDim * 1.48f).roundToInt().coerceAtLeast(1)
            val tile2 = (maxDim * 1.72f).roundToInt().coerceAtLeast(1)
            val layerAlpha = (if (c.isDark) 0.78f else 0.38f) * weight

            withTransform({
                translate(
                    left = w * (0.5f + 0.08f * sin(phase * 0.28f)),
                    top = h * (0.5f + 0.07f * cos(phase * 0.23f)),
                )
                rotate(degrees = (phase * 8.5f) % 360f, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = img,
                    dstOffset = IntOffset(-tile1 / 2, -tile1 / 2),
                    dstSize = IntSize(tile1, tile1),
                    alpha = layerAlpha,
                    filterQuality = FilterQuality.Medium,
                )
            }
            withTransform({
                translate(
                    left = w * (0.5f - 0.09f * cos(phase * 0.22f + 0.9f)),
                    top = h * (0.5f + 0.08f * sin(phase * 0.27f)),
                )
                rotate(degrees = (-phase * 6.8f + 105f) % 360f, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = img,
                    dstOffset = IntOffset(-tile2 / 2, -tile2 / 2),
                    dstSize = IntSize(tile2, tile2),
                    alpha = layerAlpha * 0.45f,
                    filterQuality = FilterQuality.Medium,
                )
            }
        }

        if (prevImage != null) {
            drawBlurredArtLayer(prevImage, 1f - artBlend)
        }
        if (curImage != null) {
            drawBlurredArtLayer(curImage, artBlend)
        }

        val ribbonAlpha = (spec.causticStrength * (0.14f + 0.10f * emp)).coerceIn(0.04f, 0.32f)
        val yMid1 = h * (0.38f + 0.10f * sin(phase * 0.52f))
        wavePath1.reset()
        wavePath1.moveTo(-w * 0.1f, h)
        wavePath1.lineTo(-w * 0.1f, yMid1)
        wavePath1.cubicTo(
            w * 0.25f,
            yMid1 - h * 0.18f * cos(phase * 0.7f),
            w * 0.70f,
            yMid1 + h * 0.20f * sin(phase * 0.6f + 1f),
            w * 1.1f,
            yMid1 - h * 0.06f * sin(phase * 0.4f),
        )
        wavePath1.lineTo(w * 1.1f, h)
        wavePath1.close()
        drawPath(
            path = wavePath1,
            brush = Brush.verticalGradient(
                colors = listOf(c.highlight.copy(alpha = ribbonAlpha), Color.Transparent),
                startY = (yMid1 - h * 0.22f).coerceAtLeast(0f),
                endY = h,
            ),
        )

        val yMid2 = h * (0.62f + 0.09f * cos(phase * 0.48f + 0.8f))
        wavePath2.reset()
        wavePath2.moveTo(-w * 0.1f, 0f)
        wavePath2.lineTo(-w * 0.1f, yMid2)
        wavePath2.cubicTo(
            w * 0.32f,
            yMid2 + h * 0.16f * sin(phase * 0.65f + 0.4f),
            w * 0.68f,
            yMid2 - h * 0.18f * cos(phase * 0.55f + 1.5f),
            w * 1.1f,
            yMid2 + h * 0.07f * cos(phase * 0.45f),
        )
        wavePath2.lineTo(w * 1.1f, 0f)
        wavePath2.close()
        drawPath(
            path = wavePath2,
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, c.tertiary.copy(alpha = ribbonAlpha * 0.85f)),
                startY = 0f,
                endY = (yMid2 + h * 0.20f).coerceAtMost(h),
            ),
        )

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    c.base.copy(alpha = if (c.isDark) scrimAlpha * 0.72f else scrimAlpha * 0.55f),
                    c.base.copy(alpha = if (c.isDark) scrimAlpha * 1.15f else scrimAlpha * 0.85f),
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
    motion: BackgroundMotion = BackgroundMotion.LIQUID,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val spec = remember(motion) { motionSpec(motion) }
    val infinite = rememberInfiniteTransition(label = "art_glow")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween((3600f * spec.durationScale).toInt().coerceAtLeast(1200)),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow_scale",
    )
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween((6400f * spec.durationScale).toInt().coerceAtLeast(2400)),
            repeatMode = RepeatMode.Restart,
        ),
        label = "glow_drift",
    )
    val inner = remember(primaryColor, highlightColor) { lerpColor(primaryColor, highlightColor, 0.42f) }

    Canvas(modifier = modifier) {
        val radius = (size.minDimension * 0.72f) * pulse
        val offset = Offset(
            x = center.x + size.minDimension * 0.04f * cos(drift),
            y = center.y + size.minDimension * 0.04f * sin(drift),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    inner.copy(alpha = 0.50f),
                    primaryColor.copy(alpha = 0.18f),
                    Color.Transparent,
                ),
                center = offset,
                radius = radius.coerceAtLeast(1f),
            ),
            radius = radius.coerceAtLeast(1f),
            center = offset,
        )
    }
}
