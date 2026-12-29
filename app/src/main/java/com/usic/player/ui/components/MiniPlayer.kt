package com.usic.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.MiniPlayerShape
import com.usic.player.model.Track
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.boostVibrantGlowColor
import com.usic.player.ui.theme.lerpColor
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MiniPlayer(
    track: Track,
    isPlaying: Boolean,
    progressFraction: Float,
    shape: MiniPlayerShape,
    accent: Color,
    hazeState: HazeState,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    modifier: Modifier = Modifier,
    glowColors: List<Color> = emptyList(),
) {
    val tokens = LocalUsicTokens.current
    val isDarkSurface = !tokens.isLight
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val animDragX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = if (isDragging) tween(0) else utSpring(0.8f, 420f),
        label = "mini_drag_x",
    )
    val animDragY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = if (isDragging) tween(0) else utSpring(0.8f, 420f),
        label = "mini_drag_y",
    )
    val smoothProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180, easing = UtEasing),
        label = "mini_progress",
    )

    val rawC1 = glowColors.getOrNull(0) ?: accent
    val rawC2 = glowColors.getOrNull(1) ?: tokens.accentSoft
    val rawC3 = glowColors.getOrNull(2) ?: lerpColor(rawC1, rawC2, 0.5f)
    val rawC4 = glowColors.getOrNull(3) ?: rawC2

    val glowStart by animateColorAsState(
        targetValue = boostVibrantGlowColor(rawC1, isDarkSurface = isDarkSurface, minSat = 0.78f, lightnessBoost = 0.04f),
        animationSpec = tween(550),
        label = "mini_glow_start",
    )
    val glowMid by animateColorAsState(
        targetValue = boostVibrantGlowColor(rawC2, isDarkSurface = isDarkSurface, minSat = 0.84f, lightnessBoost = 0.08f),
        animationSpec = tween(550),
        label = "mini_glow_mid",
    )
    val glowEnd by animateColorAsState(
        targetValue = boostVibrantGlowColor(rawC3, isDarkSurface = isDarkSurface, minSat = 0.82f, lightnessBoost = 0.14f),
        animationSpec = tween(550),
        label = "mini_glow_end",
    )
    val glassBaseTint by animateColorAsState(
        targetValue = rawC4,
        animationSpec = tween(550),
        label = "mini_glass_tint",
    )

    val tipHighlight = remember(glowEnd, isDarkSurface) {
        if (isDarkSurface) lerpColor(glowEnd, Color(0xFFFFFCEB), 0.72f)
        else lerpColor(glowEnd, Color.White, 0.45f)
    }

    val pillShape = RoundedCornerShape(24.dp)
    val artShape = if (shape == MiniPlayerShape.CIRCULAR) CircleShape else RoundedCornerShape(12.dp)
    val glassTint = if (tokens.isLight) {
        lerpColor(Color.White, glassBaseTint, 0.18f).copy(alpha = 0.34f)
    } else {
        lerpColor(Color(0xFF101014), glassBaseTint, 0.36f).copy(alpha = 0.34f)
    }
    val glassStyle = remember(tokens.isLight, glassTint) {
        HazeStyle(
            backgroundColor = Color.Transparent,
            tint = HazeTint(glassTint),
            blurRadius = 5.dp,
            noiseFactor = 0.04f,
            fallbackTint = HazeTint(
                if (tokens.isLight) glassTint.copy(alpha = 0.62f)
                else glassTint.copy(alpha = 0.56f),
            ),
        )
    }
    val glassBorder = remember(tokens.isLight, glowMid) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (tokens.isLight) 0.55f else 0.16f),
                lerpColor(Color.White, glowMid, 0.35f).copy(alpha = if (tokens.isLight) 0.28f else 0.10f),
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .offset { IntOffset(0, animDragY.coerceIn(-48f, 0f).roundToInt()) }
            .clip(pillShape)
            .hazeEffect(state = hazeState, style = glassStyle)
            .border(1.dp, glassBorder, pillShape)
            .pointerInput(track.id) {
                detectDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        if (dragY < -42f) {
                            onExpand()
                        } else if (dragX < -90f) {
                            onNext()
                        } else if (dragX > 90f) {
                            onPrev()
                        }
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragCancel = {
                        isDragging = false
                        dragX = 0f
                        dragY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (abs(dragX + dragAmount.x) >= abs(dragY + dragAmount.y)) {
                            dragX += dragAmount.x * 0.7f
                        } else {
                            dragY = (dragY + dragAmount.y * 0.7f).coerceAtMost(0f)
                        }
                    },
                )
            }
            .clickable { onExpand() }
            .testTag("mini_player"),
    ) {
        // Layer 1: Strong upward ambient underglow cast by the progress bar behind the controls
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer()) {
            val w = size.width
            val h = size.height
            val activeX = (w * smoothProgress).coerceIn(0f, w)
            val featherPx = 44.dp.toPx()
            val glowEndX = (activeX + featherPx).coerceAtMost(w)

            if (activeX > 1f) {
                val midStop = ((activeX * 0.55f) / glowEndX.coerceAtLeast(1f)).coerceIn(0.05f, 0.75f)
                val coreStop = (activeX / glowEndX.coerceAtLeast(1f)).coerceIn(midStop + 0.02f, 0.98f)

                // Soft upward wash rising along the active bar span
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.40f to Color.Transparent,
                        0.72f to glowStart.copy(alpha = if (isDarkSurface) 0.16f else 0.12f),
                        0.92f to glowMid.copy(alpha = if (isDarkSurface) 0.34f else 0.24f),
                        1.0f to tipHighlight.copy(alpha = if (isDarkSurface) 0.42f else 0.28f),
                        startY = 0f,
                        endY = h,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(activeX, h),
                )

                // Intense horizontal + upward dynamic gradient sheet across the bottom zone
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.0f to glowStart.copy(alpha = if (isDarkSurface) 0.30f else 0.22f),
                        midStop to glowMid.copy(alpha = if (isDarkSurface) 0.38f else 0.28f),
                        coreStop to tipHighlight.copy(alpha = if (isDarkSurface) 0.48f else 0.34f),
                        1.0f to Color.Transparent,
                        startX = 0f,
                        endX = glowEndX,
                    ),
                    topLeft = Offset(0f, h * 0.70f),
                    size = Size(glowEndX, h * 0.30f),
                )

                // Leading-edge radial bloom radiating softly upward into the glass
                val bloomRadius = 52.dp.toPx()
                val bloomCenter = Offset(activeX, h)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to tipHighlight.copy(alpha = if (isDarkSurface) 0.56f else 0.36f),
                        0.32f to glowEnd.copy(alpha = if (isDarkSurface) 0.34f else 0.24f),
                        0.68f to glowMid.copy(alpha = if (isDarkSurface) 0.14f else 0.10f),
                        1.0f to Color.Transparent,
                        center = bloomCenter,
                        radius = bloomRadius,
                    ),
                    radius = bloomRadius,
                    center = bloomCenter,
                )

                // Secondary soft color pool near the left artwork bottom edge
                val leftBloomRadius = 46.dp.toPx()
                val leftCenter = Offset((activeX * 0.25f).coerceAtMost(72.dp.toPx()), h)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to glowStart.copy(alpha = if (isDarkSurface) 0.34f else 0.22f),
                        0.6f to glowStart.copy(alpha = if (isDarkSurface) 0.12f else 0.08f),
                        1.0f to Color.Transparent,
                        center = leftCenter,
                        radius = leftBloomRadius,
                    ),
                    radius = leftBloomRadius,
                    center = leftCenter,
                )
            }
        }

        // Subtle drag handle
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 5.dp)
                .width(26.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.text.copy(alpha = 0.14f)),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 6.dp, bottom = 2.dp)
                .graphicsLayer {
                    translationX = animDragX * 0.45f
                    alpha = (1f - abs(animDragX) / 360f).coerceIn(0.45f, 1f)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedContent(
                targetState = track,
                contentKey = { it.id },
                transitionSpec = {
                    (fadeIn(UtQuickTween) + slideInHorizontally { it / 4 }) togetherWith
                        (fadeOut(tween(150)) + slideOutHorizontally { -it / 4 })
                },
                modifier = Modifier.weight(1f),
                label = "mini_track_switch",
            ) { current ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TrackArtwork(
                        track = current,
                        isPlaying = isPlaying,
                        iconSize = 18.dp,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(artShape),
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = current.title,
                            color = tokens.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = current.artist,
                            color = tokens.textMuted,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.testTag("mini_player_toggle_play"),
            ) {
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.7f, animationSpec = UtBounceSpring)) togetherWith
                            (fadeOut(tween(120)) + scaleOut(targetScale = 0.7f))
                    },
                    label = "mini_play_morph",
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (playing) R.string.cd_pause else R.string.cd_play),
                        tint = tokens.text,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }

        // Layer 2: Flush bottom glowing vibrant gradient progress bar with feathered leading edge
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(14.dp)
                .graphicsLayer(),
        ) {
            val w = size.width
            val h = size.height
            val activeX = (w * smoothProgress).coerceIn(0f, w)
            val trackH = 2.6.dp.toPx()
            val barH = 3.2.dp.toPx()
            val featherPx = 32.dp.toPx()
            val drawEndX = (activeX + featherPx).coerceAtMost(w)

            // Faint full-width unplayed base track flush along bottom edge
            drawRect(
                color = if (tokens.isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.16f),
                topLeft = Offset(0f, h - trackH),
                size = Size(w, trackH),
            )

            if (activeX > 1f) {
                val midStop = ((activeX * 0.55f) / drawEndX.coerceAtLeast(1f)).coerceIn(0.05f, 0.72f)
                val endColorStop = ((activeX * 0.90f) / drawEndX.coerceAtLeast(1f)).coerceIn(midStop + 0.02f, 0.88f)
                val hotTipStop = (activeX / drawEndX.coerceAtLeast(1f)).coerceIn(endColorStop, 0.97f)

                val barBrush = Brush.horizontalGradient(
                    0.0f to glowStart,
                    midStop to glowMid,
                    endColorStop to glowEnd,
                    hotTipStop to tipHighlight,
                    1.0f to Color.Transparent,
                    startX = 0f,
                    endX = drawEndX,
                )

                // Soft feathered multi-tier glow hugging the bottom bar (no hard top seam)
                val tiers = listOf(
                    11.dp.toPx() to (if (isDarkSurface) 0.10f else 0.07f),
                    7.5.dp.toPx() to (if (isDarkSurface) 0.22f else 0.15f),
                    5.2.dp.toPx() to (if (isDarkSurface) 0.42f else 0.28f),
                )
                tiers.forEach { (tierH, tierAlpha) ->
                    drawRect(
                        brush = barBrush,
                        topLeft = Offset(0f, h - tierH),
                        size = Size(drawEndX, tierH),
                        alpha = tierAlpha,
                    )
                }

                // Crisp luminous vibrant gradient line fading smoothly past the leading edge
                drawRect(
                    brush = barBrush,
                    topLeft = Offset(0f, h - barH),
                    size = Size(drawEndX, barH),
                )
            }
        }
    }
}
