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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Smooth scalloped/wavy cookie circle (10 gentle lobes) for the mini-player album art.
 */
private class ScallopedCookieShape(
    private val lobes: Int = 10,
    private val amplitudeFraction: Float = 0.068f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = minOf(cx, cy)
        val baseR = outerR * (1f - amplitudeFraction)
        val amp = outerR * amplitudeFraction
        val steps = 120
        val phaseOffset = -PI / 2.0
        val path = Path()
        for (i in 0..steps) {
            val theta = (2.0 * PI * i / steps) + phaseOffset
            val r = (baseR + amp * cos(lobes * (theta - phaseOffset))).toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

private val MiniPlayerArtworkShape = ScallopedCookieShape(lobes = 10, amplitudeFraction = 0.068f)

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
    artworkAlpha: Float = 1f,
    onArtworkBoundsChanged: ((Rect) -> Unit)? = null,
    onExpandDragStart: (() -> Unit)? = null,
    onExpandDrag: ((pulledPx: Float) -> Unit)? = null,
    onExpandDragEnd: ((velocityY: Float) -> Unit)? = null,
    visualTranslationYProvider: (() -> Float)? = null,
    visualAlphaProvider: (() -> Float)? = null,
) {
    val currentExpandDragStart by rememberUpdatedState(onExpandDragStart)
    val currentExpandDrag by rememberUpdatedState(onExpandDrag)
    val currentExpandDragEnd by rememberUpdatedState(onExpandDragEnd)
    val tokens = LocalUsicTokens.current
    val isDarkSurface = !tokens.isLight
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val skipThresholdPx = remember(density) { with(density) { 64.dp.toPx() } }
    val expandThresholdPx = remember(density) { with(density) { 36.dp.toPx() } }
    val axisLockSlopPx = remember(density) { with(density) { 6.dp.toPx() } }
    val maxPullX = remember(density) { with(density) { 108.dp.toPx() } }
    val maxPullY = remember(density) { with(density) { 46.dp.toPx() } }

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var slideDirection by remember { mutableIntStateOf(1) } // 1 = next (left), -1 = prev (right)

    val animDragX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = if (isDragging) tween(0) else utSpring(0.76f, 460f),
        label = "mini_drag_x",
    )
    val animDragY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = if (isDragging) tween(0) else utSpring(0.78f, 440f),
        label = "mini_drag_y",
    )
    val smoothProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180, easing = UtEasing),
        label = "mini_progress",
    )

    val rawC1 = glowColors.getOrNull(0) ?: accent
    val rawC4 = glowColors.getOrNull(3) ?: glowColors.getOrNull(1) ?: tokens.accentSoft

    val progressBarColor by animateColorAsState(
        targetValue = boostVibrantGlowColor(rawC1, isDarkSurface = isDarkSurface, minSat = 0.72f, lightnessBoost = 0.08f),
        animationSpec = tween(550),
        label = "mini_bar_color",
    )
    val glassBaseTint by animateColorAsState(
        targetValue = rawC4,
        animationSpec = tween(550),
        label = "mini_glass_tint",
    )

    val pillShape = CircleShape
    val glassTint = if (tokens.isLight) {
        lerpColor(Color.White, glassBaseTint, 0.16f).copy(alpha = 0.34f)
    } else {
        lerpColor(Color(0xFF101014), glassBaseTint, 0.30f).copy(alpha = 0.34f)
    }
    val glassStyle = remember(tokens.isLight, glassTint) {
        HazeStyle(
            backgroundColor = Color.Transparent,
            tint = HazeTint(glassTint),
            blurRadius = 6.dp,
            noiseFactor = 0.03f,
            fallbackTint = HazeTint(
                if (tokens.isLight) glassTint.copy(alpha = 0.62f)
                else glassTint.copy(alpha = 0.56f),
            ),
        )
    }
    val hairlineBorder = if (tokens.isLight) {
        Color.Black.copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.16f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .pointerInput(track.id, skipThresholdPx, expandThresholdPx, axisLockSlopPx) {
                val velocityTracker = VelocityTracker()
                var rawX = 0f
                var rawY = 0f
                var lockAxis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                var hapticFired = false
                var expandStarted = false

                detectDragGestures(
                    onDragStart = {
                        isDragging = true
                        velocityTracker.resetTracking()
                        rawX = 0f
                        rawY = 0f
                        lockAxis = 0
                        hapticFired = false
                        expandStarted = false
                    },
                    onDragEnd = {
                        val velocity = velocityTracker.calculateVelocity()
                        isDragging = false
                        when (lockAxis) {
                            2 -> {
                                val end = currentExpandDragEnd
                                if (end != null) {
                                    end(velocity.y)
                                } else if (dragY < -expandThresholdPx || velocity.y < -520f) {
                                    onExpand()
                                }
                            }
                            1 -> {
                                if (dragX < -skipThresholdPx || velocity.x < -550f) {
                                    slideDirection = 1
                                    onNext()
                                } else if (dragX > skipThresholdPx || velocity.x > 550f) {
                                    slideDirection = -1
                                    onPrev()
                                }
                            }
                        }
                        dragX = 0f
                        dragY = 0f
                        lockAxis = 0
                        expandStarted = false
                    },
                    onDragCancel = {
                        if (lockAxis == 2) currentExpandDragEnd?.invoke(0f)
                        isDragging = false
                        dragX = 0f
                        dragY = 0f
                        lockAxis = 0
                        expandStarted = false
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        rawX += dragAmount.x
                        rawY += dragAmount.y
                        velocityTracker.addPosition(change.uptimeMillis, Offset(rawX, rawY))

                        if (lockAxis == 0 && (abs(rawX) > axisLockSlopPx || abs(rawY) > axisLockSlopPx)) {
                            lockAxis = if (abs(rawX) >= abs(rawY)) 1 else 2
                        }

                        when (lockAxis) {
                            1 -> {
                                val damped = if (abs(rawX) <= maxPullX) rawX
                                else {
                                    val sign = if (rawX >= 0f) 1f else -1f
                                    sign * (maxPullX + (abs(rawX) - maxPullX) * 0.22f)
                                }
                                dragX = damped
                                dragY = 0f
                                if (!hapticFired && abs(dragX) >= skipThresholdPx) {
                                    hapticFired = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (hapticFired && abs(dragX) < skipThresholdPx * 0.85f) {
                                    hapticFired = false
                                }
                            }
                            2 -> {
                                val upRaw = rawY.coerceAtMost(0f)
                                val dampedUp = if (abs(upRaw) <= maxPullY) upRaw
                                else -(maxPullY + (abs(upRaw) - maxPullY) * 0.20f)
                                val follow = currentExpandDrag
                                if (follow != null) {
                                    if (!expandStarted) {
                                        expandStarted = true
                                        currentExpandDragStart?.invoke()
                                    }
                                    follow(-upRaw)
                                    dragY = 0f
                                } else {
                                    dragY = dampedUp
                                }
                                dragX = 0f
                                if (!hapticFired && upRaw <= -expandThresholdPx) {
                                    hapticFired = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (hapticFired && upRaw > -expandThresholdPx * 0.82f) {
                                    hapticFired = false
                                }
                            }
                        }
                    },
                )
            }
            .clickable { onExpand() }
            .testTag("mini_player"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .tapScale(pressedScale = 0.978f)
                .graphicsLayer {
                    val morphTy = visualTranslationYProvider?.invoke() ?: 0f
                    translationY = morphTy + animDragY.coerceIn(-maxPullY, 0f)
                    val upFrac = (-animDragY / expandThresholdPx).coerceIn(0f, 1.3f)
                    val sideFrac = (abs(animDragX) / skipThresholdPx).coerceIn(0f, 1.2f)
                    val s = 1f + upFrac * 0.025f - sideFrac * 0.018f
                    scaleX = s
                    scaleY = s
                    rotationZ = (animDragX / skipThresholdPx).coerceIn(-1.4f, 1.4f) * 1.4f
                    alpha = visualAlphaProvider?.invoke() ?: 1f
                }
                .clip(pillShape)
                .hazeEffect(state = hazeState, style = glassStyle)
                .border(0.85.dp, hairlineBorder, pillShape),
        ) {
            // Swipe-right indicator (Previous track)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .graphicsLayer {
                        val p = (animDragX / skipThresholdPx).coerceIn(0f, 1f)
                        alpha = p
                        val s = 0.65f + p * 0.45f
                        scaleX = s
                        scaleY = s
                        translationX = -10.dp.toPx() * (1f - p)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = null,
                    tint = tokens.text,
                    modifier = Modifier.size(22.dp),
                )
            }

            // Swipe-left indicator (Next track)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp)
                    .graphicsLayer {
                        val p = (-animDragX / skipThresholdPx).coerceIn(0f, 1f)
                        alpha = p
                        val s = 0.65f + p * 0.45f
                        scaleX = s
                        scaleY = s
                        translationX = 10.dp.toPx() * (1f - p)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = null,
                    tint = tokens.text,
                    modifier = Modifier.size(22.dp),
                )
            }

            // Subtle swipe-up chevron shown only while pulling up
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = null,
                tint = tokens.text,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
                    .size(16.dp)
                    .graphicsLayer {
                        val p = (-animDragY / expandThresholdPx).coerceIn(0f, 1f)
                        alpha = p * 0.90f
                        translationY = (1f - p) * 6.dp.toPx() - p * 2.dp.toPx()
                    },
            )

            // Main content row: scalloped artwork + crisp title/artist + chunky pause/play
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 10.dp)
                    .graphicsLayer {
                        translationX = animDragX * 0.52f
                        alpha = (1f - abs(animDragX) / (skipThresholdPx * 2.4f)).coerceIn(0.42f, 1f)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedContent(
                    targetState = track,
                    contentKey = { it.id },
                    transitionSpec = {
                        val dir = slideDirection
                        (fadeIn(UtQuickTween) + slideInHorizontally { dir * (it / 3) }) togetherWith
                            (fadeOut(tween(150)) + slideOutHorizontally { -dir * (it / 3) })
                    },
                    modifier = Modifier.weight(1f),
                    label = "mini_track_switch",
                ) { current ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TrackArtwork(
                            track = current,
                            isPlaying = false,
                            showEqBadge = false,
                            iconSize = 20.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .onGloballyPositioned { coords ->
                                    if (onArtworkBoundsChanged != null) {
                                        val r = coords.boundsInRoot()
                                        if (!r.isEmpty && r.width > 1f) onArtworkBoundsChanged(r)
                                    }
                                }
                                .graphicsLayer { alpha = artworkAlpha }
                                .clip(MiniPlayerArtworkShape),
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = current.title,
                                color = tokens.text,
                                fontSize = 18.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = current.artist,
                                color = tokens.textMuted.copy(alpha = if (tokens.isLight) 0.78f else 0.80f),
                                fontSize = 14.5.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .tapScale(pressedScale = 0.84f)
                        .testTag("mini_player_toggle_play"),
                ) {
                    val cdText = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play)
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.72f, animationSpec = UtBounceSpring)) togetherWith
                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.72f))
                        },
                        label = "mini_play_morph",
                    ) { playing ->
                        if (playing) {
                            // Bold rounded capsule double-bar pause icon matching the reference
                            Canvas(
                                modifier = Modifier
                                    .size(width = 16.dp, height = 20.dp)
                                    .semantics { contentDescription = cdText },
                            ) {
                                val barW = 5.4.dp.toPx()
                                val barH = size.height
                                val r = CornerRadius(barW / 2f, barW / 2f)
                                drawRoundRect(
                                    color = tokens.text,
                                    topLeft = Offset.Zero,
                                    size = Size(barW, barH),
                                    cornerRadius = r,
                                )
                                drawRoundRect(
                                    color = tokens.text,
                                    topLeft = Offset(size.width - barW, 0f),
                                    size = Size(barW, barH),
                                    cornerRadius = r,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = cdText,
                                tint = tokens.text,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }
            }

            // Crisp flush bottom-edge progress bar clipped cleanly to the capsule curve
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp)
                    .graphicsLayer(),
            ) {
                val activeX = (size.width * smoothProgress).coerceIn(0f, size.width)
                if (activeX > 0.5f) {
                    drawRect(
                        color = progressBarColor,
                        topLeft = Offset.Zero,
                        size = Size(activeX, size.height),
                    )
                }
            }
        }
    }
}
