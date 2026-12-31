package com.usic.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.theme.LocalUsicTokens

@Composable
fun shimmerBrush(accent: Color = Color.White): Brush {
    val tokens = LocalUsicTokens.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1100f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_x",
    )
    val base = if (tokens.isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.07f)
    val peak = if (tokens.isLight) Color.Black.copy(alpha = 0.13f) else accent.copy(alpha = 0.14f).compositeOverSafe(Color.White.copy(alpha = 0.14f))
    return Brush.linearGradient(
        colors = listOf(base, peak, base),
        start = Offset(translate - 320f, 0f),
        end = Offset(translate, 240f),
    )
}

private fun Color.compositeOverSafe(background: Color): Color {
    val a = alpha + background.alpha * (1f - alpha)
    if (a <= 0f) return Color.Transparent
    return Color(
        red = (red * alpha + background.red * background.alpha * (1f - alpha)) / a,
        green = (green * alpha + background.green * background.alpha * (1f - alpha)) / a,
        blue = (blue * alpha + background.blue * background.alpha * (1f - alpha)) / a,
        alpha = a.coerceIn(0f, 1f),
    )
}

@Composable
fun HomeLoadingSkeleton(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val brush = shimmerBrush(accent)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("home_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Quick picks shimmer heading + 4 song rows
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(brush),
            )
            repeat(4) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(brush),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(brush),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
                                .height(11.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(brush),
                        )
                    }
                }
            }
        }

        // Hero discover shimmer cards row
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .width(164.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(brush),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(168.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(brush),
                    )
                }
            }
        }
    }
}

@Composable
fun SearchLoadingSkeleton(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val brush = shimmerBrush(accent)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("search_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(124.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(brush),
        )
        repeat(6) { idx ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(brush),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.72f else 0.56f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(brush),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.44f else 0.36f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(brush),
                    )
                }
            }
        }
    }
}

