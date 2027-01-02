package com.usic.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.ui.theme.LocalUsicTokens

@Composable
fun OfflineIndicator(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xE692400E))
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("offline_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = Color(0xFFFEF3C7),
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.offline_banner),
            color = Color(0xFFFEF3C7),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun ApiWarningBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x28EF4444))
            .border(1.dp, Color(0x55EF4444), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("api_warning_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = Color(0xFFFCA5A5),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = message,
            color = Color(0xFFFECACA),
            fontSize = 12.5.sp,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) {
            TextButton(
                onClick = onRetry,
                modifier = Modifier.testTag("api_warning_retry"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Retry",
                    color = Color(0xFFFECACA),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun TrackRowItem(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isPinned: Boolean = false,
    isDownloaded: Boolean = false,
    accent: Color,
    rank: Int? = null,
    subtitleExtra: String? = null,
    showPinAction: Boolean = false,
    userPlaylists: List<Playlist> = emptyList(),
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    onAddToPlaylist: ((String) -> Unit)? = null,
    onAddToPlaylistTrack: ((String, String) -> Unit)? = null,
    onCreatePlaylistAndAdd: ((String, Track) -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    onDeleteLocal: (() -> Unit)? = null,
    useOverflowMenu: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    var showPlaylistMenu by remember { mutableStateOf(false) }

    val rowBg by androidx.compose.animation.animateColorAsState(
        targetValue = if (isActive) accent.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = UtColorTween,
        label = "row_bg",
    )
    val rowBorder by androidx.compose.animation.animateColorAsState(
        targetValue = if (isActive) accent.copy(alpha = 0.35f) else Color.Transparent,
        animationSpec = UtColorTween,
        label = "row_border",
    )
    val titleColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (isActive) accent else tokens.text,
        animationSpec = UtColorTween,
        label = "row_title",
    )
    val rankColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (isActive) accent else tokens.textMuted,
        animationSpec = UtColorTween,
        label = "row_rank",
    )
    val pinTint by androidx.compose.animation.animateColorAsState(
        targetValue = if (isPinned) accent else tokens.textMuted,
        animationSpec = UtColorTween,
        label = "row_pin",
    )
    val likeTint by androidx.compose.animation.animateColorAsState(
        targetValue = if (isLiked) accent else tokens.textMuted,
        animationSpec = UtColorTween,
        label = "row_like",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (rank != null) {
            Text(
                text = "$rank",
                color = rankColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(20.dp),
            )
        }

        TrackArtwork(
            track = track,
            isPlaying = isActive && isPlaying,
            showEqBadge = true,
            iconSize = 18.dp,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(tokens.smallThumbnailCornerDp)),
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = titleColor,
                fontSize = 14.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TrackMetaLine(
                artist = track.artist,
                year = track.year,
                extra = subtitleExtra,
                isExplicit = track.isExplicit,
                isDownloaded = isDownloaded,
                accent = accent,
                fontSize = 12.sp,
            )
        }

        if (showPinAction && onTogglePin != null) {
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("pin_${track.id}"),
            ) {
                AnimatedContent(
                    targetState = isPinned,
                    transitionSpec = {
                        (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.7f, animationSpec = UtBounceSpring)) togetherWith
                            (fadeOut(UtQuickTween) + scaleOut(targetScale = 0.7f))
                    },
                    label = "pin_icon",
                ) { pinned ->
                    Icon(
                        imageVector = if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = stringResource(if (pinned) R.string.cd_unpin else R.string.cd_pin),
                        tint = pinTint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (onAddToPlaylist != null && userPlaylists.isNotEmpty()) {
            Box {
                IconButton(
                    onClick = { showPlaylistMenu = true },
                    modifier = Modifier.testTag("add_pl_${track.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = tokens.textMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = showPlaylistMenu,
                    onDismissRequest = { showPlaylistMenu = false },
                ) {
                    userPlaylists.forEach { pl ->
                        DropdownMenuItem(
                            text = { Text(pl.name) },
                            onClick = {
                                showPlaylistMenu = false
                                onAddToPlaylist(pl.id)
                            },
                        )
                    }
                }
            }
        }

        if (onDeleteLocal != null) {
            IconButton(
                onClick = onDeleteLocal,
                modifier = Modifier.testTag("delete_local_${track.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete local song",
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        if (useOverflowMenu) {
            TrackOverflowMenuButton(
                track = track,
                isLiked = isLiked,
                isPinned = isPinned,
                isDownloaded = isDownloaded,
                accent = accent,
                userPlaylists = userPlaylists,
                onPlayNow = onClick,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onToggleLike = onToggleLike,
                onTogglePin = onTogglePin,
                onAddToPlaylist = onAddToPlaylistTrack ?: onAddToPlaylist?.let { cb -> { plId, _ -> cb(plId) } },
                onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                onGoToArtist = onGoToArtist,
                onStartRadio = onStartRadio,
                onDownload = onDownload,
                onRemoveDownload = onRemoveDownload,
                testTag = "row_menu_${track.id}",
            )
        } else {
            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.testTag("like_${track.id}"),
            ) {
                AnimatedContent(
                    targetState = isLiked,
                    transitionSpec = {
                        (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.65f, animationSpec = UtBounceSpring)) togetherWith
                            (fadeOut(UtQuickTween) + scaleOut(targetScale = 0.65f))
                    },
                    label = "like_icon",
                ) { liked ->
                    Icon(
                        imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(if (liked) R.string.cd_unlike else R.string.cd_like),
                        tint = likeTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
