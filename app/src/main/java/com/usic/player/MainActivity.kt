package com.usic.player

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.usic.player.model.NavTab
import com.usic.player.model.RailSection
import com.usic.player.model.ThemeMode
import com.usic.player.ui.components.AmbientBackdrop
import com.usic.player.ui.components.ConnectScreen
import com.usic.player.ui.components.MiniPlayer
import com.usic.player.ui.components.NowPlayingSheet
import com.usic.player.ui.components.OfflineIndicator
import com.usic.player.ui.components.VerticalNavRail
import com.usic.player.ui.modals.AudioEffectsModal
import com.usic.player.ui.modals.EqualizerModal
import com.usic.player.ui.modals.PlaylistModal
import com.usic.player.ui.screens.ExploreScreen
import com.usic.player.ui.screens.HomeScreen
import com.usic.player.ui.screens.LibraryScreen
import com.usic.player.ui.screens.SearchScreen
import com.usic.player.ui.screens.SettingsScreen
import com.usic.player.ui.theme.GradientPalette
import com.usic.player.ui.theme.UsicTheme
import com.usic.player.ui.theme.UsicTokens
import com.usic.player.ui.theme.computeDynamicTextPalette
import com.usic.player.ui.theme.computeVibrantBg
import com.usic.player.ui.theme.defaultGradientColors
import com.usic.player.ui.theme.gradientColorsFromHexPair
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UsicApp()
        }
    }
}

