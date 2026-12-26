package com.usic.player.ui.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.usic.player.R
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.theme.LocalUsicTokens

@Composable
fun PlaylistModal(
    playlist: Playlist,
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    likedTrackIds: Set<String>,
    accent: Color,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: () -> Unit,
    onToggleLike: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalUsicTokens.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(if (tokens.isLight) Color(0xFFF8F8FA) else Color(0xFF14141A))
                .border(1.dp, tokens.cardBorder, RoundedCornerShape(24.dp))
                .padding(16.dp)
                .testTag("playlist_modal"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ArtworkCard(
                    artworkUrl = playlist.artworkUrl,
                    accentHex = playlist.accent,
                    accentSecondaryHex = playlist.accentSecondary,
                    title = playlist.name,
                    iconSize = 34.dp,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = playlist.source.uppercase(),
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = playlist.name,
                        color = tokens.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (playlist.description.isNotBlank()) {
                        Text(
                            text = playlist.description,
                            color = tokens.textMuted,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("pl_modal_close"),
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.cd_close), tint = tokens.text)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${tracks.size} ${if (tracks.size == 1) "track" else "tracks"}",
                    color = tokens.textMuted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Button(
                    onClick = {
                        onPlayAll()
                        onDismiss()
                    },
                    enabled = tracks.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.textOnAccent),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pl_modal_play_all"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play All", fontWeight = FontWeight.Bold)
                }
            }

            if (tracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("This playlist is empty.", color = tokens.textMuted, fontSize = 13.5.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(tracks, key = { idx, t -> "pm_${idx}_${t.id}" }) { idx, track ->
                        TrackRowItem(
                            track = track,
                            isActive = currentTrackId == track.id,
                            isPlaying = isPlaying,
                            isLiked = track.id in likedTrackIds,
                            accent = accent,
                            rank = idx + 1,
                            onClick = { onPlayTrack(track, tracks) },
                            onToggleLike = { onToggleLike(track.id) },
                        )
                    }
                }
            }
        }
    }
}
