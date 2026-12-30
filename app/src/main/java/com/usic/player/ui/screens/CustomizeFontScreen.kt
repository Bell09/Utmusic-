package com.usic.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.AppFont
import com.usic.player.model.DialTileStyle
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.AmbientBackdrop
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.components.VerticalLabel
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.fontFamilyFor
import com.usic.player.viewmodel.UsicUiState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val DEFAULT_WEIGHT_OFFSET = 0
private const val DEFAULT_ROUNDNESS = 50
private const val DEFAULT_OPTICAL_SIZE = 21

private val PREVIEW_RAIL_LABELS = listOf("Home", "Explore", "Playlists", "Artists", "Library")

@Composable
fun CustomizeFontScreen(
    uiState: UsicUiState,
    initialWeightOffset: Int,
    initialRoundness: Int,
    initialOpticalSize: Int,
    accent: Color,
    onSave: (weightOffset: Int, roundness: Int, opticalSize: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

    val tokens = LocalUsicTokens.current
    val settings = uiState.store.settings

    var draftWeight by remember(initialWeightOffset) { mutableIntStateOf(initialWeightOffset.coerceIn(-300, 300)) }
    var draftRoundness by remember(initialRoundness) { mutableIntStateOf(initialRoundness.coerceIn(0, 100)) }
    var draftOpticalSize by remember(initialOpticalSize) { mutableIntStateOf(initialOpticalSize.coerceIn(9, 32)) }
    var showPanel by remember { mutableStateOf(true) }

    val previewFamily = remember(draftWeight, draftRoundness, draftOpticalSize) {
        fontFamilyFor(
            appFont = AppFont.ALLO,
            weightOffset = draftWeight,
            roundness = draftRoundness,
            opticalSize = draftOpticalSize,
        )
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val pagerScope = rememberCoroutineScope()

    val hazeState = rememberHazeState()
    val panelGlassStyle = remember(tokens.isLight) {
        HazeStyle(
            backgroundColor = Color.Transparent,
            tint = HazeTint(if (tokens.isLight) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.22f)),
            blurRadius = 8.dp,
            noiseFactor = 0.02f,
            fallbackTint = HazeTint(if (tokens.isLight) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.42f)),
        )
    }
    val topPillBg = if (tokens.isLight) Color.White.copy(alpha = 0.26f) else Color.Black.copy(alpha = 0.22f)
    val actionGlassBg = if (tokens.isLight) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.20f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.bg)
            .testTag("customize_font_screen"),
    ) {
        // Exact same ambient backdrop as Home / MainActivity
        AmbientBackdrop(
            enabled = settings.ambientBackground,
            artworkUrl = if (settings.ambientFollowsArtwork) uiState.currentTrack?.artworkUrl else null,
            primaryColorHex = uiState.effectiveAccentHex,
            secondaryColorHex = if (settings.ambientFollowsArtwork) {
                uiState.currentTrack?.accentSecondary ?: "#6366f1"
            } else {
                "#6366f1"
            },
            isDark = !tokens.isLight,
            motion = settings.backgroundMotion,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top bar: Back circle + "Customize font" + Preview eye toggle circle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(topPillBg)
                        .border(1.dp, tokens.cardBorder, CircleShape)
                        .clickable { onBack() }
                        .testTag("customize_font_back"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = tokens.text,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Spacer(Modifier.width(14.dp))

                Text(
                    text = "Customize font",
                    color = tokens.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = previewFamily,
                    modifier = Modifier.weight(1f),
                )

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(topPillBg)
                        .border(1.dp, tokens.cardBorder, CircleShape)
                        .clickable { showPanel = !showPanel }
                        .testTag("customize_font_toggle_preview"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (showPanel) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (showPanel) "Hide controls for full preview" else "Show font controls",
                        tint = tokens.text,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            // Main preview area matching actual Home appearance + floating controls card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(state = hazeState),
                ) { page ->
                    when (page) {
                        0 -> HomePreviewPage(
                            uiState = uiState,
                            accent = accent,
                            fontFamily = previewFamily,
                            bottomSpacer = if (showPanel) 225.dp else 24.dp,
                        )
                        1 -> HomePlaylistsPreviewPage(
                            uiState = uiState,
                            accent = accent,
                            fontFamily = previewFamily,
                            bottomSpacer = if (showPanel) 225.dp else 24.dp,
                        )
                        else -> SpecimenPreviewPage(
                            fontFamily = previewFamily,
                            accent = accent,
                            weightOffset = draftWeight,
                            roundness = draftRoundness,
                            opticalSize = draftOpticalSize,
                        )
                    }
                }

                // Pager dots + floating translucent controls card
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        repeat(3) { index ->
                            val active = pagerState.currentPage == index
                            val dotSize by animateDpAsState(
                                targetValue = if (active) 7.dp else 6.dp,
                                animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
                                label = "font_preview_dot_$index",
                            )
                            Box(
                                modifier = Modifier
                                    .size(dotSize)
                                    .clip(CircleShape)
                                    .background(if (active) tokens.text else tokens.text.copy(alpha = 0.30f))
                                    .clickable {
                                        pagerScope.launch { pagerState.animateScrollToPage(index) }
                                    },
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showPanel,
                        enter = fadeIn(tween(220, easing = UtEasing)) +
                            slideInVertically(initialOffsetY = { it / 4 }, animationSpec = spring(dampingRatio = 0.9f, stiffness = 340f)),
                        exit = fadeOut(tween(170, easing = UtEasing)) +
                            slideOutVertically(targetOffsetY = { it / 4 }, animationSpec = tween(170, easing = UtEasing)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .hazeEffect(state = hazeState, style = panelGlassStyle)
                                .border(1.dp, tokens.glassPillBorder.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FontAxisSliderRow(
                                label = "Weight",
                                valueText = draftWeight.toString(),
                                value = draftWeight.toFloat(),
                                valueRange = -300f..300f,
                                stepSize = 25f,
                                fontFamily = previewFamily,
                                textColor = tokens.text,
                                activeColor = tokens.text,
                                inactiveColor = tokens.text.copy(alpha = 0.18f),
                                leadingIcon = {
                                    Text(
                                        text = "B",
                                        color = tokens.text,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = previewFamily,
                                    )
                                },
                                onValueChange = { next ->
                                    draftWeight = next.roundToInt().coerceIn(-300, 300)
                                },
                                testTag = "customize_font_weight_slider",
                            )

                            FontAxisSliderRow(
                                label = "Roundness",
                                valueText = draftRoundness.toString(),
                                value = draftRoundness.toFloat(),
                                valueRange = 0f..100f,
                                stepSize = 1f,
                                fontFamily = previewFamily,
                                textColor = tokens.text,
                                activeColor = tokens.text,
                                inactiveColor = tokens.text.copy(alpha = 0.18f),
                                leadingIcon = { RoundnessIcon(tint = tokens.text) },
                                onValueChange = { next ->
                                    draftRoundness = next.roundToInt().coerceIn(0, 100)
                                },
                                testTag = "customize_font_roundness_slider",
                            )

                            FontAxisSliderRow(
                                label = "Optical size",
                                valueText = draftOpticalSize.toString(),
                                value = draftOpticalSize.toFloat(),
                                valueRange = 9f..32f,
                                stepSize = 1f,
                                fontFamily = previewFamily,
                                textColor = tokens.text,
                                activeColor = tokens.text,
                                inactiveColor = tokens.text.copy(alpha = 0.18f),
                                leadingIcon = { OpticalSizeIcon(tint = tokens.text) },
                                onValueChange = { next ->
                                    draftOpticalSize = next.roundToInt().coerceIn(9, 32)
                                },
                                testTag = "customize_font_optical_slider",
                            )
                        }
                    }
                }
            }

            // Bottom action pills: Defaults | Revert | Save
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(actionGlassBg)
                        .border(1.dp, tokens.glassPillBorder.copy(alpha = 0.65f), CircleShape)
                        .clickable {
                            draftWeight = DEFAULT_WEIGHT_OFFSET
                            draftRoundness = DEFAULT_ROUNDNESS
                            draftOpticalSize = DEFAULT_OPTICAL_SIZE
                        }
                        .testTag("customize_font_defaults"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Defaults",
                        color = tokens.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = previewFamily,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(actionGlassBg)
                        .border(1.dp, tokens.glassPillBorder.copy(alpha = 0.65f), CircleShape)
                        .clickable {
                            draftWeight = initialWeightOffset.coerceIn(-300, 300)
                            draftRoundness = initialRoundness.coerceIn(0, 100)
                            draftOpticalSize = initialOpticalSize.coerceIn(9, 32)
                        }
                        .testTag("customize_font_revert"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Revert",
                        color = tokens.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = previewFamily,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(tokens.text)
                        .clickable {
                            onSave(draftWeight, draftRoundness, draftOpticalSize)
                        }
                        .testTag("customize_font_save"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Save",
                        color = tokens.bg,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = previewFamily,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewSideNavRail(
    accent: Color,
    fontFamily: FontFamily,
    activeLabel: String = "Home",
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .width(38.dp)
            .fillMaxHeight()
            .padding(top = 10.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = tokens.textMuted.copy(alpha = 0.85f),
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = 90f },
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PREVIEW_RAIL_LABELS.forEach { label ->
                val active = label == activeLabel
                val textColor = if (active) {
                    if (tokens.isLight) lerp(tokens.textHeading, accent, 0.28f)
                    else lerp(tokens.textHeading, accent, 0.24f)
                } else {
                    lerp(tokens.textMuted, accent, 0.14f).copy(alpha = 0.82f)
                }
                val labelShadow = if (active) {
                    headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 12f, alpha = 0.36f)
                } else {
                    headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 6f, alpha = 0.14f)
                }
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .heightIn(min = 64.dp)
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
                            val s = if (active) 1.07f else 0.96f
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    VerticalLabel(
                        text = label,
                        color = textColor,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        shadow = labelShadow,
                        fontFamily = fontFamily,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun HomePreviewPage(
    uiState: UsicUiState,
    accent: Color,
    fontFamily: FontFamily,
    bottomSpacer: Dp,
) {
    val tokens = LocalUsicTokens.current
    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
    val pinnedSet = remember(uiState.store.speedDialIds) { uiState.store.speedDialIds.toSet() }

    val speedDialTracks = remember(uiState.allTracks, uiState.store.speedDialIds) {
        val all = uiState.allTracks
        val pinned = uiState.store.speedDialIds.mapNotNull { id -> all.find { it.id == id } }
        val rest = all.filter { t -> pinned.none { it.id == t.id } }
        (pinned + rest).take(8)
    }

    val tileCorner = when (uiState.store.settings.dialTileStyle) {
        DialTileStyle.EDGE -> 8.dp
        DialTileStyle.GLASS -> 16.dp
        DialTileStyle.NONE -> 0.dp
    }
    val isGlass = uiState.store.settings.dialTileStyle == DialTileStyle.GLASS

    val quickPickSource = remember(uiState.quickPickTracks, uiState.allTracks) {
        (uiState.quickPickTracks.ifEmpty { uiState.allTracks }).take(5)
    }

    Row(modifier = Modifier.fillMaxSize()) {
        PreviewSideNavRail(
            accent = accent,
            fontFamily = fontFamily,
            activeLabel = "Home",
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = bottomSpacer),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Exact HomeScreen right-aligned glowing "Home" heading
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Home",
                    style = TextStyle(
                        color = tokens.textHeading,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                        textAlign = TextAlign.End,
                        fontFamily = fontFamily,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 14f, alpha = 0.30f),
                    ),
                )
            }

            // Speed dial 3x3 grid matching HomeScreen.kt
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Speed dial",
                    style = TextStyle(
                        color = tokens.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                        fontFamily = fontFamily,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                    ),
                )

                if (speedDialTracks.isNotEmpty()) {
                    val rows = remember(speedDialTracks) {
                        (speedDialTracks.map { it as Track? } + listOf(null)).chunked(3)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { track ->
                                    if (track != null) {
                                        val isCurrent = uiState.currentTrack?.id == track.id
                                        PreviewSpeedDialTile(
                                            track = track,
                                            isCurrent = isCurrent,
                                            isPlaying = isCurrent && uiState.isPlaying,
                                            isPinned = track.id in pinnedSet,
                                            accent = accent,
                                            cornerDp = tileCorner,
                                            isGlass = isGlass,
                                            fontFamily = fontFamily,
                                            modifier = Modifier.weight(1f),
                                        )
                                    } else {
                                        PreviewShuffleMixTile(
                                            accent = accent,
                                            cornerDp = tileCorner,
                                            fontFamily = fontFamily,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    PreviewFallbackSpeedDialGrid(
                        accent = accent,
                        cornerDp = tileCorner,
                        isGlass = isGlass,
                        fontFamily = fontFamily,
                    )
                }
            }

            // Quick picks section matching HomeScreen.kt
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick picks",
                    style = TextStyle(
                        color = tokens.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                        fontFamily = fontFamily,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                    ),
                )

                if (quickPickSource.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickPickSource.forEach { track ->
                            val active = uiState.currentTrack?.id == track.id
                            val liked = track.id in likedSet
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) accent.copy(alpha = 0.12f) else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (active) accent.copy(alpha = 0.28f) else Color.Transparent,
                                        RoundedCornerShape(12.dp),
                                    )
                                    .padding(start = 6.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TrackArtwork(
                                    track = track,
                                    isPlaying = active && uiState.isPlaying,
                                    showEqBadge = true,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = if (active) accent else tokens.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = fontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = track.artist,
                                        color = tokens.textMuted,
                                        fontSize = 12.sp,
                                        fontFamily = fontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (liked) accent else tokens.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                } else {
                    val sampleTracks = remember {
                        listOf(
                            "Midnight Horizon" to "Emancipator",
                            "Golden Echoes" to "Bonobo",
                            "Velvet Pulse" to "Tycho",
                            "Morning Mist" to "Kiasmos",
                        )
                    }
                    val gradients = remember {
                        listOf(
                            Color(0xFFB7AF58) to Color(0xFF8C6639),
                            Color(0xFF4FCB5A) to Color(0xFF288946),
                            Color(0xFF485966) to Color(0xFF2C3742),
                            Color(0xFFA4557A) to Color(0xFF68375B),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sampleTracks.forEachIndexed { idx, (title, artist) ->
                            val (c1, c2) = gradients[idx % gradients.size]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 6.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Brush.linearGradient(listOf(c1, c2))),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        color = tokens.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = fontFamily,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = artist,
                                        color = tokens.textMuted,
                                        fontSize = 12.sp,
                                        fontFamily = fontFamily,
                                        maxLines = 1,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.FavoriteBorder,
                                    contentDescription = null,
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewSpeedDialTile(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isPinned: Boolean,
    accent: Color,
    cornerDp: Dp,
    isGlass: Boolean,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerDp)
    val borderColor = when {
        isCurrent -> accent
        isGlass -> Color.White.copy(alpha = 0.2f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val pinBg = if (isPinned) accent else Color.Black.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .border(if (isCurrent) 2.dp else 1.dp, borderColor, shape),
    ) {
        TrackArtwork(
            track = track,
            isPlaying = false,
            iconSize = 24.dp,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.16f),
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.82f),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(pinBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
        }
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Text(
            text = track.title,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = fontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 6.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun PreviewShuffleMixTile(
    accent: Color,
    cornerDp: Dp,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerDp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(accent, Color(0xFF4F46E5)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.2f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Casino,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = "Shuffle mix",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = fontFamily,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PreviewFallbackSpeedDialGrid(
    accent: Color,
    cornerDp: Dp,
    isGlass: Boolean,
    fontFamily: FontFamily,
) {
    val tiles = remember {
        listOf(
            "Starlight" to listOf(Color(0xFFDC7855), Color(0xFF9E7B33)),
            "Night Drive" to listOf(Color(0xFF64AFDA), Color(0xFF3E55B0)),
            "Afterglow" to listOf(Color(0xFFD65CC5), Color(0xFF903589)),
            "Echoes" to listOf(Color(0xFF49B675), Color(0xFF216244)),
            "Drift" to listOf(Color(0xFF7B6CE0), Color(0xFF3A2D7C)),
        )
    }
    val shape = RoundedCornerShape(cornerDp)
    val borderColor = if (isGlass) Color.White.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f)
    val rows = remember(tiles) { (tiles.map<Pair<String, List<Color>>, Pair<String, List<Color>>?> { it } + listOf(null)).chunked(3) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { entry ->
                    if (entry != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(shape)
                                .background(Brush.linearGradient(entry.second))
                                .border(1.dp, borderColor, shape),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.45f to Color.Transparent,
                                            1.0f to Color.Black.copy(alpha = 0.78f),
                                        ),
                                    ),
                            )
                            Text(
                                text = entry.first,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = fontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                            )
                        }
                    } else {
                        PreviewShuffleMixTile(
                            accent = accent,
                            cornerDp = cornerDp,
                            fontFamily = fontFamily,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePlaylistsPreviewPage(
    uiState: UsicUiState,
    accent: Color,
    fontFamily: FontFamily,
    bottomSpacer: Dp,
) {
    val tokens = LocalUsicTokens.current
    val featuredPlaylist: Playlist? = remember(uiState.guestPlaylists, uiState.allPlaylists) {
        uiState.guestPlaylists.firstOrNull() ?: uiState.allPlaylists.firstOrNull()
    }
    val trackById = remember(uiState.allTracks) { uiState.allTracks.associateBy { it.id } }
    val previewTracks = remember(featuredPlaylist, trackById, uiState.allTracks) {
        val fromPl = featuredPlaylist?.let { pl ->
            if (pl.tracks.isNotEmpty()) pl.tracks else pl.trackIds.mapNotNull { trackById[it] }
        }.orEmpty()
        (fromPl.ifEmpty { uiState.allTracks }).take(3)
    }

    Row(modifier = Modifier.fillMaxSize()) {
        PreviewSideNavRail(
            accent = accent,
            fontFamily = fontFamily,
            activeLabel = "Home",
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = bottomSpacer),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Featured playlists for you",
                    style = TextStyle(
                        color = tokens.text,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                        fontFamily = fontFamily,
                        shadow = headingGlowShadow(tokens.accentSoft, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.22f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = tokens.text,
                    modifier = Modifier.size(24.dp),
                )
            }

            // TransparentPlaylistCard replica from HomeScreen.kt
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtworkCard(
                        artworkUrl = featuredPlaylist?.artworkUrl ?: previewTracks.firstOrNull()?.artworkUrl,
                        accentHex = featuredPlaylist?.accent ?: uiState.effectiveAccentHex,
                        accentSecondaryHex = featuredPlaylist?.accentSecondary ?: "#6366f1",
                        title = featuredPlaylist?.name ?: "Mixtape",
                        iconSize = 42.dp,
                        modifier = Modifier
                            .size(148.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = featuredPlaylist?.name ?: "Night Drive Mix",
                            style = TextStyle(
                                color = tokens.text,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                fontFamily = fontFamily,
                                shadow = headingGlowShadow(tokens.accentSoft, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.22f),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val count = featuredPlaylist?.itemCount ?: previewTracks.size.takeIf { it > 0 } ?: 24
                        Text(
                            text = "Utmusic · $count songs",
                            color = tokens.textMuted,
                            fontSize = 12.5.sp,
                            fontFamily = fontFamily,
                            maxLines = 1,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(tokens.text.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = tokens.text,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                if (previewTracks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        previewTracks.forEach { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TrackArtwork(
                                    track = track,
                                    isPlaying = false,
                                    showEqBadge = true,
                                    iconSize = 18.dp,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(
                                        text = track.title,
                                        color = tokens.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = fontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (track.album.isNotBlank() && track.album != "Single") {
                                            "${track.artist} · ${track.album}"
                                        } else {
                                            track.artist
                                        },
                                        color = tokens.textMuted,
                                        fontSize = 12.sp,
                                        fontFamily = fontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = null,
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecimenPreviewPage(
    fontFamily: FontFamily,
    accent: Color,
    weightOffset: Int,
    roundness: Int,
    opticalSize: Int,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Allo Font",
            style = TextStyle(
                color = tokens.textHeading,
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.8).sp,
                fontFamily = fontFamily,
                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 14f, alpha = 0.28f),
            ),
        )
        Text(
            text = "Aa Bb Cc Dd Ee Ff Gg",
            color = tokens.text.copy(alpha = 0.92f),
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = fontFamily,
        )
        Text(
            text = "The quick brown fox jumps over the lazy dog while listening to crisp lossless audio.",
            color = tokens.text.copy(alpha = 0.82f),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Normal,
            fontFamily = fontFamily,
        )
        Text(
            text = "0123456789 · Weight $weightOffset · Roundness $roundness · Optical $opticalSize",
            color = tokens.textMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = fontFamily,
        )
    }
}

@Composable
private fun FontAxisSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepSize: Float,
    fontFamily: FontFamily,
    textColor: Color,
    activeColor: Color,
    inactiveColor: Color,
    leadingIcon: @Composable () -> Unit,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                leadingIcon()
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                color = textColor,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = fontFamily,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                color = textColor.copy(alpha = 0.78f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = fontFamily,
            )
        }

        ExpressiveAxisSlider(
            value = value,
            valueRange = valueRange,
            stepSize = stepSize,
            activeColor = activeColor,
            inactiveColor = inactiveColor,
            onValueChange = onValueChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun ExpressiveAxisSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepSize: Float,
    activeColor: Color,
    inactiveColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val handleHalfW = remember(density) { with(density) { 1.5.dp.toPx() } }

    fun fractionToSnappedValue(rawFraction: Float): Float {
        val clamped = rawFraction.coerceIn(0f, 1f)
        val raw = valueRange.start + clamped * span
        return if (stepSize > 0f) {
            ((raw / stepSize).roundToInt() * stepSize).coerceIn(valueRange.start, valueRange.endInclusive)
        } else raw
    }

    var lastReportedValue by remember(value) { mutableStateOf(value) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(valueRange, stepSize) {
                detectTapGestures { offset ->
                    val usableW = (size.width - handleHalfW * 2f).coerceAtLeast(1f)
                    val f = ((offset.x - handleHalfW) / usableW).coerceIn(0f, 1f)
                    val snapped = fractionToSnappedValue(f)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    lastReportedValue = snapped
                    currentOnValueChange(snapped)
                }
            }
            .pointerInput(valueRange, stepSize) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val usableW = (size.width - handleHalfW * 2f).coerceAtLeast(1f)
                        val f = ((offset.x - handleHalfW) / usableW).coerceIn(0f, 1f)
                        val snapped = fractionToSnappedValue(f)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastReportedValue = snapped
                        currentOnValueChange(snapped)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val usableW = (size.width - handleHalfW * 2f).coerceAtLeast(1f)
                        val f = ((change.position.x - handleHalfW) / usableW).coerceIn(0f, 1f)
                        val snapped = fractionToSnappedValue(f)
                        if (snapped != lastReportedValue) {
                            lastReportedValue = snapped
                            currentOnValueChange(snapped)
                        }
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height / 2f
            val trackH = 6.dp.toPx()
            val trackR = trackH / 2f
            val handleW = 3.dp.toPx()
            val handleH = 18.dp.toPx()
            val gapPx = 4.dp.toPx()

            val minX = handleW / 2f
            val maxX = (size.width - handleW / 2f).coerceAtLeast(minX + 1f)
            val thumbX = minX + (maxX - minX) * fraction

            val activeEnd = (thumbX - handleW / 2f - gapPx).coerceAtLeast(0f)
            if (activeEnd > 2.dp.toPx()) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, midY - trackH / 2f),
                    size = Size(activeEnd, trackH),
                    cornerRadius = CornerRadius(trackR, trackR),
                )
            }

            val inactiveStart = (thumbX + handleW / 2f + gapPx).coerceAtMost(size.width)
            if (size.width - inactiveStart > 2.dp.toPx()) {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(inactiveStart, midY - trackH / 2f),
                    size = Size(size.width - inactiveStart, trackH),
                    cornerRadius = CornerRadius(trackR, trackR),
                )
            }

            drawRoundRect(
                color = activeColor,
                topLeft = Offset(thumbX - handleW / 2f, midY - handleH / 2f),
                size = Size(handleW, handleH),
                cornerRadius = CornerRadius(handleW / 2f, handleW / 2f),
            )
        }
    }
}

@Composable
private fun RoundnessIcon(tint: Color) {
    Canvas(modifier = Modifier.size(15.dp)) {
        val stroke = 1.6.dp.toPx()
        val r = 4.dp.toPx()
        val dottedPath = Path().apply {
            moveTo(size.width * 0.52f, stroke / 2f)
            lineTo(stroke / 2f, stroke / 2f)
            lineTo(stroke / 2f, size.height - stroke / 2f)
            lineTo(size.width - stroke / 2f, size.height - stroke / 2f)
            lineTo(size.width - stroke / 2f, size.height * 0.48f)
        }
        drawPath(
            path = dottedPath,
            color = tint.copy(alpha = 0.9f),
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.8.dp.toPx(), 2.4.dp.toPx()), 0f),
            ),
        )
        val arcPath = Path().apply {
            moveTo(size.width * 0.52f, stroke / 2f)
            lineTo(size.width - stroke / 2f - r, stroke / 2f)
            arcTo(
                rect = Rect(
                    left = size.width - stroke / 2f - r * 2f,
                    top = stroke / 2f,
                    right = size.width - stroke / 2f,
                    bottom = stroke / 2f + r * 2f,
                ),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            lineTo(size.width - stroke / 2f, size.height * 0.48f)
        }
        drawPath(
            path = arcPath,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun OpticalSizeIcon(tint: Color) {
    Canvas(modifier = Modifier.size(15.dp)) {
        val stroke = 1.6.dp.toPx()
        val smallTop = size.height * 0.44f
        drawLine(
            color = tint,
            start = Offset(1.dp.toPx(), smallTop),
            end = Offset(6.dp.toPx(), smallTop),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(3.5.dp.toPx(), smallTop),
            end = Offset(3.5.dp.toPx(), size.height - 1.5.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        val bigTop = 2.dp.toPx()
        drawLine(
            color = tint,
            start = Offset(7.dp.toPx(), bigTop),
            end = Offset(size.width - 1.dp.toPx(), bigTop),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(10.5.dp.toPx(), bigTop),
            end = Offset(10.5.dp.toPx(), size.height - 1.5.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
