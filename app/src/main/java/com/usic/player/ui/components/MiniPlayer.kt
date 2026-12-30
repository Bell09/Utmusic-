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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
                                // Smooth rubber-band damping past threshold so horizontal skip feels elastic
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
                                    // The player itself follows the finger cleanly with no rubber band.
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
                .tapScale(pressedScale = 0.975f)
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
                .border(1.dp, glassBorder, pillShape),
        ) {
        // Layer 1: Focused luminous underglow cast upward by the active progress bar
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer()) {
            val w = size.width
            val h = size.height
            val activeX = (w * smoothProgress).coerceIn(0f, w)

            if (activeX > 1f) {
                // Smooth glow rising softly from the active bar span into the glass
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.76f to glowStart.copy(alpha = if (isDarkSurface) 0.14f else 0.10f),
                        0.93f to glowMid.copy(alpha = if (isDarkSurface) 0.30f else 0.22f),
                        1.0f to tipHighlight.copy(alpha = if (isDarkSurface) 0.46f else 0.32f),
                        startY = 0f,
                        endY = h,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(activeX, h),
                )

                // Soft radiant bloom hugging the crisp leading edge
                val bloomRadius = 38.dp.toPx()
                val bloomCenter = Offset(activeX, h)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to tipHighlight.copy(alpha = if (isDarkSurface) 0.58f else 0.38f),
                        0.30f to glowEnd.copy(alpha = if (isDarkSurface) 0.30f else 0.22f),
                        0.68f to glowMid.copy(alpha = if (isDarkSurface) 0.10f else 0.08f),
                        1.0f to Color.Transparent,
                        center = bloomCenter,
                        radius = bloomRadius,
                    ),
                    radius = bloomRadius,
                    center = bloomCenter,
                )
            }
        }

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
                tint = tipHighlight,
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
                tint = tipHighlight,
                modifier = Modifier.size(22.dp),
            )
        }

        // Swipe-up indicator pill + subtle chevron hint
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 5.dp)
                .graphicsLayer {
                    val p = (-animDragY / expandThresholdPx).coerceIn(0f, 1f)
                    scaleX = 1f + p * 0.55f
                    scaleY = 1f + p * 0.35f
                    alpha = (0.18f + p * 0.68f).coerceIn(0.18f, 0.86f)
                }
                .width(26.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tokens.text),
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = null,
            tint = tipHighlight,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 1.dp)
                .size(16.dp)
                .graphicsLayer {
                    val p = (-animDragY / expandThresholdPx).coerceIn(0f, 1f)
                    alpha = p * 0.90f
                    translationY = (1f - p) * 6.dp.toPx() - p * 2.dp.toPx()
                },
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 6.dp, bottom = 2.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TrackArtwork(
                        track = current,
                        isPlaying = isPlaying,
                        iconSize = 18.dp,
                        modifier = Modifier
                            .size(44.dp)
                            .onGloballyPositioned { coords ->
                                if (onArtworkBoundsChanged != null) {
                                    val r = coords.boundsInRoot()
                                    if (!r.isEmpty && r.width > 1f) onArtworkBoundsChanged(r)
                                }
                            }
                            .graphicsLayer { alpha = artworkAlpha }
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
                modifier = Modifier
                    .tapScale(pressedScale = 0.84f)
                    .testTag("mini_player_toggle_play"),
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

        // Layer 2: Crisp flush bottom-edge glowing progress bar (matches pill curve with clean straight end)
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(22.dp)
                .graphicsLayer(),
        ) {
            val w = size.width
            val h = size.height
            val activeX = (w * smoothProgress).coerceIn(0f, w)
            val barH = 4.dp.toPx()

            // Ultra-subtle full-width hairline so the unplayed bottom edge stays clean
            drawRect(
                color = if (tokens.isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.06f),
                topLeft = Offset(0f, h - 1.dp.toPx()),
                size = Size(w, 1.dp.toPx()),
            )

            if (activeX > 1f) {
                val barStart = lerpColor(glowStart, Color.White, if (isDarkSurface) 0.14f else 0.06f)
                val barMid = lerpColor(glowMid, Color.White, if (isDarkSurface) 0.24f else 0.10f)
                val barTip = lerpColor(glowEnd, Color.White, if (isDarkSurface) 0.56f else 0.28f)

                val barBrush = Brush.horizontalGradient(
                    0.0f to barStart,
                    0.58f to barMid,
                    1.0f to barTip,
                    startX = 0f,
                    endX = activeX,
                )

                // Soft multi-tier upward glow hugging the crisp bar without blurring its edges
                val glowTiers = listOf(
                    18.dp.toPx() to (if (isDarkSurface) 0.10f else 0.07f),
                    12.dp.toPx() to (if (isDarkSurface) 0.20f else 0.13f),
                    7.5.dp.toPx() to (if (isDarkSurface) 0.36f else 0.22f),
                )
                glowTiers.forEach { (tierH, tierAlpha) ->
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            1.0f to barTip.copy(alpha = tierAlpha),
                            startY = h - tierH,
                            endY = h,
                        ),
                        topLeft = Offset(0f, h - tierH),
                        size = Size(activeX, tierH),
                    )
                }

                // Luminous radial halo around the crisp leading edge
                val tipRadius = 18.dp.toPx()
                val tipCenter = Offset(activeX, h - barH * 0.5f)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color.White.copy(alpha = if (isDarkSurface) 0.60f else 0.36f),
                        0.32f to barTip.copy(alpha = if (isDarkSurface) 0.42f else 0.26f),
                        1.0f to Color.Transparent,
                        center = tipCenter,
                        radius = tipRadius,
                    ),
                    radius = tipRadius,
                    center = tipCenter,
                )

                // Crisp solid gradient fill flush along the bottom edge with a clean vertical cut-off
                drawRect(
                    brush = barBrush,
                    topLeft = Offset(0f, h - barH),
                    size = Size(activeX, barH),
                )

                // Delicate bright inner highlight along the top edge of the bar so it feels backlit
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.White.copy(alpha = if (isDarkSurface) 0.18f else 0.14f),
                        0.75f to Color.White.copy(alpha = if (isDarkSurface) 0.42f else 0.28f),
                        1.0f to Color.White.copy(alpha = if (isDarkSurface) 0.80f else 0.52f),
                        startX = 0f,
                        endX = activeX,
                    ),
                    topLeft = Offset(0f, h - barH),
                    size = Size(activeX, 1.dp.toPx()),
                )
            }
        }
        }
    }
}
