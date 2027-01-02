package com.usic.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

val UtEasing = CubicBezierEasing(0.18f, 0.9f, 0.2f, 1f)

val UtQuickTween = tween<Float>(durationMillis = 190, easing = UtEasing)
val UtScreenTween = tween<Float>(durationMillis = 260, easing = UtEasing)
val UtColorTween = tween<Color>(durationMillis = 240, easing = UtEasing)

fun <T> utSpring(
    dampingRatio: Float = 0.88f,
    stiffness: Float = 420f,
) = spring<T>(dampingRatio = dampingRatio, stiffness = stiffness)

val UtBounceSpring = spring<Float>(
    dampingRatio = 0.72f,
    stiffness = 460f,
)

/** Normalized, clean Material 3 Expressive text glow for headings and active navigation labels. */
fun headingGlowShadow(
    accent: Color,
    isLight: Boolean = false,
    blurRadius: Float = 8f,
    alpha: Float = 0.20f,
): Shadow {
    val safeBlur = if (isLight) (blurRadius * 0.48f).coerceAtMost(5.5f) else (blurRadius * 0.72f).coerceAtMost(9.5f)
    val safeAlpha = if (isLight) (alpha * 0.34f).coerceAtMost(0.11f) else (alpha * 0.72f).coerceAtMost(0.22f)
    return Shadow(
        color = if (isLight) accent.copy(alpha = safeAlpha)
        else lerp(accent, Color.White, 0.16f).copy(alpha = safeAlpha),
        offset = Offset.Zero,
        blurRadius = safeBlur,
    )
}

/**
 * Non-consuming tactile press-scale animation that peeks PointerEventPass.Initial
 * so it never interferes with clicks, long-presses, horizontal scrubs, or scrolling.
 * Releases immediately back to 1f when the finger moves past touch slop.
 */
fun Modifier.tapScale(
    pressedScale: Float = 0.95f,
    pressedAlpha: Float = 1f,
): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) {
            spring(dampingRatio = 0.92f, stiffness = 900f)
        } else {
            spring(dampingRatio = 0.68f, stiffness = 460f)
        },
        label = "tap_scale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) pressedAlpha else 1f,
        animationSpec = tween(durationMillis = if (pressed) 90 else 160, easing = UtEasing),
        label = "tap_alpha",
    )

    this
        .pointerInput(Unit) {
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val startPos = down.position
                pressed = true
                try {
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.id == down.id }
                        if (active == null || !active.pressed) break
                        val dx = active.position.x - startPos.x
                        val dy = active.position.y - startPos.y
                        if (abs(dx) > slop || abs(dy) > slop) break
                    }
                } finally {
                    pressed = false
                }
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }
}

/**
 * Animated in-app modal overlay with smooth scrim fade + spring slide/scale
 * for both enter and exit transitions (native Dialog skips exit animations).
 */
@Composable
fun AnimatedModalOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.48f,
    content: @Composable () -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismiss)

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220, easing = UtEasing)),
            exit = fadeOut(tween(180, easing = UtEasing)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220, easing = UtEasing)) +
                scaleIn(initialScale = 0.92f, animationSpec = utSpring(0.84f, 380f)) +
                slideInVertically(initialOffsetY = { it / 14 }, animationSpec = utSpring(0.84f, 380f)),
            exit = fadeOut(tween(180, easing = UtEasing)) +
                scaleOut(targetScale = 0.94f, animationSpec = tween(180, easing = UtEasing)) +
                slideOutVertically(targetOffsetY = { it / 18 }, animationSpec = tween(180, easing = UtEasing)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            ) {
                content()
            }
        }
    }
}

/** Smooth staggered spring entrance for home headings, icons, and artwork cards. */
fun Modifier.staggeredEntrance(
    key: Any?,
    index: Int = 0,
    delayStepMs: Long = 38L,
    offsetYDp: Float = 16f,
    initialScale: Float = 0.94f,
): Modifier = composed {
    val alpha = remember(key) { Animatable(0f) }
    val shiftY = remember(key) { Animatable(offsetYDp) }
    val scale = remember(key) { Animatable(initialScale) }
    LaunchedEffect(key) {
        val delayMs = (index.coerceIn(0, 8) * delayStepMs)
        if (delayMs > 0L) delay(delayMs)
        launch {
            alpha.animateTo(1f, tween(durationMillis = 280, easing = UtEasing))
        }
        launch {
            shiftY.animateTo(0f, spring(dampingRatio = 0.70f, stiffness = 340f))
        }
        launch {
            scale.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 360f))
        }
    }
    graphicsLayer {
        this.alpha = alpha.value
        translationY = shiftY.value * density
        scaleX = scale.value
        scaleY = scale.value
    }
}
