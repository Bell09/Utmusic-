package com.usic.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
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
        val fallback: @Composable () -> Unit = {
            Box(
                modifier = Modifier.fillMaxSize().background(gradient),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        isPodcast -> Icons.Rounded.Mic
                        iconSize >= 36.dp -> Icons.Rounded.Album
                        else -> Icons.Rounded.MusicNote
                    },
                    contentDescription = title,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(iconSize),
                )
            }
        }

        if (!artworkUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = artworkUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { fallback() },
                error = { fallback() },
            )
        } else {
            fallback()
        }

        if (isPlaying && showEqBadge) {
            EqPulseBadge(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp),
            )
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

@Composable
private fun EqPulseBadge(modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "eq_badge")
    val b1 by inf.animateFloat(0.32f, 1f, infiniteRepeatable(tween(425, easing = LinearEasing), RepeatMode.Reverse), label = "b1")
    val b2 by inf.animateFloat(0.32f, 1f, infiniteRepeatable(tween(325, delayMillis = 80, easing = LinearEasing), RepeatMode.Reverse), label = "b2")
    val b3 by inf.animateFloat(0.32f, 1f, infiniteRepeatable(tween(475, delayMillis = 160, easing = LinearEasing), RepeatMode.Reverse), label = "b3")

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .height(10.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(b1, b2, b3).forEach { scale ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleY = scale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White),
            )
        }
    }
}
