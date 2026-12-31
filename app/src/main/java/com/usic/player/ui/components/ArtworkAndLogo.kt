package com.usic.player.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.usic.player.model.Track
import com.usic.player.ui.theme.parseHexColor

/** Exact 3×4 grid mark ported from DialLogo.tsx */
@Composable
fun DialLogo(
    modifier: Modifier = Modifier,
    withBadge: Boolean = false,
    color: Color = Color.White,
) {
    val mark: @Composable (Modifier) -> Unit = { m ->
        Canvas(modifier = m) {
            val scaleX = size.width / 152f
            val scaleY = size.height / 206f
            val s = minOf(scaleX, scaleY)
            val ox = (size.width - 152f * s) / 2f
            val oy = (size.height - 206f * s) / 2f
            val cell = 44f * s
            val rad = CornerRadius(3.6f * s, 3.6f * s)
            val solidColor = if (withBadge) Color.White else color
            val dimColor = solidColor.copy(alpha = 0.24f)

            val pattern = listOf(
                listOf(false, true, true),
                listOf(false, true, false),
                listOf(true, true, false),
                listOf(true, true, false),
            )
            pattern.forEachIndexed { r, row ->
                row.forEachIndexed { c, active ->
                    val x = ox + c * 54f * s
                    val y = oy + r * 54f * s
                    drawRoundRect(
                        color = if (active) solidColor else dimColor,
                        topLeft = Offset(x, y),
                        size = Size(cell, cell),
                        cornerRadius = rad,
                    )
                }
            }
        }
    }

    if (!withBadge) {
        mark(modifier)
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFFA5A72), Color(0xFFF9253D)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            mark(Modifier.fillMaxSize(0.56f))
        }
    }
}

@Composable
fun ArtworkCard(
    artworkUrl: String?,
    accentHex: String,
    accentSecondaryHex: String,
    title: String,
    modifier: Modifier = Modifier,
    isPodcast: Boolean = false,
    isPlaying: Boolean = false,
    showEqBadge: Boolean = false,
    iconSize: Dp = 22.dp,
) {
    val c1 = remember(accentHex) { parseHexColor(accentHex) }
    val c2 = remember(accentSecondaryHex) { parseHexColor(accentSecondaryHex, Color(0xFF312E81)) }
    val gradient = remember(c1, c2) {
        Brush.linearGradient(colors = listOf(c1, c2))
    }

    Box(
        modifier = modifier.background(gradient),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = when {
                isPodcast -> Icons.Rounded.Mic
                iconSize >= 36.dp -> Icons.Rounded.Album
                else -> Icons.Rounded.MusicNote
            },
            contentDescription = if (artworkUrl.isNullOrBlank()) title else null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(iconSize),
        )

        if (!artworkUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val request = remember(context, artworkUrl) {
                ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .crossfade(180)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isPlaying && showEqBadge) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f)),
            )
            PlayingEqBars(
                isPlaying = true,
                alignment = EqBarsAlignment.BOTTOM,
                barWidth = 3.dp,
                barGap = 3.5.dp,
                maxHeight = 16.dp,
                minHeightFraction = 0.26f,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp),
            )
        }
    }
}

/**
 * Renders a crisp edge-to-edge 2x2 album artwork collage when a playlist has 2+ covers,
 * matching the reference playlist grid look. Falls back cleanly to a single ArtworkCard.
 */
