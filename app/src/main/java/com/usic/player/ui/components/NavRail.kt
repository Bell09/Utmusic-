package com.usic.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.RailSection
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens

private val PRIMARY_RAIL_ITEMS = listOf(
    RailSection.QUICK_PICKS to "Home",
    RailSection.PLAYLISTS to "Playlists",
    RailSection.ARTISTS to "Artists",
    RailSection.LIBRARY to "Library",
)

/**
 * Slim ViMusic-inspired vertical rotated text-only left navigation rail.
 * Keeps every clickable tab at a generous >=48dp vertical touch target.
 */
@Composable
fun VerticalNavRail(
    activeSection: RailSection,
    onSelectSection: (RailSection) -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val railBounceOffset = remember { Animatable(0f) }
    var lastSectionOrdinal by remember { mutableIntStateOf(activeSection.ordinal) }

    LaunchedEffect(activeSection) {
        val currentOrdinal = activeSection.ordinal
        if (currentOrdinal != lastSectionOrdinal) {
            val dir = if (currentOrdinal > lastSectionOrdinal) 1f else -1f
            lastSectionOrdinal = currentOrdinal
            railBounceOffset.snapTo(dir * 10f)
            railBounceOffset.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.48f,
                    stiffness = 400f,
                ),
            )
        }
    }

    Column(
        modifier = modifier
            .width(38.dp)
            .fillMaxHeight()
            .padding(top = 10.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(48.dp)
                .tapScale(pressedScale = 0.84f)
                .drawBehind {
                    if (activeSection == RailSection.SETTINGS) {
                        val r = 20.dp.toPx()
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to accent.copy(alpha = if (tokens.isLight) 0.22f else 0.42f),
                                1f to Color.Transparent,
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                    }
                }
                .clip(RoundedCornerShape(8.dp))
                .clickable { onSelectSection(RailSection.SETTINGS) }
                .testTag("nav_settings_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.cd_settings),
                tint = if (activeSection == RailSection.SETTINGS) {
                    lerp(tokens.textHeading, accent, 0.24f)
                } else {
                    tokens.textMuted.copy(alpha = 0.85f)
                },
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = 90f },
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .graphicsLayer {
                    translationY = railBounceOffset.value.dp.toPx()
                },
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PRIMARY_RAIL_ITEMS.forEach { (section, label) ->
                val active = activeSection == section
                val targetTextColor = if (active) {
                    if (tokens.isLight) lerp(tokens.textHeading, accent, 0.28f)
                    else lerp(tokens.textHeading, accent, 0.24f)
                } else {
                    lerp(tokens.textMuted, accent, 0.14f).copy(alpha = 0.82f)
                }
                val textColor by animateColorAsState(
                    targetValue = targetTextColor,
                    animationSpec = tween(220),
                    label = "rail_color_$label",
                )
                val activeScale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (active) 1.12f else 0.96f,
                    animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f),
                    label = "rail_scale_$label",
                )
                val labelShadow = if (active) {
                    headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 12f, alpha = 0.36f)
                } else {
                    headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 6f, alpha = 0.14f)
                }

                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .heightIn(min = 64.dp)
                        .tapScale(pressedScale = 0.86f)
                        .drawBehind {
                            if (active) {
                                val r = 22.dp.toPx()
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0f to accent.copy(alpha = if (tokens.isLight) 0.10f else 0.18f),
                                        0.5f to accent.copy(alpha = if (tokens.isLight) 0.04f else 0.07f),
                                        1f to Color.Transparent,
                                        center = center,
                                        radius = r,
                                    ),
                                    radius = r,
                                    center = center,
                                )
                            }
                        }
                        .graphicsLayer {
                            scaleX = activeScale
                            scaleY = activeScale
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectSection(section) }
                        .testTag("nav_${section.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    VerticalLabel(
                        text = label,
                        color = textColor,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        shadow = labelShadow,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
fun VerticalLabel(
    text: String,
    color: Color,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
    shadow: Shadow? = null,
    fontFamily: FontFamily? = null,
) {
    Text(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = 14.5.sp,
            fontWeight = fontWeight,
            letterSpacing = 0.25.sp,
            shadow = shadow,
            fontFamily = fontFamily ?: LocalAlloFontFamily.current,
        ),
        maxLines = 1,
        modifier = modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = 0,
                        minHeight = 0,
                        maxWidth = constraints.maxHeight.coerceAtLeast(240),
                        maxHeight = constraints.maxWidth.coerceAtLeast(48),
                    ),
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(
                        x = -(placeable.width - placeable.height) / 2,
                        y = (placeable.width - placeable.height) / 2,
                    )
                }
            }
            .graphicsLayer {
                rotationZ = -90f
            },
    )
}
