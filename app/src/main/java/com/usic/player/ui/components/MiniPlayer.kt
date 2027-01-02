package com.usic.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.MiniPlayerShape
import com.usic.player.model.Track
import com.usic.player.ui.theme.LocalAlloFontFamily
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
    onStop: (() -> Unit)? = null,
) {
    val currentExpandDragStart by rememberUpdatedState(onExpandDragStart)
    val currentExpandDrag by rememberUpdatedState(onExpandDrag)
    val currentExpandDragEnd by rememberUpdatedState(onExpandDragEnd)
    val currentOnStop by rememberUpdatedState(onStop)
    val tokens = LocalUsicTokens.current
    val isDarkSurface = !tokens.isLight
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val skipThresholdPx = remember(density) { with(density) { 64.dp.toPx() } }
    val expandThresholdPx = remember(density) { with(density) { 36.dp.toPx() } }
    val dismissThresholdPx = remember(density) { with(density) { 38.dp.toPx() } }
    val axisLockSlopPx = remember(density) { with(density) { 6.dp.toPx() } }
    val maxPullX = remember(density) { with(density) { 108.dp.toPx() } }
    val maxPullY = remember(density) { with(density) { 46.dp.toPx() } }
    val maxDismissY = remember(density) { with(density) { 68.dp.toPx() } }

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
    val dynamicPrimary by animateColorAsState(
        targetValue = rawC1,
        animationSpec = tween(420, easing = UtEasing),
        label = "mini_dynamic_primary",
    )
    val dynamicSecondary by animateColorAsState(
        targetValue = rawC2,
        animationSpec = tween(420, easing = UtEasing),
        label = "mini_dynamic_secondary",
    )
    val dynamicTextBrush = remember(dynamicPrimary, dynamicSecondary, isDarkSurface, tokens.text) {
        if (isDarkSurface) {
            Brush.linearGradient(
                colors = listOf(
                    lerpColor(Color.White, dynamicPrimary, 0.34f),
                    lerpColor(Color(0xFFF6F2F4), dynamicSecondary, 0.30f),
                    lerpColor(Color.White, dynamicPrimary, 0.22f),
                ),
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    lerpColor(tokens.text, dynamicPrimary, 0.34f),
                    lerpColor(tokens.text, dynamicSecondary, 0.28f),
                ),
            )
        }
    }
    val dynamicMutedTextBrush = remember(dynamicPrimary, dynamicSecondary, isDarkSurface, tokens.textMuted) {
        if (isDarkSurface) {
            Brush.linearGradient(
                colors = listOf(
                    lerpColor(Color.White, dynamicPrimary, 0.38f).copy(alpha = 0.78f),
                    lerpColor(Color(0xFFECE6EB), dynamicSecondary, 0.34f).copy(alpha = 0.72f),
                ),
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    lerpColor(tokens.textMuted, dynamicPrimary, 0.34f).copy(alpha = 0.84f),
                    lerpColor(tokens.textMuted, dynamicSecondary, 0.28f).copy(alpha = 0.78f),
                ),
            )
        }
    }

    val tipHighlight = remember(glowEnd, isDarkSurface) {
        if (isDarkSurface) lerpColor(glowEnd, Color(0xFFFFFCEB), 0.72f)
        else lerpColor(glowEnd, Color.White, 0.45f)
    }

    val pillCornerDp by animateDpAsState(
        targetValue = if (shape == MiniPlayerShape.CIRCULAR) 30.dp else 14.dp,
        animationSpec = utSpring(0.76f, 380f),
        label = "mini_pill_corner",
    )
    val artCornerDp by animateDpAsState(
        targetValue = if (shape == MiniPlayerShape.CIRCULAR) 21.dp else 9.dp,
        animationSpec = utSpring(0.76f, 380f),
        label = "mini_art_corner",
    )
    val pillShape = RoundedCornerShape(pillCornerDp)
    val artShape = RoundedCornerShape(artCornerDp)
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

    val stopActionLabel = stringResource(R.string.cd_stop_playback)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(60.dp)
            .semantics {
                if (currentOnStop != null) {
                    customActions = listOf(
                        CustomAccessibilityAction(stopActionLabel) {
                            currentOnStop?.invoke()
                            true
                        },
                    )
                }
            }
            .pointerInput(track.id, skipThresholdPx, expandThresholdPx, dismissThresholdPx, axisLockSlopPx) {
                val velocityTracker = VelocityTracker()
                var rawX = 0f
                var rawY = 0f
                var lockAxis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                var verticalDirection = 0 // 0 = unset, -1 = up (expand), 1 = down (stop/dismiss)
                var hapticFired = false
                var expandStarted = false

                detectDragGestures(
                    onDragStart = {
                        isDragging = true
                        velocityTracker.resetTracking()
                        rawX = 0f
                        rawY = 0f
                        lockAxis = 0
                        verticalDirection = 0
                        hapticFired = false
                        expandStarted = false
                    },
                    onDragEnd = {
                        val velocity = velocityTracker.calculateVelocity()
                        isDragging = false
                        when (lockAxis) {
                            2 -> {
                                if (verticalDirection == 1) {
                                    val stopCb = currentOnStop
                                    if (stopCb != null && (dragY >= dismissThresholdPx || velocity.y > 460f)) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        stopCb()
                                    }
                                } else if (verticalDirection == -1 || expandStarted) {
                                    val end = currentExpandDragEnd
                                    if (end != null) {
                                        end(velocity.y)
                                    } else if (dragY < -expandThresholdPx || velocity.y < -520f) {
                                        onExpand()
                                    }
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
                        verticalDirection = 0
                        expandStarted = false
                    },
                    onDragCancel = {
                        if (lockAxis == 2 && (verticalDirection == -1 || expandStarted)) {
                            currentExpandDragEnd?.invoke(0f)
                        }
                        isDragging = false
                        dragX = 0f
                        dragY = 0f
                        lockAxis = 0
                        verticalDirection = 0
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
                                if (verticalDirection == 0) {
                                    verticalDirection = when {
                                        rawY > 0f && currentOnStop != null -> 1
                                        rawY < 0f -> -1
                                        else -> 0
                                    }
                                }
                                if (verticalDirection == 1) {
                                    val downRaw = rawY.coerceAtLeast(0f)
                                    val dampedDown = if (downRaw <= dismissThresholdPx) downRaw
                                    else dismissThresholdPx + (downRaw - dismissThresholdPx) * 0.28f
                                    dragY = dampedDown.coerceAtMost(maxDismissY)
                                    dragX = 0f
                                    if (!hapticFired && downRaw >= dismissThresholdPx) {
                                        hapticFired = true
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (hapticFired && downRaw < dismissThresholdPx * 0.82f) {
                                        hapticFired = false
                                    }
                                } else if (verticalDirection == -1) {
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
                    translationY = morphTy + animDragY.coerceIn(-maxPullY, maxDismissY)
                    val upFrac = (-animDragY / expandThresholdPx).coerceIn(0f, 1.3f)
                    val downFrac = (animDragY / dismissThresholdPx).coerceIn(0f, 1.4f)
                    val sideFrac = (abs(animDragX) / skipThresholdPx).coerceIn(0f, 1.2f)
                    val s = 1f + upFrac * 0.025f - downFrac * 0.045f - sideFrac * 0.018f
                    scaleX = s
                    scaleY = s
                    rotationZ = (animDragX / skipThresholdPx).coerceIn(-1.4f, 1.4f) * 1.4f
                    val baseAlpha = visualAlphaProvider?.invoke() ?: 1f
                    alpha = baseAlpha * (1f - downFrac * 0.36f).coerceIn(0.42f, 1f)
                }
                .clip(pillShape)
                .hazeEffect(state = hazeState, style = glassStyle)
                .border(0.85.dp, hairlineBorder, pillShape),
        ) {
            // Layer 1: Focused luminous underglow cast upward by the active progress bar
            Canvas(modifier = Modifier.fillMaxSize().graphicsLayer()) {
                val w = size.width
                val h = size.height
                val activeX = (w * smoothProgress).coerceIn(0f, w)

                if (activeX > 1f) {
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

            // Subtle swipe-down indicator shown only while pulling down to stop
            if (currentOnStop != null) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = tokens.text,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 2.dp)
                        .size(16.dp)
                        .graphicsLayer {
                            val p = (animDragY / dismissThresholdPx).coerceIn(0f, 1f)
                            alpha = p * 0.92f
                            translationY = -(1f - p) * 4.dp.toPx() + p * 2.dp.toPx()
                        },
                )
            }

            // Main content row: scalloped artwork + crisp title/artist + chunky pause/play
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 9.dp, end = 6.dp)
                    .graphicsLayer {
                        translationX = animDragX * 0.52f
                        val downFade = (animDragY / (dismissThresholdPx * 1.6f)).coerceIn(0f, 0.45f)
                        alpha = (1f - abs(animDragX) / (skipThresholdPx * 2.4f)).coerceIn(0.42f, 1f) * (1f - downFade)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                            isPlaying = false,
                            showEqBadge = false,
                            iconSize = 18.dp,
                            modifier = Modifier
                                .size(42.dp)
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
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = current.title,
                                style = TextStyle(
                                    brush = dynamicTextBrush,
                                    fontFamily = LocalAlloFontFamily.current,
                                    fontSize = 15.5.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = current.artist,
                                style = TextStyle(
                                    brush = dynamicMutedTextBrush,
                                    fontFamily = LocalAlloFontFamily.current,
                                    fontSize = 12.5.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                val miniWavePalette = remember(glowStart, glowMid, glowEnd, isDarkSurface) {
                    resolveExpressiveWaveBarColors(
                        primaryColor = glowStart,
                        secondaryColor = glowMid,
                        highlightColor = glowEnd,
                        isDarkSurface = isDarkSurface,
                    )
                }
                val miniBarStart = miniWavePalette.start
                val miniBarMid = miniWavePalette.mid
                val miniBarTip = miniWavePalette.tip
                val miniPlayBrush = remember(miniBarStart, miniBarMid, miniBarTip) {
                    Brush.linearGradient(listOf(miniBarStart, miniBarMid, miniBarTip))
                }
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .tapScale(pressedScale = 0.84f)
                        .drawBehind {
                            val r = 20.dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0f to miniBarTip.copy(alpha = if (isDarkSurface) 0.24f else 0.14f),
                                    0.48f to miniBarMid.copy(alpha = if (isDarkSurface) 0.12f else 0.07f),
                                    1f to Color.Transparent,
                                    center = center,
                                    radius = r,
                                ),
                                radius = r,
                                center = center,
                            )
                        }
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
                            // Bold rounded capsule double-bar pause icon matching progress bar gradient
                            Canvas(
                                modifier = Modifier
                                    .size(width = 14.dp, height = 18.dp)
                                    .semantics { contentDescription = cdText },
                            ) {
                                val barW = 4.6.dp.toPx()
                                val barH = size.height
                                val r = CornerRadius(barW / 2f, barW / 2f)
                                drawRoundRect(
                                    brush = miniPlayBrush,
                                    topLeft = Offset.Zero,
                                    size = Size(barW, barH),
                                    cornerRadius = r,
                                )
                                drawRoundRect(
                                    brush = miniPlayBrush,
                                    topLeft = Offset(size.width - barW, 0f),
                                    size = Size(barW, barH),
                                    cornerRadius = r,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = cdText,
                                tint = Color.White,
                                modifier = Modifier
                                    .size(28.dp)
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = miniPlayBrush,
                                            blendMode = BlendMode.SrcIn,
                                        )
                                    },
                            )
                        }
                    }
                }
            }

            // Layer 2: Flowing liquid Material 3 Expressive bottom-edge progress bar
            val miniLiquidBarShift = com.usic.player.ui.components.sliders.rememberWavePhase(
                running = isPlaying,
                cycleMillis = 3_600L,
            )
            val miniBarPalette = remember(glowStart, glowMid, glowEnd, isDarkSurface) {
                resolveExpressiveWaveBarColors(
                    primaryColor = glowStart,
                    secondaryColor = glowMid,
                    highlightColor = glowEnd,
                    isDarkSurface = isDarkSurface,
                )
            }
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
                    color = if (tokens.isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.07f),
                    topLeft = Offset(0f, h - 1.dp.toPx()),
                    size = Size(w, 1.dp.toPx()),
                )

                if (activeX > 1f) {
                    val barStart = miniBarPalette.start
                    val barMid = miniBarPalette.mid
                    val barTip = miniBarPalette.tip
                    val flowWave = kotlin.math.sin(miniLiquidBarShift.value * (kotlin.math.PI * 2.0)).toFloat()
                    val midStop = (0.48f + flowWave * 0.16f).coerceIn(0.26f, 0.72f)
                    val flowStart = -activeX * 0.22f * flowWave
                    val flowEnd = (activeX * (1.0f + 0.18f * (1f - flowWave))).coerceAtLeast(flowStart + 1f)

                    val barBrush = Brush.horizontalGradient(
                        0.0f to barStart,
                        (midStop * 0.65f).coerceIn(0.12f, 0.55f) to barMid,
                        midStop to lerpColor(barMid, barTip, 0.5f),
                        0.86f to barTip,
                        1.0f to lerpColor(barTip, Color.White, if (isDarkSurface) 0.28f else 0.10f),
                        startX = flowStart,
                        endX = flowEnd,
                    )

                    // Smooth normalized upward liquid glow hugging the crisp bar
                    val glowTiers = listOf(
                        15.dp.toPx() to (if (isDarkSurface) 0.09f else 0.05f),
                        9.dp.toPx() to (if (isDarkSurface) 0.19f else 0.11f),
                        5.5.dp.toPx() to (if (isDarkSurface) 0.30f else 0.18f),
                    )
                    glowTiers.forEach { (tierH, tierAlpha) ->
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                1.0f to lerpColor(barMid, barTip, 0.6f).copy(alpha = tierAlpha),
                                startY = h - tierH,
                                endY = h,
                            ),
                            topLeft = Offset(0f, h - tierH),
                            size = Size(activeX, tierH),
                        )
                    }

                    // Soft radial halo around the leading edge
                    val tipRadius = 15.dp.toPx()
                    val tipCenter = Offset(activeX, h - barH * 0.5f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = if (isDarkSurface) 0.48f else 0.28f),
                            0.36f to barTip.copy(alpha = if (isDarkSurface) 0.30f else 0.18f),
                            1.0f to Color.Transparent,
                            center = tipCenter,
                            radius = tipRadius,
                        ),
                        radius = tipRadius,
                        center = tipCenter,
                    )

                    // Flowing liquid gradient fill flush along the bottom edge
                    drawRect(
                        brush = barBrush,
                        topLeft = Offset(0f, h - barH),
                        size = Size(activeX, barH),
                    )

                    // Moving liquid specular highlight sliding smoothly along the top edge
                    val crest = miniLiquidBarShift.value.coerceIn(0f, 1f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0.0f to Color.White.copy(alpha = if (isDarkSurface) 0.10f else 0.06f),
                            (crest - 0.16f).coerceIn(0.05f, 0.88f) to Color.White.copy(alpha = if (isDarkSurface) 0.14f else 0.08f),
                            crest.coerceIn(0.10f, 0.94f) to Color.White.copy(alpha = if (isDarkSurface) 0.54f else 0.32f),
                            (crest + 0.16f).coerceIn(0.16f, 0.98f) to Color.White.copy(alpha = if (isDarkSurface) 0.20f else 0.12f),
                            1.0f to Color.White.copy(alpha = if (isDarkSurface) 0.60f else 0.36f),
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
