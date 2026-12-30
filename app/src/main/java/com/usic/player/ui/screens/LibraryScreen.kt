package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.ytm.YtmAuthStatus
import com.usic.player.model.LibTab
import com.usic.player.model.Playlist
import com.usic.player.model.Track
import com.usic.player.model.formatBytes
import com.usic.player.ui.components.ArtworkCard
import com.usic.player.ui.components.PlaylistMosaicArtwork
import com.usic.player.ui.components.TrackRowItem
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.components.UtQuickTween
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalAlloFontFamily
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.viewmodel.UsicUiState

private val LIB_TABS = listOf(
    LibTab.SONGS to "Songs",
    LibTab.PLAYLISTS to "Playlists",
    LibTab.ARTISTS to "Artists",
    LibTab.ALBUMS to "Albums",
    LibTab.LIKED to "Liked",
    LibTab.LOCAL to "Local",
    LibTab.HISTORY to "History",
    LibTab.DOWNLOADS to "Downloads",
)

@Composable
fun LibraryScreen(
    uiState: UsicUiState,
    accent: Color,
    onSelectTab: (LibTab) -> Unit,
    onImportAudio: () -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onToggleLike: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onAddTrackToPlaylist: (String, String) -> Unit,
    onDeleteLocalTrack: (String) -> Unit,
    onSignInYtm: () -> Unit,
    onSyncYtmLibrary: () -> Unit,
    onOpenYtmBrowse: (String) -> Unit,
    onOpenArtist: (String, String, String?) -> Unit = { id, _, _ -> onOpenYtmBrowse(id) },
    onScrollDirectionChanged: (Boolean) -> Unit,
    onImportPlaylist: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    var showCreateForm by remember { mutableStateOf(false) }
    var newPlName by remember { mutableStateOf("") }
    var newPlDesc by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            onScrollDirectionChanged(true)
        } else {
            kotlinx.coroutines.delay(220L)
            onScrollDirectionChanged(false)
        }
    }

    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
    val pinnedSet = remember(uiState.store.speedDialIds) { uiState.store.speedDialIds.toSet() }
    val likedTracks = remember(uiState.allTracks, likedSet) { uiState.allTracks.filter { it.id in likedSet } }

    val artistGroups = remember(uiState.allTracks) {
        uiState.allTracks.groupBy { it.artist }.entries.toList().sortedByDescending { it.value.size }
    }
    val albumGroups = remember(uiState.allTracks) {
        uiState.allTracks.groupBy { it.album }.entries.toList().sortedByDescending { it.value.size }
    }
    val trackById = remember(uiState.allTracks) { uiState.allTracks.associateBy { it.id } }
    val isAuthenticated = uiState.ytmAuthStatus is YtmAuthStatus.Authenticated
    val ownerName = when (val auth = uiState.ytmAuthStatus) {
        is YtmAuthStatus.Authenticated -> auth.account.displayName
        else -> null
    }
    val likedPlaylistOnly = remember(uiState.smartPlaylists, isAuthenticated) {
        if (isAuthenticated) uiState.smartPlaylists.filter { it.id == "smart-liked" } else emptyList()
    }
    val ownPlaylists = remember(uiState.ytmLibrary.playlists, uiState.store.playlists, isAuthenticated) {
        if (isAuthenticated) {
            (uiState.ytmLibrary.playlists + uiState.store.playlists)
                .filter { pl ->
                    pl.source == "local" || pl.source.startsWith("youtube:PL") || pl.source.startsWith("youtube:VL")
                }
                .distinctBy { it.id }
        } else {
            emptyList()
        }
    }
    val likedPlaylistRows = remember(likedPlaylistOnly) { likedPlaylistOnly.chunked(3) }
    val ownPlaylistRows = remember(ownPlaylists) { ownPlaylists.chunked(3) }
    val subscribedArtists = remember(uiState.ytmLibrary.artists, isAuthenticated) {
        if (isAuthenticated) uiState.ytmLibrary.artists else emptyList()
    }
    val bookmarkedArtists = uiState.store.bookmarkedArtists
    val ytmArtistRows = remember(subscribedArtists) { subscribedArtists.chunked(2) }
    val bookmarkedArtistRows = remember(bookmarkedArtists) { bookmarkedArtists.chunked(2) }
    val ytmAlbumRows = remember(uiState.ytmLibrary.albums) { uiState.ytmLibrary.albums.chunked(2) }
    val albumGroupRows = remember(albumGroups) { albumGroups.chunked(2) }
    val isDedicatedSidebarPage = uiState.libraryTab == LibTab.PLAYLISTS || uiState.libraryTab == LibTab.ARTISTS

    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp
    val countSubtitle = when (uiState.libraryTab) {
        LibTab.SONGS -> "${uiState.allTracks.size} songs"
        LibTab.PLAYLISTS -> if (isAuthenticated) "${likedPlaylistOnly.size + ownPlaylists.size} playlists" else "0 playlists"
        LibTab.ARTISTS -> "${bookmarkedArtists.size + subscribedArtists.size} saved"
        LibTab.ALBUMS -> "${albumGroups.size} albums"
        LibTab.LIKED -> "${likedTracks.size} liked"
        LibTab.LOCAL -> "${uiState.store.localTracks.size} local · ${formatBytes(uiState.localAudioBytes)}"
        LibTab.HISTORY -> "${uiState.store.playHistory.size} played"
        LibTab.DOWNLOADS -> "${uiState.downloads.downloadedTracks.size} downloaded"
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("library_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Right-aligned header + subtitle
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                AnimatedContent(
                    targetState = when (uiState.libraryTab) {
                        LibTab.PLAYLISTS -> "Playlists"
                        LibTab.ARTISTS -> "Artists"
                        else -> "Library"
                    },
                    transitionSpec = {
                        (fadeIn(UtQuickTween) + slideInVertically { it / 3 }) togetherWith
                            (fadeOut(tween(140)) + slideOutVertically { -it / 3 })
                    },
                    label = "lib_header",
                ) { title ->
                    Text(
                        text = title,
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
                AnimatedContent(
                    targetState = countSubtitle,
                    transitionSpec = { fadeIn(UtQuickTween) togetherWith fadeOut(tween(140)) },
                    label = "lib_subtitle",
                ) { sub ->
                    Text(
                        text = sub,
                        color = tokens.textMuted,
                        fontSize = 12.5.sp,
                    )
                }
            }
        }

        // Action row: Import + New playlist (hide Import on Playlists & Artists pages)
        if (uiState.libraryTab != LibTab.ARTISTS) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (uiState.libraryTab != LibTab.PLAYLISTS) {
                        OutlinedButton(
                            onClick = onImportAudio,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_audio_button"),
                        ) {
                            Icon(Icons.Rounded.UploadFile, null, tint = tokens.text, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import", color = tokens.text, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (isAuthenticated || uiState.libraryTab != LibTab.PLAYLISTS) {
                        Button(
                            onClick = { showCreateForm = !showCreateForm },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = tokens.textOnAccent,
                            ),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("new_playlist_button"),
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New playlist", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Playlist file import (M3U / M3U8 / plain text) — shown in Library or signed-in Playlists
        if (uiState.libraryTab != LibTab.ARTISTS && (isAuthenticated || uiState.libraryTab != LibTab.PLAYLISTS)) {
            item {
                OutlinedButton(
                    onClick = onImportPlaylist,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("import_playlist_button"),
                ) {
                    Icon(Icons.Rounded.UploadFile, null, tint = tokens.text, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Import playlist file (.m3u / .txt)",
                        color = tokens.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Compact YouTube Music sync / connect strip
        item {
            when (val status = uiState.ytmAuthStatus) {
                is YtmAuthStatus.Authenticated -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF10B981).copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                            .clickable(enabled = !uiState.ytmLibrarySyncing) { onSyncYtmLibrary() }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("library_ytm_sync"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YouTube Music · ${status.account.displayName}",
                                color = tokens.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (uiState.ytmLibrarySyncing) "Syncing library…"
                                else "${uiState.ytmLibrary.playlists.size} playlists · ${uiState.ytmLibrary.likedSongs.size} liked · Tap to sync",
                                color = tokens.textMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Icon(Icons.Rounded.Sync, "Sync YouTube Music", tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
                is YtmAuthStatus.Expired -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .clickable { onSignInYtm() }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("library_ytm_reauth"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(18.dp))
                        Text(
                            text = "YouTube Music session expired · Tap to sign in again",
                            color = tokens.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Transparent)
                            .border(1.dp, tokens.text.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                            .clickable { onSignInYtm() }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("library_ytm_connect"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Connect YouTube Music to sync playlists & liked songs",
                            color = tokens.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Inline Create Playlist form with smooth expand/collapse
        item {
            AnimatedVisibility(
                visible = showCreateForm,
                enter = expandVertically(tween(260, easing = UtEasing)) + fadeIn(tween(220, easing = UtEasing)),
                exit = shrinkVertically(tween(200, easing = UtEasing)) + fadeOut(tween(160, easing = UtEasing)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.text.copy(alpha = 0.05f))
                        .border(1.dp, tokens.text.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Create playlist",
                        color = tokens.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = newPlName,
                        onValueChange = { newPlName = it },
                        placeholder = { Text("Playlist name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = tokens.outline,
                            focusedTextColor = tokens.text,
                            unfocusedTextColor = tokens.text,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("playlist_name_input"),
                    )
                    OutlinedTextField(
                        value = newPlDesc,
                        onValueChange = { newPlDesc = it },
                        placeholder = { Text("Description (optional)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = tokens.outline,
                            focusedTextColor = tokens.text,
                            unfocusedTextColor = tokens.text,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(
                            onClick = { showCreateForm = false },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Cancel", color = tokens.textMuted)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (newPlName.isNotBlank()) {
                                    onCreatePlaylist(newPlName, newPlDesc)
                                    newPlName = ""
                                    newPlDesc = ""
                                    showCreateForm = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.textOnAccent),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("confirm_create_playlist_button"),
                        ) {
                            Text("Create")
                        }
                    }
                }
            }
        }

        // Underline sub-tabs (hidden on dedicated Playlists and Artists sidebar pages)
        if (!isDedicatedSidebarPage) {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(LIB_TABS, key = { it.first.name }) { (tab, label) ->
                        val active = uiState.libraryTab == tab
                        val labelColor by animateColorAsState(
                            targetValue = if (active) tokens.text else tokens.textMuted,
                            animationSpec = UtColorTween,
                            label = "lib_tab_color_${tab.name}",
                        )
                        val barColor by animateColorAsState(
                            targetValue = if (active) accent else Color.Transparent,
                            animationSpec = UtColorTween,
                            label = "lib_tab_bar_${tab.name}",
                        )
                        val barWidth by animateDpAsState(
                            targetValue = if (active) 28.dp else 0.dp,
                            animationSpec = tween(220, easing = UtEasing),
                            label = "lib_tab_w_${tab.name}",
                        )
                        Column(
                            modifier = Modifier
                                .tapScale(pressedScale = 0.90f)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSelectTab(tab) }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .testTag("lib_tab_${tab.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = label,
                                color = labelColor,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(barWidth)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(barColor),
                            )
                        }
                    }
                }
            }
        }

        when (uiState.libraryTab) {
            LibTab.SONGS -> {
                if (uiState.allTracks.isEmpty()) {
                    item { EmptyLibState("No songs loaded yet. Import local files or check your connection.") }
                } else {
                    items(uiState.allTracks, key = { "lib_${it.id}" }, contentType = { "track_row" }) { track ->
                        TrackRowItem(
                            track = track,
                            isActive = uiState.currentTrack?.id == track.id,
                            isPlaying = uiState.isPlaying,
                            isLiked = track.id in likedSet,
                            isPinned = track.id in pinnedSet,
                            accent = accent,
                            showPinAction = true,
                            userPlaylists = uiState.store.playlists,
                            onClick = { onPlayTrack(track, uiState.allTracks) },
                            onToggleLike = { onToggleLike(track.id) },
                            onTogglePin = { onTogglePin(track.id) },
                            onAddToPlaylist = { plId -> onAddTrackToPlaylist(plId, track.id) },
                            onDeleteLocal = if (track.isLocal) ({ onDeleteLocalTrack(track.id) }) else null,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            LibTab.PLAYLISTS -> {
                if (!isAuthenticated) {
                    item { EmptyLibState("Sign in to see your liked songs and playlists.") }
                } else {
                    if (likedPlaylistOnly.isNotEmpty()) {
                        item {
                            Text(
                                text = "Liked",
                                color = tokens.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        items(likedPlaylistRows, key = { row -> "likedpl_${row.joinToString("_") { it.id }}" }, contentType = { "pl_row" }) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().animateItem(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEach { pl ->
                                    val mosaicUrls = remember(pl.tracks, pl.trackIds, trackById) {
                                        val resolved = if (pl.tracks.isNotEmpty()) pl.tracks else pl.trackIds.mapNotNull { trackById[it] }
                                        resolved.mapNotNull { it.artworkUrl }.distinct().take(4)
                                    }
                                    LibraryPlaylistCard(
                                        playlist = pl,
                                        artworkUrls = mosaicUrls,
                                        ownerLabel = ownerName,
                                        onOpen = { onOpenPlaylist(pl) },
                                        onPlay = { onPlayPlaylist(pl) },
                                        onDelete = null,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    if (ownPlaylists.isNotEmpty()) {
                        item {
                            Text(
                                text = "Your playlists",
                                color = tokens.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        items(ownPlaylistRows, key = { row -> "pl_${row.joinToString("_") { it.id }}" }, contentType = { "pl_row" }) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().animateItem(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEach { pl ->
                                    val mosaicUrls = remember(pl.tracks, pl.trackIds, trackById) {
                                        val resolved = if (pl.tracks.isNotEmpty()) pl.tracks else pl.trackIds.mapNotNull { trackById[it] }
                                        resolved.mapNotNull { it.artworkUrl }.distinct().take(4)
                                    }
                                    LibraryPlaylistCard(
                                        playlist = pl,
                                        artworkUrls = mosaicUrls,
                                        ownerLabel = ownerName,
                                        onOpen = { onOpenPlaylist(pl) },
                                        onPlay = { onPlayPlaylist(pl) },
                                        onDelete = if (pl.source == "local") ({ onDeletePlaylist(pl.id) }) else null,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    if (likedPlaylistOnly.isEmpty() && ownPlaylists.isEmpty()) {
                        item { EmptyLibState("No playlists yet. Tap New playlist to create one.") }
                    }
                }
            }

            LibTab.ARTISTS -> {
                if (bookmarkedArtists.isNotEmpty()) {
                    item {
                        Text(
                            text = "Bookmarked artists",
                            color = tokens.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(bookmarkedArtistRows, key = { row -> "bmar_${row.joinToString("_") { it.id }}" }, contentType = { "artist_row" }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { artist ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .tapScale(pressedScale = 0.92f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Transparent)
                                        .clickable { onOpenArtist(artist.id, artist.name, artist.artworkUrl) }
                                        .padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ArtworkCard(
                                        artworkUrl = artist.artworkUrl,
                                        accentHex = "#fa2d48",
                                        accentSecondaryHex = "#6366f1",
                                        title = artist.name,
                                        modifier = Modifier.size(84.dp).clip(CircleShape),
                                    )
                                    Text(
                                        text = artist.name,
                                        color = tokens.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Bookmarked",
                                        color = tokens.textMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (!isAuthenticated && bookmarkedArtists.isEmpty()) {
                    item { EmptyLibState("Bookmark artists or sign in to see your saved artists.") }
                } else if (subscribedArtists.isEmpty() && bookmarkedArtists.isEmpty()) {
                    item { EmptyLibState("No saved artists yet.") }
                } else if (subscribedArtists.isNotEmpty()) {
                    item {
                        Text(
                            text = "Subscribed artists",
                            color = tokens.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(ytmArtistRows, key = { row -> "ytmar_${row.joinToString("_") { it.browseId }}" }, contentType = { "artist_row" }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { artist ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .tapScale(pressedScale = 0.92f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Transparent)
                                        .clickable { onOpenArtist(artist.browseId, artist.name, artist.artworkUrl) }
                                        .padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ArtworkCard(
                                        artworkUrl = artist.artworkUrl,
                                        accentHex = "#fa2d48",
                                        accentSecondaryHex = "#6366f1",
                                        title = artist.name,
                                        modifier = Modifier.size(84.dp).clip(CircleShape),
                                    )
                                    Text(
                                        text = artist.name,
                                        color = tokens.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = artist.subtitle.ifBlank { "Subscribed" },
                                        color = tokens.textMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            LibTab.ALBUMS -> {
                if (uiState.ytmLibrary.albums.isNotEmpty()) {
                    item {
                        Text(
                            text = "YouTube Music Albums",
                            color = tokens.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(ytmAlbumRows, key = { row -> "ytmal_${row.joinToString("_") { it.browseId }}" }, contentType = { "album_row" }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { album ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Transparent)
                                        .clickable { onOpenYtmBrowse(album.browseId) }
                                        .padding(horizontal = 2.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ArtworkCard(
                                        artworkUrl = album.artworkUrl,
                                        accentHex = "#38bdf8",
                                        accentSecondaryHex = "#6366f1",
                                        title = album.title,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)),
                                    )
                                    Text(
                                        text = album.title,
                                        color = tokens.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = album.artist.ifBlank { "YouTube Music" },
                                        color = tokens.textMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (albumGroups.isEmpty() && uiState.ytmLibrary.albums.isEmpty()) {
                    item { EmptyLibState("No albums in your library yet.") }
                } else if (albumGroups.isNotEmpty()) {
                    items(albumGroupRows, key = { row -> "al_${row.joinToString("_") { it.key }}" }, contentType = { "album_row" }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { (album, tracks) ->
                                val rep = tracks.first()
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Transparent)
                                        .clickable { onPlayTrack(rep, tracks) }
                                        .padding(horizontal = 2.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ArtworkCard(
                                        artworkUrl = rep.artworkUrl,
                                        accentHex = rep.accent,
                                        accentSecondaryHex = rep.accentSecondary,
                                        title = album,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                    Text(
                                        text = album,
                                        color = tokens.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = rep.artist,
                                        color = tokens.textMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            LibTab.LIKED -> {
                if (likedTracks.isEmpty()) {
                    item { EmptyLibState("Songs you like will show up here.") }
                } else {
                    items(likedTracks, key = { "lk_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isActive = uiState.currentTrack?.id == track.id,
                            isPlaying = uiState.isPlaying,
                            isLiked = true,
                            isPinned = track.id in pinnedSet,
                            accent = accent,
                            showPinAction = true,
                            userPlaylists = uiState.store.playlists,
                            onClick = { onPlayTrack(track, likedTracks) },
                            onToggleLike = { onToggleLike(track.id) },
                            onTogglePin = { onTogglePin(track.id) },
                            onAddToPlaylist = { plId -> onAddTrackToPlaylist(plId, track.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            LibTab.LOCAL -> {
                if (uiState.store.localTracks.isEmpty()) {
                    item { EmptyLibState("No local audio files imported yet. Tap Import to add MP3, FLAC, or WAV files from your device.") }
                } else {
                    items(uiState.store.localTracks, key = { "loc_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isActive = uiState.currentTrack?.id == track.id,
                            isPlaying = uiState.isPlaying,
                            isLiked = track.id in likedSet,
                            isPinned = track.id in pinnedSet,
                            accent = accent,
                            subtitleExtra = formatBytes(track.sizeBytes),
                            showPinAction = true,
                            userPlaylists = uiState.store.playlists,
                            onClick = { onPlayTrack(track, uiState.store.localTracks) },
                            onToggleLike = { onToggleLike(track.id) },
                            onTogglePin = { onTogglePin(track.id) },
                            onAddToPlaylist = { plId -> onAddTrackToPlaylist(plId, track.id) },
                            onDeleteLocal = { onDeleteLocalTrack(track.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            LibTab.HISTORY -> {
                val historyTracks = uiState.store.playHistory.map { it.track }
                if (historyTracks.isEmpty()) {
                    item { EmptyLibState("Songs you play will appear in your history.") }
                } else {
                    items(uiState.store.playHistory.size, key = { idx -> "hist_${idx}_${uiState.store.playHistory[idx].track.id}" }) { idx ->
                        val track = uiState.store.playHistory[idx].track
                        TrackRowItem(
                            track = track,
                            isActive = uiState.currentTrack?.id == track.id,
                            isPlaying = uiState.isPlaying,
                            isLiked = track.id in likedSet,
                            isPinned = track.id in pinnedSet,
                            accent = accent,
                            showPinAction = true,
                            userPlaylists = uiState.store.playlists,
                            onClick = { onPlayTrack(track, historyTracks) },
                            onToggleLike = { onToggleLike(track.id) },
                            onTogglePin = { onTogglePin(track.id) },
                            onAddToPlaylist = { plId -> onAddTrackToPlaylist(plId, track.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            LibTab.DOWNLOADS -> {
                val downloaded = uiState.downloads.downloadedTracks
                if (downloaded.isEmpty() && uiState.downloads.queue.isEmpty() && uiState.downloads.activeTitle == null) {
                    item { EmptyLibState("No offline downloads yet. Download songs to listen without internet.") }
                } else {
                    val activeTitle = uiState.downloads.activeTitle
                    if (!activeTitle.isNullOrBlank()) {
                        item {
                            Text(
                                text = "Downloading: $activeTitle (${(uiState.downloads.progress * 100).toInt()}%)",
                                color = accent,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    items(downloaded, key = { "dl_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isActive = uiState.currentTrack?.id == track.id,
                            isPlaying = uiState.isPlaying,
                            isLiked = track.id in likedSet,
                            isPinned = track.id in pinnedSet,
                            accent = accent,
                            showPinAction = true,
                            userPlaylists = uiState.store.playlists,
                            onClick = { onPlayTrack(track, downloaded) },
                            onToggleLike = { onToggleLike(track.id) },
                            onTogglePin = { onTogglePin(track.id) },
                            onAddToPlaylist = { plId -> onAddTrackToPlaylist(plId, track.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryPlaylistCard(
    playlist: Playlist,
    artworkUrls: List<String>,
    ownerLabel: String?,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    var showMenu by remember { mutableStateOf(false) }
    val count = playlist.itemCount ?: playlist.tracks.size.takeIf { it > 0 } ?: playlist.trackIds.size
    val subtitle = remember(playlist.source, playlist.description, ownerLabel, count) {
        when {
            playlist.source == "local" && !ownerLabel.isNullOrBlank() -> ownerLabel
            playlist.description.isNotBlank() -> playlist.description
            else -> "$count ${if (count == 1) "song" else "songs"}"
        }
    }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .tapScale(pressedScale = 0.93f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Transparent)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = { showMenu = true },
                )
                .padding(bottom = 8.dp)
                .testTag("playlist_grid_card_${playlist.id}"),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            PlaylistMosaicArtwork(
                artworkUrls = artworkUrls,
                fallbackArtworkUrl = playlist.artworkUrl,
                accentHex = playlist.accent,
                accentSecondaryHex = playlist.accentSecondary,
                title = playlist.name,
                iconSize = 28.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp)),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = playlist.name,
                    color = tokens.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = tokens.textMuted.copy(alpha = 0.78f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
        ) {
            DropdownMenuItem(
                text = { Text("Play playlist") },
                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                onClick = {
                    showMenu = false
                    onPlay()
                },
            )
            if (onDelete != null) {
                DropdownMenuItem(
                    text = { Text("Delete playlist", color = Color(0xFFFCA5A5)) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFFCA5A5)) },
                    onClick = {
                        showMenu = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("delete_pl_${playlist.id}"),
                )
            }
        }
    }
}

@Composable
private fun EmptyLibState(message: String) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 42.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = tokens.textMuted.copy(alpha = 0.6f),
            modifier = Modifier.size(36.dp),
        )
        Text(
            text = message,
            color = tokens.textMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
        )
    }
}
