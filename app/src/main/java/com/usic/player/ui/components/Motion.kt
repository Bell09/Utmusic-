package com.usic.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

val UtEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

val UtQuickTween = tween<Float>(durationMillis = 220, easing = UtEasing)
val UtScreenTween = tween<Float>(durationMillis = 280, easing = UtEasing)
val UtColorTween = tween<Color>(durationMillis = 260, easing = UtEasing)

fun <T> utSpring(
    dampingRatio: Float = 0.86f,
    stiffness: Float = 360f,
) = spring<T>(dampingRatio = dampingRatio, stiffness = stiffness)

val UtBounceSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessMedium,
)

/**
 * Animated in-app modal overlay with smooth scrim fade + spring slide/scale
 * for both enter and exit transitions (native Dialog skips exit animations).
 */
@Composable
fun AnimatedModalOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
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
                    .background(Color.Black.copy(alpha = 0.62f))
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
