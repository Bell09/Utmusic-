package com.usic.player.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.usic.player.data.ytm.YtmHomeChip
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.viewmodel.UsicUiState

/**
 * Home route entry point.
 *
 * The side navigation/rail and MainActivity scaffold intentionally remain unchanged. This
 * wrapper preserves the existing call site while the Home content itself is implemented in
 * [MetrolistHomeContent].
 */
@Composable
fun HomeScreen(
    uiState: UsicUiState,
    accent: Color,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onShuffleMix: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onViewAllPlaylists: () -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
    onRetryLoad: () -> Unit,
    onRetryYtmShelves: () -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit,
    onSelectHomeChip: (YtmHomeChip?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    MetrolistHomeContent(
        uiState = uiState,
        accent = accent,
        onPlayTrack = onPlayTrack,
        onToggleLike = onToggleLike,
        onTogglePin = onTogglePin,
        onShuffleMix = onShuffleMix,
        onOpenPlaylist = onOpenPlaylist,
        onPlayPlaylist = onPlayPlaylist,
        onViewAllPlaylists = onViewAllPlaylists,
        onOpenYtmBrowse = onOpenYtmBrowse,
        onRetryLoad = onRetryLoad,
        onRetryYtmShelves = onRetryYtmShelves,
        onScrollDirectionChanged = onScrollDirectionChanged,
        onSelectHomeChip = onSelectHomeChip,
        modifier = modifier,
    )
}
