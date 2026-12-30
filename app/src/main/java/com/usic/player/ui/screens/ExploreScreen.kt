package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmMoodCategory
import com.usic.player.model.ArtistSummary
import com.usic.player.model.MoodId
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ApiWarningBanner
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtQuickTween
import com.usic.player.ui.components.YtmShelfSection
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicUiState

private val EXPLORE_MOODS = listOf(
    MoodId.WORKOUT,
    MoodId.ENERGIZE,
    MoodId.FEEL_GOOD,
    MoodId.RELAX,
)
private val EXPLORE_MOOD_ROWS = EXPLORE_MOODS.chunked(2)

@Composable
fun ExploreScreen(
    uiState: UsicUiState,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
    onSelectYtmMood: (YtmMoodCategory) -> Unit,
    onClearYtmMood: () -> Unit,
    onRetryYtmShelves: () -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    var selectedLocalMood by remember { mutableStateOf<MoodId?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            onScrollDirectionChanged(true)
        } else {
            kotlinx.coroutines.delay(220L)
            onScrollDirectionChanged(false)
        }
    }

    val filteredTracks = remember(uiState.allTracks, selectedLocalMood) {
        val all = uiState.allTracks
        if (selectedLocalMood == null) all
        else all.filter { selectedLocalMood in it.moods }.ifEmpty { all }
    }
    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp
    val hasYtmMoods = uiState.ytmExplore.moodCategories.isNotEmpty()

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("explore_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = "Explore",
                    style = TextStyle(
                        color = tokens.textHeading,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 14f, alpha = 0.30f),
                    ),
                )
            }
        }

        // Real YouTube Music loading / error feedback
        if (uiState.ytmExploreLoading && uiState.ytmExplore.shelves.isEmpty() && !hasYtmMoods) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Loading YouTube Music Explore…",
                        color = tokens.textMuted,
                        fontSize = 13.sp,
                    )
                }
            }
        } else if (!uiState.ytmExplore.error.isNullOrBlank() && uiState.ytmExplore.shelves.isEmpty() && !hasYtmMoods) {
            item {
                ApiWarningBanner(
                    message = uiState.ytmExplore.error,
                    onRetry = onRetryYtmShelves,
                )
            }
        }

        // Real YouTube Music Moods & genres (from live FEmusic_explore)
        if (hasYtmMoods) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Moods & genres",
                            style = TextStyle(
                                color = tokens.text,
                                fontFamily = LocalAlloFontFamily.current,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                            ),
                        )
                        AnimatedVisibility(
                            visible = uiState.ytmSelectedMood != null,
                            enter = fadeIn(UtQuickTween) + scaleIn(initialScale = 0.85f),
                            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f),
                        ) {
                            TextButton(
                                onClick = onClearYtmMood,
                                modifier = Modifier.testTag("clear_mood_filter"),
                            ) {
                                Text("Clear", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    val columns = remember(uiState.ytmExplore.moodCategories) {
                        uiState.ytmExplore.moodCategories.chunked(3)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(
                            items = columns,
                            key = { idx, _ -> "ytm_mood_col_$idx" },
                            contentType = { _, _ -> "ytm_mood_col" },
                        ) { _, col ->
                            Column(
                                modifier = Modifier.width(164.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                col.forEach { category ->
                                    val moodColor = parseHexColor(category.colorHex)
                                    val active = uiState.ytmSelectedMood?.label == category.label
                                    val tileBg by animateColorAsState(
                                        targetValue = if (active) moodColor.copy(alpha = 0.16f) else Color.Transparent,
                                        animationSpec = UtColorTween,
                                        label = "ytm_mood_bg_${category.label}",
                                    )
                                    val tileBorder by animateColorAsState(
                                        targetValue = if (active) moodColor.copy(alpha = 0.65f) else tokens.text.copy(alpha = 0.10f),
                                        animationSpec = UtColorTween,
                                        label = "ytm_mood_border_${category.label}",
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tileBg)
                                            .border(1.dp, tileBorder, RoundedCornerShape(10.dp))
                                            .clickable { onSelectYtmMood(category) }
                                            .testTag("ytm_mood_${category.label.lowercase().replace(' ', '_')}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(5.dp)
                                                .height(48.dp)
                                                .background(moodColor),
                                        )
                                        Text(
                                            text = category.label,
                                            color = tokens.text,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Existing local filter tiles (honestly filtered against loaded catalog tracks)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Filter charts by mood",
                            style = TextStyle(
                                color = tokens.text,
                                fontFamily = LocalAlloFontFamily.current,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                            ),
                        )
                        AnimatedVisibility(
                            visible = selectedLocalMood != null,
                            enter = fadeIn(UtQuickTween) + scaleIn(initialScale = 0.85f),
                            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f),
                        ) {
                            TextButton(
                                onClick = { selectedLocalMood = null },
                                modifier = Modifier.testTag("clear_mood_filter"),
                            ) {
                                Text("Clear", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EXPLORE_MOOD_ROWS.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { mood ->
                                    val moodColor = parseHexColor(mood.colorHex)
                                    val active = selectedLocalMood == mood
                                    val tileBg by animateColorAsState(
                                        targetValue = if (active) moodColor.copy(alpha = 0.14f) else Color.Transparent,
                                        animationSpec = UtColorTween,
                                        label = "mood_bg_${mood.name}",
                                    )
                                    val tileBorder by animateColorAsState(
                                        targetValue = if (active) moodColor.copy(alpha = 0.6f) else tokens.text.copy(alpha = 0.10f),
                                        animationSpec = UtColorTween,
                                        label = "mood_border_${mood.name}",
                                    )
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tileBg)
                                            .border(1.dp, tileBorder, RoundedCornerShape(10.dp))
                                            .clickable {
                                                selectedLocalMood = if (active) null else mood
                                            }
                                            .testTag("mood_tile_${mood.name.lowercase()}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(5.dp)
                                                .height(52.dp)
                                                .background(moodColor),
                                        )
                                        Text(
                                            text = mood.label,
                                            color = tokens.text,
                                            fontSize = 14.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected YouTube Music Mood Shelves
        if (uiState.ytmSelectedMood != null) {
            if (uiState.ytmMoodLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = accent)
                    }
                }
            } else if (!uiState.ytmMoodError.isNullOrBlank()) {
                item {
                    ApiWarningBanner(
                        message = uiState.ytmMoodError,
                        onRetry = { onSelectYtmMood(uiState.ytmSelectedMood) },
                    )
                }
            } else {
                items(
                    items = uiState.ytmMoodShelves,
                    key = { "m_ytm_${it.id}" },
                    contentType = { "ytm_shelf" },
                ) { shelf ->
                    YtmShelfSection(
                        shelf = shelf,
                        currentTrackId = uiState.currentTrack?.id,
                        isPlaying = uiState.isPlaying,
                        likedSet = likedSet,
                        accent = accent,
                        onPlayTrack = onPlayTrack,
                        onToggleLike = onToggleLike,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenYtmBrowse = onOpenYtmBrowse,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

        // Real YouTube Music Explore shelves (from live FEmusic_explore)
        if (uiState.ytmExplore.shelves.isNotEmpty() && uiState.ytmSelectedMood == null) {
            items(
                items = uiState.ytmExplore.shelves,
                key = { "e_ytm_${it.id}" },
                contentType = { "ytm_shelf" },
            ) { shelf ->
                YtmShelfSection(
                    shelf = shelf,
                    currentTrackId = uiState.currentTrack?.id,
                    isPlaying = uiState.isPlaying,
                    likedSet = likedSet,
                    accent = accent,
                    onPlayTrack = onPlayTrack,
                    onToggleLike = onToggleLike,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenYtmBrowse = onOpenYtmBrowse,
                    modifier = Modifier.animateItem(),
                )
            }
        }

        // New releases horizontal shelf (from live YouTube Music catalog)
        if (filteredTracks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnimatedContent(
                        targetState = if (selectedLocalMood == null) "New releases" else "${selectedLocalMood!!.label} picks",
                        transitionSpec = {
                            (fadeIn(UtQuickTween) + slideInVertically { it / 3 }) togetherWith
                                (fadeOut(tween(140)) + slideOutVertically { -it / 3 })
                        },
                        label = "explore_releases_heading",
                    ) { heading ->
                        Text(
                            text = heading,
                            style = TextStyle(
                                color = tokens.text,
                                fontFamily = LocalAlloFontFamily.current,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                            ),
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(
                            items = filteredTracks.take(12),
                            key = { "nr_${it.id}" },
                            contentType = { "new_release" },
                        ) { track ->
                            val active = uiState.currentTrack?.id == track.id
                            Column(
                                modifier = Modifier
                                    .animateItem()
                                    .width(126.dp)
                                    .clickable { onPlayTrack(track, filteredTracks) }
                                    .testTag("new_release_${track.id}"),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                TrackArtwork(
                                    track = track,
                                    isPlaying = active && uiState.isPlaying,
                                    showEqBadge = true,
                                    iconSize = 28.dp,
                                    modifier = Modifier
                                        .size(126.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            if (active) 2.dp else 1.dp,
                                            if (active) accent else tokens.cardBorder,
                                            RoundedCornerShape(12.dp),
                                        ),
                                )
                                Text(
                                    text = track.title,
                                    color = if (active) accent else tokens.text,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist,
                                    color = tokens.textMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top charts ranked list
        if (filteredTracks.isNotEmpty()) {
            item {
                Text(
                    text = "Top charts",
                    style = TextStyle(
                        color = tokens.text,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                        shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                    ),
                )
            }
            itemsIndexed(
                items = filteredTracks.take(15),
                key = { _, t -> "chart_${t.id}" },
                contentType = { _, _ -> "chart_track" },
            ) { idx, track ->
                TrackRowItem(
                    track = track,
                    isActive = uiState.currentTrack?.id == track.id,
                    isPlaying = uiState.isPlaying,
                    isLiked = track.id in likedSet,
                    accent = accent,
                    rank = idx + 1,
                    subtitleExtra = track.genre,
                    onClick = { onPlayTrack(track, filteredTracks) },
                    onToggleLike = { onToggleLike(track.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        // Artists to discover
        if (uiState.subscribedArtists.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Artists to discover",
                        style = TextStyle(
                            color = tokens.text,
                            fontFamily = LocalAlloFontFamily.current,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                            shadow = headingGlowShadow(accent, isLight = tokens.isLight, blurRadius = 10f, alpha = 0.24f),
                        ),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(
                            items = uiState.subscribedArtists,
                            key = { it.id },
                            contentType = { "discover_artist" },
                        ) { artist ->
                            ArtistAvatarCard(
                                artist = artist,
                                onClick = { onOpenArtist(artist) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistAvatarCard(
    artist: ArtistSummary,
    onClick: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .width(86.dp)
            .clickable { onClick() }
            .testTag("discover_artist_${artist.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ArtworkCard(
            artworkUrl = artist.artworkUrl,
            accentHex = "#6366f1",
            accentSecondaryHex = "#ec4899",
            title = artist.name,
            iconSize = 26.dp,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .border(1.dp, tokens.cardBorder, CircleShape),
        )
        Text(
            text = artist.name,
            color = tokens.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