@Composable
fun ArtistLoadingSkeleton(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val brush = shimmerBrush(accent)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .testTag("artist_loading_skeleton"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            modifier = Modifier
                .size(128.dp)
                .clip(CircleShape)
                .background(brush),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(180.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(brush),
            )
            Box(
                modifier = Modifier
                    .width(110.dp)
                    .height(13.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(brush),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(110.dp)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(brush),
            )
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(brush),
            )
        }
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(5) { idx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(brush),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (idx % 2 == 0) 0.70f else 0.54f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(brush),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.38f)
                                .height(11.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(brush),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadedBadge(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(0.6.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(5.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.DownloadDone,
            contentDescription = "Downloaded offline",
            tint = accent,
            modifier = Modifier.size(11.dp),
        )
    }
}

@Composable
fun ExplicitBadge(
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    Box(
        modifier = modifier
            .size(14.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(tokens.textMuted.copy(alpha = 0.28f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "E",
            color = tokens.text,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 9.sp,
        )
    }
}

@Composable
fun TrackMetaLine(
    artist: String,
    year: Int? = null,
    extra: String? = null,
    isExplicit: Boolean = false,
    isDownloaded: Boolean = false,
    accent: Color,
    fontSize: androidx.compose.ui.unit.TextUnit = 12.sp,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val text = remember(artist, year, extra) {
        buildList {
            if (artist.isNotBlank()) add(artist)
            val cleanYear = year?.takeIf { it > 0 }?.toString().orEmpty()
            if (cleanYear.isNotEmpty() && (extra.isNullOrBlank() || !extra.contains(cleanYear))) {
                add(cleanYear)
            }
            if (!extra.isNullOrBlank()) add(extra)
        }.joinToString(" · ")
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (isDownloaded) {
            DownloadedBadge(accent = accent)
        }
        if (isExplicit) {
            ExplicitBadge()
        }
        Text(
            text = text,
            color = tokens.textMuted,
            fontSize = fontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TrackOverflowMenuButton(
    track: Track,
    isLiked: Boolean,
    isPinned: Boolean = false,
    isDownloaded: Boolean = false,
    accent: Color,
    userPlaylists: List<Playlist> = emptyList(),
    onPlayNow: () -> Unit,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onToggleLike: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    onAddToPlaylist: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    iconTint: Color? = null,
    testTag: String = "track_menu_${track.id}",
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    var menuOpen by remember(track.id) { mutableStateOf(false) }
    var showPlaylistPicker by remember(track.id) { mutableStateOf(false) }
    val resolvedTint = iconTint ?: tokens.textMuted.copy(alpha = 0.90f)
    val glassContainer = if (tokens.isLight) Color.White.copy(alpha = 0.78f) else Color.Black.copy(alpha = 0.56f)
    val glassBorder = if (tokens.isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.20f)

    Box(modifier = modifier) {
        IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier.testTag(testTag),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More options for ${track.title}",
                tint = resolvedTint,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = glassContainer,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, glassBorder),
        ) {
            DropdownMenuItem(
                text = { Text("Play now", color = tokens.text) },
                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = tokens.text) },
                onClick = {
                    menuOpen = false
                    onPlayNow()
                },
            )
            if (onPlayNext != null) {
                DropdownMenuItem(
                    text = { Text("Play next", color = tokens.text) },
                    leadingIcon = { Icon(Icons.Rounded.SkipNext, null, tint = tokens.text) },
                    onClick = {
                        menuOpen = false
                        onPlayNext()
                    },
                )
            }
            if (onAddToQueue != null) {
                DropdownMenuItem(
                    text = { Text("Add to queue", color = tokens.text) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = tokens.text) },
                    onClick = {
                        menuOpen = false
                        onAddToQueue()
                    },
                )
            }
            HorizontalDivider(
                color = tokens.text.copy(alpha = 0.10f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
            DropdownMenuItem(
                text = { Text(if (isLiked) "Remove like" else "Like song", color = tokens.text) },
                leadingIcon = {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isLiked) accent else tokens.text,
                    )
                },
                onClick = {
                    menuOpen = false
                    onToggleLike()
                },
            )
            if (onTogglePin != null) {
                DropdownMenuItem(
                    text = { Text(if (isPinned) "Unpin from Speed dial" else "Pin to Speed dial", color = tokens.text) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = null,
                            tint = if (isPinned) accent else tokens.text,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onTogglePin()
                    },
                )
            }
            if (onAddToPlaylist != null) {
                DropdownMenuItem(
                    text = { Text("Add to playlist", color = tokens.text) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = tokens.text) },
                    onClick = {
                        menuOpen = false
                        showPlaylistPicker = true
                    },
                )
            }
            if (onGoToArtist != null && track.artist.isNotBlank() && !track.artist.equals("YouTube Music", true)) {
                DropdownMenuItem(
                    text = { Text("Go to artist", color = tokens.text) },
                    leadingIcon = { Icon(Icons.Rounded.Person, null, tint = tokens.text) },
                    onClick = {
                        menuOpen = false
                        onGoToArtist()
                    },
                )
            }
            if (onStartRadio != null && !track.youtubeVideoId.isNullOrBlank()) {
                DropdownMenuItem(
                    text = { Text("Start radio", color = tokens.text) },
                    leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = accent) },
                    onClick = {
                        menuOpen = false
                        onStartRadio()
                    },
                )
            }
            if ((onDownload != null && !isDownloaded) || (onRemoveDownload != null && isDownloaded)) {
                HorizontalDivider(
                    color = tokens.text.copy(alpha = 0.10f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                if (isDownloaded && onRemoveDownload != null) {
                    DropdownMenuItem(
                        text = { Text("Remove download", color = tokens.text) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = tokens.textMuted,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onRemoveDownload()
                        },
                    )
                } else if (!isDownloaded && onDownload != null && !track.youtubeVideoId.isNullOrBlank()) {
                    DropdownMenuItem(
                        text = { Text("Download offline", color = tokens.text) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = accent,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onDownload()
                        },
                    )
                }
            }
        }
    }

    if (showPlaylistPicker && onAddToPlaylist != null) {
        val editablePlaylists = remember(userPlaylists) {
            userPlaylists.filter {
                !it.id.startsWith("smart-") &&
                    !it.id.startsWith("ytm-") &&
                    !it.source.startsWith("youtube:")
            }
        }
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            containerColor = if (tokens.isLight) Color(0xFFF6F6F9) else Color(0xFF1A1B22),
            title = {
                Text(
                    text = "Add to playlist",
                    color = tokens.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                if (editablePlaylists.isEmpty()) {
                    Text(
                        text = "No custom playlists yet. Create one in Library or tap below to start a playlist with this song.",
                        color = tokens.textMuted,
                        fontSize = 13.5.sp,
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(editablePlaylists, key = { it.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onAddToPlaylist(pl.id, track.id)
                                        showPlaylistPicker = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ArtworkCard(
                                    artworkUrl = pl.artworkUrl,
                                    accentHex = pl.accent,
                                    accentSecondaryHex = pl.accentSecondary,
                                    title = pl.name,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        color = tokens.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${pl.trackIds.size} songs",
                                        color = tokens.textMuted,
                                        fontSize = 11.5.sp,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showPlaylistPicker = false }) {
                    Text("Cancel", color = tokens.textMuted)
                }
            },
            confirmButton = {
                if (onCreatePlaylistAndAdd != null && editablePlaylists.isEmpty()) {
                    TextButton(
                        onClick = {
                            onCreatePlaylistAndAdd("Favorites Mix", track)
                            showPlaylistPicker = false
                        },
                    ) {
                        Text("Create playlist", color = accent, fontWeight = FontWeight.Bold)
                    }
                }
            },
        )
    }
}
