package com.usic.player.ui.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmBrowseDetail
import com.usic.player.model.Track
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.ContainedExpressiveLoadingIndicator
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.theme.LocalUsicTokens

@Composable
fun YtmBrowseModal(
    detail: YtmBrowseDetail?,
    isLoading: Boolean,
    errorMessage: String?,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedTrackIds: Set<String>,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onToggleLike: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.86f)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xF5111118))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
            .padding(16.dp)
            .testTag("ytm_browse_modal"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = when (detail?.kind) {
                    "artist" -> "Artist"
                    "album" -> "Album"
                    else -> "YouTube Music"
                },
                color = tokens.textMuted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("ytm_browse_close"),
            ) {
                Icon(Icons.Rounded.Close, "Close", tint = Color.White)
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                ContainedExpressiveLoadingIndicator(
                    modifier = Modifier.size(48.dp),
                    color = accent,
                    containerColor = Color.White.copy(alpha = 0.10f),
                    contentDescription = "Loading YouTube Music",
                )
            }
            return@Column
        }

        if (!errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFFCA5A5),
                    fontSize = 13.sp,
                )
            }
            return@Column
        }

        if (detail == null) return@Column

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ArtworkCard(
                        artworkUrl = detail.artworkUrl,
                        accentHex = "#fa2d48",
                        accentSecondaryHex = "#4f46e5",
                        title = detail.title,
                        iconSize = 36.dp,
                        modifier = Modifier
                            .size(88.dp)
                            .clip(if (detail.kind == "artist") CircleShape else RoundedCornerShape(14.dp)),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = detail.title,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (detail.subtitle.isNotBlank()) {
                            Text(
                                text = detail.subtitle,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (detail.tracks.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { onPlayTrack(detail.tracks.first(), detail.tracks) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.textOnAccent),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.height(48.dp).testTag("ytm_browse_play_all"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play all", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (detail.albums.isNotEmpty()) {
                item {
                    Text(
                        text = "Albums",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(detail.albums, key = { it.browseId }) { album ->
                            Column(
                                modifier = Modifier
                                    .width(124.dp)
                                    .clickable { onOpenAlbum(album.browseId) },
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ArtworkCard(
                                    artworkUrl = album.artworkUrl,
                                    accentHex = "#6366f1",
                                    accentSecondaryHex = "#a855f7",
                                    title = album.title,
                                    modifier = Modifier
                                        .size(124.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                Text(
                                    text = album.title,
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (album.year.isNotBlank()) {
                                    Text(
                                        text = album.year,
                                        color = Color.White.copy(alpha = 0.6f),
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (detail.tracks.isNotEmpty()) {
                item {
                    Text(
                        text = "Songs (${detail.tracks.size})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(detail.tracks, key = { "ytmb_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isActive = currentTrackId == track.id,
                        isPlaying = isPlaying,
                        isLiked = track.id in likedTrackIds,
                        accent = accent,
                        subtitleExtra = "YouTube Music",
                        onClick = { onPlayTrack(track, detail.tracks) },
                        onToggleLike = { onToggleLike(track.id) },
                    )
                }
            } else if (detail.albums.isEmpty()) {
                item {
                    Text(
                        text = "No songs were returned for this item.",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
        }
    }
}
