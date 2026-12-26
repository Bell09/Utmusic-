package com.usic.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import com.usic.player.R
import com.usic.player.model.RailSection
import com.usic.player.ui.theme.LocalUsicTokens

private val PRIMARY_RAIL_ITEMS = listOf(
    RailSection.QUICK_PICKS to "Home",
    RailSection.EXPLORE to "Explore",
    RailSection.PLAYLISTS to "Playlists",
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

    Column(
        modifier = modifier
            .width(34.dp)
            .fillMaxHeight()
            .padding(top = 6.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onSelectSection(RailSection.SETTINGS) }
                .testTag("nav_settings_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (activeSection == RailSection.SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.cd_settings),
                tint = if (activeSection == RailSection.SETTINGS) tokens.textHeading else tokens.textMuted.copy(alpha = 0.85f),
                modifier = Modifier.size(19.dp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PRIMARY_RAIL_ITEMS.forEach { (section, label) ->
                val active = activeSection == section
                val textColor by animateColorAsState(
                    targetValue = if (active) tokens.textHeading else tokens.textMuted.copy(alpha = 0.78f),
                    animationSpec = tween(220),
                    label = "rail_color_$label",
                )
                val indicatorHeight by animateDpAsState(
                    targetValue = if (active) 14.dp else 0.dp,
                    animationSpec = tween(240),
                    label = "rail_ind_$label",
                )

                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(62.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectSection(section) }
                        .testTag("nav_${section.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (indicatorHeight > 0.dp) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = 1.dp)
                                .width(2.5.dp)
                                .height(indicatorHeight)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accent),
                        )
                    }
                    VerticalLabel(
                        text = label,
                        color = textColor,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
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
) {
    Text(
        text = text,
        color = color,
        fontSize = 12.5.sp,
        fontWeight = fontWeight,
        letterSpacing = 0.2.sp,
        maxLines = 1,
        modifier = modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = 0,
                        minHeight = 0,
                        maxWidth = constraints.maxHeight.coerceAtLeast(160),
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