@Composable
fun PlaylistMosaicArtwork(
    artworkUrls: List<String>,
    fallbackArtworkUrl: String?,
    accentHex: String,
    accentSecondaryHex: String,
    title: String,
    iconSize: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    val covers = remember(artworkUrls) {
        artworkUrls.filter { it.isNotBlank() }.distinct().take(4)
    }
    if (covers.size < 2) {
        ArtworkCard(
            artworkUrl = fallbackArtworkUrl ?: covers.firstOrNull(),
            accentHex = accentHex,
            accentSecondaryHex = accentSecondaryHex,
            title = title,
            iconSize = iconSize,
            modifier = modifier,
        )
        return
    }

    val context = LocalContext.current
    val tileUrls = remember(covers) {
        List(4) { idx -> covers[idx % covers.size] }
    }
    val c1 = remember(accentHex) { parseHexColor(accentHex) }
    val c2 = remember(accentSecondaryHex) { parseHexColor(accentSecondaryHex, Color(0xFF312E81)) }
    val bg = remember(c1, c2) { Brush.linearGradient(colors = listOf(c1, c2)) }

    Column(modifier = modifier.background(bg)) {
        Row(modifier = Modifier.weight(1f)) {
            for (i in 0..1) {
                val url = tileUrls[i]
                val request = remember(context, url) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(180)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = if (i == 0) title else null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
        Row(modifier = Modifier.weight(1f)) {
            for (i in 2..3) {
                val url = tileUrls[i]
                val request = remember(context, url) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(180)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
fun TrackArtwork(
    track: Track,
    isPlaying: Boolean = false,
    showEqBadge: Boolean = false,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    ArtworkCard(
        artworkUrl = track.artworkUrl,
        accentHex = track.accent,
        accentSecondaryHex = track.accentSecondary,
        title = track.title,
        isPodcast = track.isPodcastEpisode,
        isPlaying = isPlaying,
        showEqBadge = showEqBadge,
        iconSize = iconSize,
        modifier = modifier,
    )
}

enum class EqBarsAlignment { CENTER, BOTTOM }

/**
 * Clean 3-bar white rounded-pill audio visualizer with no background box.
 * - CENTER: symmetric vertical bars expanding up & down from the midline (Speed dial style).
 * - BOTTOM: baseline-aligned bars rising upward (Quick picks / shelves / Discover / Video style).
 */
@Composable
fun PlayingEqBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    alignment: EqBarsAlignment = EqBarsAlignment.BOTTOM,
    color: Color = Color.White,
    glowColor: Color = color,
    barWidth: Dp = 3.dp,
    barGap: Dp = 4.dp,
    maxHeight: Dp = 18.dp,
    minHeightFraction: Float = 0.28f,
) {
    val totalWidth = barWidth * 3 + barGap * 2
    val glowPaintWide = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { style = AndroidPaint.Style.FILL }
    }
    val glowPaintCore = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { style = AndroidPaint.Style.FILL }
    }
    val cachedBlurState = remember { FloatArray(1) { -1f } }

    val f1: Float
    val f2: Float
    val f3: Float
    if (isPlaying) {
        val inf = rememberInfiniteTransition(label = "playing_eq_bars")
        val b1 by inf.animateFloat(
            initialValue = minHeightFraction,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 460, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_b1",
        )
        val b2 by inf.animateFloat(
            initialValue = 1.0f,
            targetValue = minHeightFraction,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 370, delayMillis = 120, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_b2",
        )
        val b3 by inf.animateFloat(
            initialValue = minHeightFraction + 0.08f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 520, delayMillis = 220, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_b3",
        )
        f1 = b1
        f2 = b2
        f3 = b3
    } else {
        f1 = minHeightFraction
        f2 = (minHeightFraction + 0.12f).coerceAtMost(0.46f)
        f3 = minHeightFraction
    }

    Canvas(modifier = modifier.width(totalWidth).height(maxHeight)) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val bw = barWidth.toPx()
        val gap = barGap.toPx()
        val r = bw / 2f
        val rad = CornerRadius(r, r)
        val minH = bw.coerceAtMost(size.height)
        val heights = listOf(f1, f2, f3)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (cachedBlurState[0] != bw) {
                cachedBlurState[0] = bw
                glowPaintWide.maskFilter = BlurMaskFilter((bw * 2.4f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                glowPaintCore.maskFilter = BlurMaskFilter((bw * 0.95f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
            }
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                heights.forEachIndexed { idx, frac ->
                    val h = (size.height * frac).coerceIn(minH, size.height)
                    val x = idx * (bw + gap)
                    val y = when (alignment) {
                        EqBarsAlignment.CENTER -> (size.height - h) / 2f
                        EqBarsAlignment.BOTTOM -> size.height - h
                    }
                    val energy = if (isPlaying) 0.58f + 0.42f * frac else 0.40f
                    glowPaintWide.color = glowColor.copy(alpha = 0.55f * energy).toArgb()
                    native.drawRoundRect(x, y, x + bw, y + h, r, r, glowPaintWide)
                    glowPaintCore.color = glowColor.copy(alpha = 0.85f * energy).toArgb()
                    native.drawRoundRect(x, y, x + bw, y + h, r, r, glowPaintCore)
                }
            }
        } else {
            val spreadLayers = listOf(
                bw * 1.10f to if (isPlaying) 0.10f else 0.06f,
                bw * 0.65f to if (isPlaying) 0.20f else 0.12f,
                bw * 0.30f to if (isPlaying) 0.36f else 0.22f,
            )
            heights.forEachIndexed { idx, frac ->
                val h = (size.height * frac).coerceIn(minH, size.height)
                val x = idx * (bw + gap)
                val y = when (alignment) {
                    EqBarsAlignment.CENTER -> (size.height - h) / 2f
                    EqBarsAlignment.BOTTOM -> size.height - h
                }
                spreadLayers.forEach { (pad, alpha) ->
                    val pr = (bw + pad * 2f) / 2f
                    drawRoundRect(
                        color = glowColor.copy(alpha = alpha),
                        topLeft = Offset(x - pad, y - pad),
                        size = Size(bw + pad * 2f, h + pad * 2f),
                        cornerRadius = CornerRadius(pr, pr),
                    )
                }
            }
        }

        // Crisp core white pill bars
        heights.forEachIndexed { idx, frac ->
            val h = (size.height * frac).coerceIn(minH, size.height)
            val x = idx * (bw + gap)
            val y = when (alignment) {
                EqBarsAlignment.CENTER -> (size.height - h) / 2f
                EqBarsAlignment.BOTTOM -> size.height - h
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(bw, h),
                cornerRadius = rad,
            )
        }
    }
}