@Composable
private fun UsicApp(vm: UsicViewModel = viewModel()) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val settings = uiState.store.settings

    val isDarkTheme = settings.themeMode != ThemeMode.LIGHT
    val fallbackPalette = remember(uiState.effectiveAccentHex, uiState.currentTrack?.accentSecondary, isDarkTheme) {
        if (settings.ambientFollowsArtwork && uiState.currentTrack != null) {
            gradientColorsFromHexPair(
                uiState.currentTrack!!.accent,
                uiState.currentTrack!!.accentSecondary,
                isDarkTheme,
            )
        } else {
            defaultGradientColors(isDarkTheme)
        }
    }
    var extractedPalette by remember { mutableStateOf<GradientPalette?>(null) }

    androidx.compose.runtime.LaunchedEffect(
        settings.ambientFollowsArtwork,
        settings.ambientBackground,
        uiState.currentTrack?.artworkUrl,
        fallbackPalette,
        isDarkTheme,
    ) {
        if (!settings.ambientFollowsArtwork) {
            extractedPalette = fallbackPalette
            return@LaunchedEffect
        }
        if (!settings.ambientBackground) {
            extractedPalette = fallbackPalette
            val artUrl = uiState.currentTrack?.artworkUrl
            if (!artUrl.isNullOrBlank()) {
                extractedPalette = com.usic.player.data.PaletteExtractor.extractFromUrl(
                    context = context,
                    url = artUrl,
                    isDark = isDarkTheme,
                    fallback = fallbackPalette,
                )
            }
        }
    }

    val activePalette = extractedPalette ?: fallbackPalette

    val targetBgColor = remember(settings.themeMode, uiState.effectiveAccentHex) {
        when (settings.themeMode) {
            ThemeMode.DARK -> Color.Black
            ThemeMode.LIGHT -> Color(0xFFF4F5FC)
            ThemeMode.VIBRANT -> computeVibrantBg(uiState.effectiveAccentHex)
        }
    }
    val targetAccentColor = remember(uiState.effectiveAccentHex) { parseHexColor(uiState.effectiveAccentHex) }
    val textPalette = remember(activePalette, targetBgColor, uiState.effectiveAccentHex) {
        computeDynamicTextPalette(activePalette, targetBgColor, uiState.effectiveAccentHex)
    }

    val bgColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetBgColor,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_bg",
    )
    val accentColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetAccentColor,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_accent",
    )
    val dynText by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.text,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_text",
    )
    val dynTextMuted by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.textMuted,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_text_muted",
    )
    val dynTextHeading by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.textHeading,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_text_heading",
    )
    val dynAccentSoft by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.accentSoft,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_accent_soft",
    )

    val tokens = remember(accentColor, bgColor, dynText, dynTextMuted, dynTextHeading, dynAccentSoft, textPalette.textOnAccent, isDarkTheme, settings.appStyle, settings.themeMode) {
        UsicTokens(
            accent = accentColor,
            bg = bgColor,
            surface = if (isDarkTheme) Color(0xFF0D0D12) else Color.White,
            surfaceVariant = if (isDarkTheme) Color(0xFF1C1C22) else Color(0xFFECECF2),
            outline = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f),
            text = dynText,
            textMuted = dynTextMuted,
            textHeading = dynTextHeading,
            accentSoft = dynAccentSoft,
            textOnAccent = textPalette.textOnAccent,
            isLight = !isDarkTheme,
            appStyle = settings.appStyle,
            themeMode = settings.themeMode,
        )
    }

    // System file pickers (zero storage permissions required)
    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            vm.importLocalAudio(uris)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(vm.exportBackupJson().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Backup exported.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not export backup.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            }.onSuccess { raw ->
                val ok = vm.importBackupJson(raw)
                Toast.makeText(
                    context,
                    if (ok) "Backup restored." else "Invalid backup file.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure {
                Toast.makeText(context, "Could not read backup file.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var fabHidden by remember { mutableStateOf(false) }

    // Back handling for secondary tabs
    BackHandler(enabled = !uiState.needsAuth && !uiState.playerExpanded && !uiState.effectsOpen && !uiState.eqOpen && uiState.selectedPlaylist == null && uiState.activeTab != NavTab.HOME) {
        if (uiState.activeTab == NavTab.SETTINGS) {
            vm.navigateBackFromSettings()
        } else {
            vm.selectSection(RailSection.QUICK_PICKS)
        }
    }

    UsicTheme(tokens = tokens, appFont = settings.appFont) {
        when {
            uiState.isCheckingAuth -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color(0xFFFA2D48))
                }
            }

            uiState.needsAuth -> {
                ConnectScreen(
                    onContinueAsGuest = { vm.continueAsGuest() },
                    notice = uiState.authNotice,
                )
            }

            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgColor),
                ) {
                    // Full-bleed harmonic ambient backdrop
                    AmbientBackdrop(
                        enabled = settings.ambientBackground,
                        artworkUrl = if (settings.ambientFollowsArtwork) uiState.currentTrack?.artworkUrl else null,
                        primaryColorHex = uiState.effectiveAccentHex,
                        secondaryColorHex = if (settings.ambientFollowsArtwork) uiState.currentTrack?.accentSecondary ?: "#6366f1" else "#6366f1",
                        isDark = isDarkTheme,
                        motion = settings.backgroundMotion,
                        onPaletteChange = { extractedPalette = it },
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding(),
                    ) {
                        if (!uiState.isOnline) {
                            OfflineIndicator()
                        }

                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            // Collapse main rail when inside Settings (Settings has its own vertical rail)
                            AnimatedVisibility(visible = uiState.activeTab != NavTab.SETTINGS) {
                                VerticalNavRail(
                                    activeSection = uiState.activeSection,
                                    onSelectSection = { section ->
                                        fabHidden = false
                                        vm.selectSection(section)
                                    },
                                    accent = accentColor,
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            ) {
                                when (uiState.activeTab) {
                                    NavTab.HOME -> HomeScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                        onToggleLike = vm::toggleLike,
                                        onTogglePin = vm::togglePin,
                                        onShuffleMix = vm::feelingLucky,
                                        onOpenPlaylist = vm::openPlaylist,
                                        onRetryLoad = vm::loadMusicFeed,
                                        onScrollDirectionChanged = { scrolled -> fabHidden = scrolled },
                                    )

                                    NavTab.EXPLORE -> ExploreScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                        onToggleLike = vm::toggleLike,
                                        onSearchArtist = { name ->
                                            vm.selectSection(RailSection.SEARCH)
                                            vm.runSearch(name)
                                        },
                                        onScrollDirectionChanged = { scrolled -> fabHidden = scrolled },
                                    )

                                    NavTab.LIBRARY -> LibraryScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onSelectTab = vm::setLibraryTab,
                                        onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                        onCreatePlaylist = vm::createPlaylist,
                                        onOpenPlaylist = vm::openPlaylist,
                                        onPlayPlaylist = vm::playPlaylist,
                                        onDeletePlaylist = vm::deletePlaylist,
                                        onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                        onToggleLike = vm::toggleLike,
                                        onTogglePin = vm::togglePin,
                                        onAddTrackToPlaylist = vm::addTrackToPlaylist,
                                        onDeleteLocalTrack = vm::deleteLocalTrack,
                                        onScrollDirectionChanged = { scrolled -> fabHidden = scrolled },
                                    )

                                    NavTab.SEARCH -> SearchScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onQueryChange = vm::updateSearchQuery,
                                        onRunSearch = vm::runSearch,
                                        onClearHistory = vm::clearSearchHistory,
                                        onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                        onToggleLike = vm::toggleLike,
                                        onOpenPlaylist = vm::openPlaylist,
                                    )

                                    NavTab.SETTINGS -> SettingsScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onBack = vm::navigateBackFromSettings,
                                        onSignOut = vm::signOut,
                                        onUpdateSettings = vm::updateSettings,
                                        onApplyQuickTheme = vm::applyQuickTheme,
                                        onOpenEffects = { vm.setEffectsOpen(true) },
                                        onOpenEq = { vm.setEqOpen(true) },
                                        onClearLyricsCache = vm::clearLyricsCache,
                                        onClearLocalAudio = vm::clearAllLocalAudio,
                                        onResetSpeedDial = vm::resetSpeedDial,
                                        onClearSearchHistory = vm::clearSearchHistory,
                                        onExportBackup = { exportBackupLauncher.launch("utmusic_backup.json") },
                                        onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                    )
                                }
                            }
                        }
                    }

                    // Bottom floating Search FAB + MiniPlayer stack
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimatedVisibility(
                            visible = !fabHidden && uiState.activeTab != NavTab.SEARCH && uiState.activeTab != NavTab.SETTINGS && !uiState.playerExpanded,
                            enter = fadeIn() + slideInVertically { it / 2 },
                            exit = fadeOut() + slideOutVertically { it / 2 },
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .shadow(10.dp, RoundedCornerShape(18.dp))
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(tokens.glassPillBg)
                                    .border(1.dp, tokens.glassPillBorder, RoundedCornerShape(18.dp))
                                    .clickable { vm.selectSection(RailSection.SEARCH) }
                                    .testTag("floating_search_fab"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.cd_search),
                                    tint = tokens.text,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        if (uiState.currentTrack != null && !uiState.playerExpanded) {
                            val dur = uiState.durationMs.coerceAtLeast(1L)
                            MiniPlayer(
                                track = uiState.currentTrack!!,
                                isPlaying = uiState.isPlaying,
                                progressFraction = (uiState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                                shape = settings.miniPlayerShape,
                                accent = accentColor,
                                onExpand = { vm.setPlayerExpanded(true) },
                                onTogglePlay = vm::togglePlayPause,
                                onNext = vm::handleNext,
                                onPrev = vm::handlePrev,
                            )
                        }
                    }

                    // Transient toast notice
                    AnimatedVisibility(
                        visible = !uiState.playerNotice.isNullOrBlank(),
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 12.dp, start = 20.dp, end = 20.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xE618181F))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = uiState.playerNotice.orEmpty(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    // Full-screen Now Playing sheet
                    AnimatedVisibility(
                        visible = uiState.playerExpanded && uiState.currentTrack != null,
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                    ) {
                        NowPlayingSheet(
                            uiState = uiState,
                            accent = accentColor,
                            onCollapse = { vm.setPlayerExpanded(false) },
                            onTogglePlay = vm::togglePlayPause,
                            onNext = vm::handleNext,
                            onPrev = vm::handlePrev,
                            onSeekFraction = vm::seekToFraction,
                            onToggleLike = vm::toggleLike,
                            onToggleShuffle = vm::toggleShuffle,
                            onCycleRepeat = vm::cycleRepeat,
                            onVolumeChange = vm::setVolume,
                            onOpenEffects = { vm.setEffectsOpen(true) },
                            onOpenEq = { vm.setEqOpen(true) },
                            onAdjustLyricOffset = vm::adjustLyricOffset,
                            onPlayTrack = { t, q -> vm.playTrack(t, q) },
                            onReorderQueue = vm::reorderQueue,
                            onRemoveFromQueue = vm::removeFromQueue,
                            onClearQueue = vm::clearQueue,
                        )
                    }

                    // Modals
                    if (uiState.effectsOpen) {
                        val isLocked = uiState.currentTrack?.id?.let { uiState.store.trackFx.containsKey(it) } == true
                        AudioEffectsModal(
                            fx = uiState.activeFx,
                            isLockedToSong = isLocked,
                            chainAcrossQueue = settings.audioFxChain,
                            accent = accentColor,
                            onUpdateFx = vm::updateFx,
                            onToggleLock = vm::toggleFxLock,
                            onToggleChain = { vm.updateSettings { it.copy(audioFxChain = !it.audioFxChain) } },
                            onOpenEqualizer = { vm.setEqOpen(true) },
                            onDismiss = { vm.setEffectsOpen(false) },
                        )
                    }

                    if (uiState.eqOpen) {
                        EqualizerModal(
                            eq = uiState.store.eq,
                            isPlaying = uiState.isPlaying,
                            spectrumProvider = vm::getSpectrumLevels,
                            accent = accentColor,
                            onUpdateEq = vm::updateEq,
                            onDismiss = { vm.setEqOpen(false) },
                        )
                    }

                    uiState.selectedPlaylist?.let { pl ->
                        PlaylistModal(
                            playlist = pl,
                            tracks = uiState.playlistModalTracks,
                            currentTrackId = uiState.currentTrack?.id,
                            isPlaying = uiState.isPlaying,
                            likedTrackIds = uiState.store.likedTrackIds.toSet(),
                            accent = accentColor,
                            onPlayTrack = { t, q -> vm.playTrack(t, q) },
                            onPlayAll = { vm.playPlaylist(pl) },
                            onToggleLike = vm::toggleLike,
                            onDismiss = vm::closePlaylist,
                        )
                    }
                }
            }
        }
    }
}
