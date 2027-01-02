package com.usic.player.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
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
import kotlin.math.sin

private const val COLOR_TRANSITION_MS = 650

private const val LIQUID_AGSL_SHADER = """
uniform float2 uResolution;
uniform float uTime;
uniform float uWarp;
uniform float uCaustic;
uniform float uBoost;
uniform float uEmphasize;
uniform float uIsDark;
uniform float3 uBase;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float3 uTertiary;
uniform float3 uHighlight;

float2 fluidCurl(float2 p, float t) {
    float2 v = float2(0.0, 0.0);
    v.x = sin(p.y * 2.15 + t * 0.85) * 0.55 + cos(p.y * 4.30 - t * 0.62 + p.x * 1.40) * 0.28;
    v.y = cos(p.x * 2.05 - t * 0.78) * 0.55 + sin(p.x * 4.10 + t * 0.58 - p.y * 1.35) * 0.28;
    return v;
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res - 0.5;
    float minDim = min(res.x, res.y);
    float2 ap = uv * (res / max(minDim, 1.0)) * 0.72;

    float t = uTime;
    float2 q = fluidCurl(ap * 1.45, t * 0.72);
    float2 r = fluidCurl(ap * 1.95 + q * (0.95 * uWarp), -t * 0.58 + 1.7);
    float2 warped = uv + (q * 0.16 + r * 0.11) * uWarp;

    float2 c1 = float2(0.32 * sin(t * 0.55), 0.28 * cos(t * 0.43));
    float2 c2 = float2(-0.34 * cos(t * 0.47 + 1.2), 0.31 * sin(t * 0.61 + 0.6));
    float2 c3 = float2(0.26 * cos(t * 0.68 + 2.4), -0.30 * sin(t * 0.52 + 1.9));
    float2 c4 = float2(-0.22 * sin(t * 0.39 + 0.8), -0.24 * cos(t * 0.64 + 2.7));

    float d1 = length((warped - c1) * float2(0.95, 1.22));
    float d2 = length((warped - c2) * float2(1.18, 0.88));
    float d3 = length((warped - c3) * float2(1.05, 1.10));
    float d4 = length((warped - c4) * float2(0.90, 1.25));

    float w1 = exp(-d1 * d1 * 2.55) * uBoost;
    float w2 = exp(-d2 * d2 * 2.35) * (0.92 * uBoost);
    float w3 = exp(-d3 * d3 * 2.75) * (0.85 * uBoost);
    float w4 = exp(-d4 * d4 * 3.20) * mix(0.45, 0.74, uEmphasize) * uBoost;

    float3 col = uBase;
    col = mix(col, uPrimary, clamp(w1 * 0.78, 0.0, 0.94));
    col = mix(col, uSecondary, clamp(w2 * 0.74, 0.0, 0.92));
    col = mix(col, uTertiary, clamp(w3 * 0.68, 0.0, 0.90));
    col = mix(col, uHighlight, clamp(w4 * 0.62, 0.0, 0.88));

    float crest = clamp(dot(q, r) * 0.55 + 0.5, 0.0, 1.0);
    float ribbon = pow(crest, 2.8) * uCaustic * mix(0.28, 0.48, uEmphasize);
    col += (uHighlight - uBase) * ribbon;

    float vNorm = clamp(fragCoord.y / res.y, 0.0, 1.0);
    float scrimBase = uIsDark > 0.5
        ? mix(0.20, 0.12, uEmphasize)
        : mix(0.14, 0.07, uEmphasize);
    float scrimAmt = mix(scrimBase * 0.42, scrimBase, vNorm);
    col = mix(col, uBase, scrimAmt);

    float dither = (fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453) - 0.5) * (1.0 / 255.0);
    col = clamp(col + float3(dither, dither, dither), 0.0, 1.0);
    return half4(half(col.r), half(col.g), half(col.b), half(1.0));
}
"""

@Composable
fun AmbientBackdrop(
    enabled: Boolean,
    artworkUrl: String?,
    primaryColorHex: String,
    secondaryColorHex: String,
    isDark: Boolean,
    motion: BackgroundMotion = BackgroundMotion.LIQUID,
    emphasize: Boolean = false,
    isPlaying: Boolean = false,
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

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember {
            runCatching { RuntimeShader(LIQUID_AGSL_SHADER) }.getOrNull()
        }
        if (shader != null) {
            LiquidShaderRenderer(
                shader = shader,
                paletteProvider = currentPalette,
                timeProvider = { liquidTime },
                spec = spec,
                emphasizeProvider = { emphasizeFraction },
                modifier = modifier,
            )
            return
        }
    }

    LiquidCanvasFallback(
        paletteProvider = currentPalette,
        timeProvider = { liquidTime },
        spec = spec,
        emphasizeProvider = { emphasizeFraction },
        modifier = modifier,
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LiquidShaderRenderer(
    shader: RuntimeShader,
    paletteProvider: () -> GradientPalette,
    timeProvider: () -> Float,
    spec: BackgroundMotionSpec,
    emphasizeProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val brush = remember(shader) { ShaderBrush(shader) }

    Canvas(modifier = modifier.fillMaxSize().graphicsLayer()) {
        val c = paletteProvider()
        val t = timeProvider()
        val emp = emphasizeProvider().coerceIn(0f, 1f)

        shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("uTime", t)
        shader.setFloatUniform("uWarp", spec.liquidWarp)
        shader.setFloatUniform("uCaustic", spec.causticStrength)
        shader.setFloatUniform("uBoost", spec.orbAlphaBoost)
        shader.setFloatUniform("uEmphasize", emp)
        shader.setFloatUniform("uIsDark", if (c.isDark) 1f else 0f)
        shader.setFloatUniform("uBase", c.base.red, c.base.green, c.base.blue)
        shader.setFloatUniform("uPrimary", c.primary.red, c.primary.green, c.primary.blue)
        shader.setFloatUniform("uSecondary", c.secondary.red, c.secondary.green, c.secondary.blue)
        shader.setFloatUniform("uTertiary", c.tertiary.red, c.tertiary.green, c.tertiary.blue)
        shader.setFloatUniform("uHighlight", c.highlight.red, c.highlight.green, c.highlight.blue)

        drawRect(brush = brush)
    }
}

@Composable
private fun LiquidCanvasFallback(
    paletteProvider: () -> GradientPalette,
    timeProvider: () -> Float,
    spec: BackgroundMotionSpec,
    emphasizeProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val wavePath1 = remember { Path() }
    val wavePath2 = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize().graphicsLayer()) {
        val c = paletteProvider()
        val phase = timeProvider()
        val emp = emphasizeProvider().coerceIn(0f, 1f)
        val orbit = spec.orbitScale

        val w = size.width
        val h = size.height
        val maxDim = max(w, h)
        val p2 = phase * 1.45f
        val pulse = 1f + 0.14f * sin(p2)

        val baseOrb = if (c.isDark) 0.72f + 0.14f * emp else 0.68f + 0.14f * emp
        val orbAlpha = (baseOrb * spec.orbAlphaBoost).coerceIn(0f, 0.95f)
        val scrimAlpha = if (c.isDark) 0.22f - 0.08f * emp else 0.16f - 0.08f * emp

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

        val ribbonAlpha = (spec.causticStrength * (0.22f + 0.14f * emp)).coerceIn(0.05f, 0.45f)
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
