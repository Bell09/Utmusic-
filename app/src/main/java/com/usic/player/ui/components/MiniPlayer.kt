package com.usic.player.ui.components

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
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
) {
    val tokens = LocalUsicTokens.current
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

    val pillShape = RoundedCornerShape(22.dp)
    val artShape = if (shape == MiniPlayerShape.CIRCULAR) CircleShape else RoundedCornerShape(12.dp)
    val glassTint = if (tokens.isLight) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.20f)
    val glassStyle = remember(tokens.isLight) {
        HazeStyle(
            backgroundColor = Color.Transparent,
            tint = HazeTint(glassTint),
            blurRadius = 5.dp,
            noiseFactor = 0.04f,
            fallbackTint = HazeTint(if (tokens.isLight) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.42f)),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .offset { IntOffset(0, animDragY.coerceIn(-48f, 0f).roundToInt()) }
            .clip(pillShape)
            .hazeEffect(state = hazeState, style = glassStyle)
            .border(1.dp, tokens.glassPillBorder, pillShape)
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
        // Subtle drag handle
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 5.dp)
                .width(28.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.text.copy(alpha = 0.22f)),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 6.dp, top = 2.dp)
                .graphicsLayer {
                    translationX = animDragX * 0.45f
                    alpha = (1f - abs(animDragX) / 360f).coerceIn(0.45f, 1f)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedContent(
                targetState = track,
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
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = current.artist,
                            color = tokens.textMuted,
                            fontSize = 12.sp,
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
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }

        // Bottom inner progress line
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 3.dp)
                .height(2.dp),
        ) {
            val trackBg = if (tokens.isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.16f)
            val fill = if (tokens.isLight) accent else Color.White.copy(alpha = 0.72f)
            drawRoundRect(color = trackBg, size = size, cornerRadius = CornerRadius(2f, 2f))
            drawRoundRect(
                color = fill,
                size = Size(size.width * smoothProgress, size.height),
                cornerRadius = CornerRadius(2f, 2f),
            )
        }
    }
}
