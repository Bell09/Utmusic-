package com.usic.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.usic.player.model.AppFont
import com.usic.player.model.MiniPlayerShape
import com.usic.player.model.NavTab
import com.usic.player.model.RailSection
import com.usic.player.model.ThemeMode
import com.usic.player.ui.components.AmbientBackdrop
import com.usic.player.ui.components.AnimatedModalOverlay
import com.usic.player.ui.components.MiniPlayer
import com.usic.player.ui.components.NowPlayingSheet
import com.usic.player.ui.components.OfflineIndicator
import com.usic.player.ui.components.TrackArtwork
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.components.VerticalNavRail
import com.usic.player.ui.components.resolveExpressiveWaveBarColors
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.components.utSpring
import com.usic.player.data.ytm.YtmAuthStatus
import com.usic.player.data.ytm.YtmBrowseDetail
import com.usic.player.ui.modals.AudioEffectsModal
import com.usic.player.ui.modals.EqualizerModal
import com.usic.player.ui.modals.YtmSignInDialog
import com.usic.player.ui.screens.ArtistScreen
import com.usic.player.ui.screens.CollectionScreen
import com.usic.player.ui.screens.CustomizeFontScreen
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

class MainActivity : ComponentActivity() {
    private val pendingLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureLinkIntent(intent)
        setContent {
            UsicApp(
                pendingLink = pendingLink,
                onConsumeLink = { pendingLink.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureLinkIntent(intent)
    }

    private fun captureLinkIntent(intent: Intent?) {
        if (intent == null) return
        val link = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> if (intent.type?.startsWith("text/") == true) {
                intent.getStringExtra(Intent.EXTRA_TEXT)
            } else null
            else -> null
        }?.trim()?.takeIf { it.isNotEmpty() }
        if (link != null) pendingLink.value = link
    }
}

@Composable
private fun UsicApp(
    vm: UsicViewModel = viewModel(),
    pendingLink: StateFlow<String?>? = null,
    onConsumeLink: () -> Unit = {},
) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> vm.onAppBackground()
                Lifecycle.Event.ON_START -> vm.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val settings = uiState.store.settings
    val linkFlow = pendingLink ?: remember { MutableStateFlow<String?>(null) }
    val incomingLink by linkFlow.collectAsStateWithLifecycle()
    LaunchedEffect(incomingLink) {
        val link = incomingLink
        if (!link.isNullOrBlank()) {
            vm.handleIncomingLink(link)
            onConsumeLink()
        }
    }

    val isDarkTheme = settings.themeMode != ThemeMode.LIGHT
    val fallbackPalette = remember(uiState.effectiveAccentHex, uiState.currentTrack?.accentSecondary, isDarkTheme, settings.materialYou, settings.ambientFollowsArtwork) {
        if (settings.ambientFollowsArtwork && uiState.currentTrack != null) {
            gradientColorsFromHexPair(
                uiState.currentTrack!!.accent,
                uiState.currentTrack!!.accentSecondary,
                isDarkTheme,
            )
        } else if (settings.materialYou) {
            gradientColorsFromHexPair(uiState.effectiveAccentHex, null, isDarkTheme)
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
            ThemeMode.LIGHT -> Color(0xFFFAF9FC)
            ThemeMode.VIBRANT -> computeVibrantBg(uiState.effectiveAccentHex)
        }
    }
    val textPalette = remember(activePalette, targetBgColor, uiState.effectiveAccentHex) {
        computeDynamicTextPalette(activePalette, targetBgColor, uiState.effectiveAccentHex)
    }
    val targetAccentColor = textPalette.primary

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
    val targetWavePalette = remember(activePalette, isDarkTheme) {
        resolveExpressiveWaveBarColors(
            primaryColor = activePalette.primary,
            secondaryColor = activePalette.secondary,
            highlightColor = activePalette.highlight,
            isDarkSurface = isDarkTheme,
        )
    }
    val progressBarColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetWavePalette.indicator,
        animationSpec = androidx.compose.animation.core.tween(420),
        label = "dyn_progress_indicator",
    )
    val waveStartColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetWavePalette.start,
        animationSpec = androidx.compose.animation.core.tween(420),
        label = "dyn_wave_start",
    )
    val waveMidColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetWavePalette.mid,
        animationSpec = androidx.compose.animation.core.tween(420),
        label = "dyn_wave_mid",
    )
    val waveTipColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetWavePalette.tip,
        animationSpec = androidx.compose.animation.core.tween(420),
        label = "dyn_wave_tip",
    )
    val progressWaveColors = remember(waveStartColor, waveMidColor, waveTipColor) {
        listOf(waveStartColor, waveMidColor, waveTipColor)
    }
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
    val dynSurface by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.surfaceTinted,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_surface",
    )
    val dynSurfaceVariant by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.surfaceVariantTinted,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_surface_variant",
    )
    val dynPrimaryContainer by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.primaryContainer,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_primary_container",
    )
    val dynOnPrimaryContainer by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.onPrimaryContainer,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_on_primary_container",
    )
    val dynSecondaryContainer by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.secondaryContainer,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_secondary_container",
    )
    val dynOnSecondaryContainer by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.onSecondaryContainer,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_on_secondary_container",
    )
    val dynTertiary by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.tertiary,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_tertiary",
    )
    val dynTertiaryContainer by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.tertiaryContainer,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_tertiary_container",
    )
    val dynOnTertiaryContainer by androidx.compose.animation.animateColorAsState(
        targetValue = textPalette.onTertiaryContainer,
        animationSpec = androidx.compose.animation.core.tween(550),
        label = "dyn_on_tertiary_container",
    )
    val dynTextOnAccent = remember(accentColor) {
        if (com.usic.player.ui.theme.relativeLuminance(accentColor) > 0.42f) Color(0xFF0E1016) else Color.White
    }

    val tokens = remember(
        accentColor,
        bgColor,
        dynSurface,
        dynSurfaceVariant,
        dynText,
        dynTextMuted,
        dynTextHeading,
        dynAccentSoft,
        dynTextOnAccent,
        dynPrimaryContainer,
        dynOnPrimaryContainer,
        dynSecondaryContainer,
        dynOnSecondaryContainer,
        dynTertiary,
        dynTertiaryContainer,
        dynOnTertiaryContainer,
        textPalette.onSecondary,
        textPalette.onTertiary,
        isDarkTheme,
        settings.appStyle,
        settings.themeMode,
    ) {
        UsicTokens(
            accent = accentColor,
            bg = bgColor,
            surface = dynSurface,
            surfaceVariant = dynSurfaceVariant,
            outline = if (isDarkTheme) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f),
            text = dynText,
            textMuted = dynTextMuted,
            textHeading = dynTextHeading,
            accentSoft = dynAccentSoft,
            textOnAccent = dynTextOnAccent,
            primaryContainer = dynPrimaryContainer,
            onPrimaryContainer = dynOnPrimaryContainer,
            onSecondary = textPalette.onSecondary,
            secondaryContainer = dynSecondaryContainer,
            onSecondaryContainer = dynOnSecondaryContainer,
            tertiary = dynTertiary,
            onTertiary = textPalette.onTertiary,
            tertiaryContainer = dynTertiaryContainer,
            onTertiaryContainer = dynOnTertiaryContainer,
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

    val importPlaylistLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                var displayName: String? = null
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx)
                    }
                }
                val raw = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                vm.importPlaylistText(raw, displayName?.substringBeforeLast('.'))
            }.onFailure {
                Toast.makeText(context, "Could not read playlist file.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Android 13+ notification permission request for MediaSessionService playback controls
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            vm.refreshPlaybackNotification()
        }
    }
    var askedNotifPerm by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(uiState.isPlaying) {
        if (uiState.isPlaying && !askedNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedNotifPerm = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var fabHidden by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.activeTab, uiState.libraryTab) {
        fabHidden = false
    }
    var lastSelectedPlaylist by remember { mutableStateOf<com.usic.player.model.Playlist?>(null) }
    if (uiState.selectedPlaylist != null) {
        lastSelectedPlaylist = uiState.selectedPlaylist
    }
    var lastYtmCollectionDetail by remember { mutableStateOf<YtmBrowseDetail?>(null) }
    if (uiState.ytmBrowseOpen && !uiState.ytmBrowseIsArtist && uiState.ytmBrowseDetail != null) {
        lastYtmCollectionDetail = uiState.ytmBrowseDetail
    }
    val hazeState = rememberHazeState()
    val likedSet = remember(uiState.store.likedTrackIds) { uiState.store.likedTrackIds.toSet() }
    val pinnedSet = remember(uiState.store.speedDialIds) { uiState.store.speedDialIds.toSet() }
    val downloadedSet = remember(uiState.downloads.downloadedTracks) {
        uiState.downloads.downloadedTracks.mapTo(HashSet()) { it.id }
    }

    // Back handling for secondary tabs
    BackHandler(
        enabled = !uiState.ytmSignInOpen && !uiState.ytmBrowseOpen &&
            !uiState.playerExpanded && !uiState.effectsOpen && !uiState.eqOpen &&
            uiState.selectedPlaylist == null && uiState.activeTab != NavTab.HOME,
    ) {
        if (uiState.activeTab == NavTab.SETTINGS) {
            vm.navigateBackFromSettings()
        } else {
            vm.selectSection(RailSection.QUICK_PICKS)
        }
    }

    val density = LocalDensity.current
    val morphScope = rememberCoroutineScope()
    val playerMorph = remember { Animatable(if (uiState.playerExpanded) 1f else 0f) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var miniPlayerRect by remember { mutableStateOf(Rect.Zero) }
    var miniArtRect by remember { mutableStateOf(Rect.Zero) }
    var fullArtRect by remember { mutableStateOf(Rect.Zero) }
    var isMorphArtTabActive by remember { mutableStateOf(true) }
    var isDraggingMorph by remember { mutableStateOf(false) }
    var morphDragStart by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(uiState.playerExpanded, uiState.currentTrack != null) {
        if (uiState.currentTrack == null) {
            isDraggingMorph = false
            playerMorph.snapTo(0f)
        } else if (!isDraggingMorph) {
            val target = if (uiState.playerExpanded) 1f else 0f
            if (target == 1f) {
                playerMorph.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 230f),
                )
            } else {
                playerMorph.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 260f),
                )
            }
        }
    }

    var showCustomizeFont by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var newPlaylistDesc by remember { mutableStateOf("") }

    UsicTheme(
        tokens = tokens,
        appFont = settings.appFont,
        fontScale = settings.fontScale,
        fontWeightOffset = settings.fontWeightOffset,
        fontRoundness = settings.fontRoundness,
        fontOpticalSize = settings.fontOpticalSize,
    ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgColor)
                        .onSizeChanged { if (it.width > 0 && it.height > 0) rootSize = it },
                ) {
                    // Background + main content captured as live blur source for floating MiniPlayer & Search FAB
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(bgColor)
                            .hazeSource(state = hazeState),
                    ) {
                        // Full-bleed liquid dynamic backdrop
                        AmbientBackdrop(
                            enabled = settings.ambientBackground,
                            artworkUrl = if (settings.ambientFollowsArtwork) uiState.currentTrack?.artworkUrl else null,
                            primaryColorHex = uiState.effectiveAccentHex,
                            secondaryColorHex = if (settings.ambientFollowsArtwork) uiState.currentTrack?.accentSecondary ?: "#6366f1" else "#6366f1",
                            isDark = isDarkTheme,
                            motion = settings.backgroundMotion,
                            isPlaying = uiState.isPlaying,
                            onPaletteChange = { extractedPalette = it },
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding(),
                        ) {
                        AnimatedVisibility(
                            visible = !uiState.isOnline,
                            enter = expandVertically(tween(240, easing = UtEasing)) + fadeIn(tween(200)),
                            exit = shrinkVertically(tween(200, easing = UtEasing)) + fadeOut(tween(160)),
                        ) {
                            OfflineIndicator()
                        }

                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            // Collapse main rail when inside Settings (Settings has its own vertical rail)
                            AnimatedVisibility(
                                visible = uiState.activeTab != NavTab.SETTINGS,
                                enter = slideInHorizontally(initialOffsetX = { -it }, animationSpec = utSpring(0.88f, 380f)) + fadeIn(tween(220, easing = UtEasing)),
                                exit = slideOutHorizontally(targetOffsetX = { -it }, animationSpec = tween(220, easing = UtEasing)) + fadeOut(tween(160)),
                            ) {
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
                                    .fillMaxHeight()
                                    .clipToBounds(),
                            ) {
                                AnimatedContent(
                                    targetState = uiState.activeSection,
                                    transitionSpec = {
                                        val movingDown = targetState.ordinal > initialState.ordinal
                                        val enter = slideInVertically(
                                            initialOffsetY = { h -> if (movingDown) (h * 0.42f).toInt() else -(h * 0.42f).toInt() },
                                            animationSpec = spring(
                                                dampingRatio = 0.62f,
                                                stiffness = 340f,
                                            ),
                                        ) + scaleIn(
                                            initialScale = 0.96f,
                                            animationSpec = spring(
                                                dampingRatio = 0.64f,
                                                stiffness = 360f,
                                            ),
                                        ) + fadeIn(tween(220, easing = FastOutSlowInEasing))
                                        val exit = slideOutVertically(
                                            targetOffsetY = { h -> if (movingDown) -(h * 0.28f).toInt() else (h * 0.28f).toInt() },
                                            animationSpec = spring(
                                                dampingRatio = 0.86f,
                                                stiffness = 440f,
                                            ),
                                        ) + scaleOut(
                                            targetScale = 0.97f,
                                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                                        ) + fadeOut(tween(170, easing = FastOutSlowInEasing))
                                        (enter togetherWith exit).using(SizeTransform(clip = false))
                                    },
                                    label = "main_tab_transition",
                                    modifier = Modifier.graphicsLayer(),
                                ) { activeSec ->
                                val tab = when (activeSec) {
                                    RailSection.QUICK_PICKS -> NavTab.HOME
                                    RailSection.SEARCH -> NavTab.SEARCH
                                    RailSection.SETTINGS -> NavTab.SETTINGS
                                    RailSection.PLAYLISTS,
                                    RailSection.ARTISTS,
                                    RailSection.LIBRARY,
                                    -> NavTab.LIBRARY
                                }
                                when (tab) {
                                    NavTab.HOME -> HomeScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                        onToggleLike = vm::toggleLike,
                                        onTogglePin = vm::togglePin,
                                        onShuffleMix = vm::feelingLucky,
                                        onOpenPlaylist = vm::openPlaylist,
                                        onPlayPlaylist = vm::playPlaylist,
                                        onViewAllPlaylists = { vm.selectSection(RailSection.PLAYLISTS) },
                                        onOpenYtmBrowse = vm::openYtmBrowse,
                                        onRetryLoad = vm::loadMusicFeed,
                                        onRetryYtmShelves = vm::loadYtmShelves,
                                        onScrollDirectionChanged = { scrolled -> fabHidden = scrolled },
                                        downloadedTrackIds = downloadedSet,
                                        onRefreshHome = vm::refreshHome,
                                        onPlayNext = vm::playNextInQueue,
                                        onAddToQueue = vm::addToQueueEnd,
                                        onAddToPlaylist = vm::addTrackToPlaylist,
                                        onCreatePlaylistAndAdd = vm::createPlaylistWithTrack,
                                        onGoToArtist = { t -> vm.openArtist("", t.artist, t.artworkUrl) },
                                        onStartRadio = vm::startRadio,
                                        onSelectMood = vm::selectHomeMood,
                                        onDownload = vm::enqueueDownload,
                                        onRemoveDownload = vm::removeDownloadedTrack,
                                        onSelectYtmMood = vm::selectYtmMood,
                                        onClearYtmMood = vm::clearYtmMood,
                                        refreshIndicatorColor = progressBarColor,
                                        refreshWaveColors = progressWaveColors,
                                        isDarkSurface = isDarkTheme,
                                    )

                                    NavTab.LIBRARY -> LibraryScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onSelectTab = vm::setLibraryTab,
                                        onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                        onImportPlaylist = {
                                            importPlaylistLauncher.launch(
                                                arrayOf(
                                                    "audio/x-mpegurl",
                                                    "application/vnd.apple.mpegurl",
                                                    "text/plain",
                                                    "*/*",
                                                ),
                                            )
                                        },
                                        onCreatePlaylist = vm::createPlaylist,
                                        onOpenPlaylist = vm::openPlaylist,
                                        onPlayPlaylist = vm::playPlaylist,
                                        onDeletePlaylist = vm::deletePlaylist,
                                        onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                        onToggleLike = vm::toggleLike,
                                        onTogglePin = vm::togglePin,
                                        onAddTrackToPlaylist = vm::addTrackToPlaylist,
                                        onDeleteLocalTrack = vm::deleteLocalTrack,
                                        onSignInYtm = vm::openYtmSignIn,
                                        onSyncYtmLibrary = vm::syncYtmLibrary,
                                        onOpenYtmBrowse = vm::openYtmBrowse,
                                        onOpenArtist = vm::openArtist,
                                        onScrollDirectionChanged = { scrolled -> fabHidden = scrolled },
                                    )

                                    NavTab.SEARCH -> SearchScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onQueryChange = vm::updateSearchQuery,
                                        onRunSearch = vm::runSearch,
                                        onSelectYtmFilter = vm::setYtmSearchFilter,
                                        onClearHistory = vm::clearSearchHistory,
                                        onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                        onToggleLike = vm::toggleLike,
                                        onOpenPlaylist = vm::openPlaylist,
                                        onOpenYtmBrowse = vm::openYtmBrowse,
                                        downloadedTrackIds = downloadedSet,
                                        onTogglePin = vm::togglePin,
                                        onPlayNext = vm::playNextInQueue,
                                        onAddToQueue = vm::addToQueueEnd,
                                        onAddToPlaylist = vm::addTrackToPlaylist,
                                        onCreatePlaylistAndAdd = vm::createPlaylistWithTrack,
                                        onGoToArtist = { t -> vm.openArtist("", t.artist, t.artworkUrl) },
                                        onStartRadio = vm::startRadio,
                                        onDownload = vm::enqueueDownload,
                                        onRemoveDownload = vm::removeDownloadedTrack,
                                    )

                                    NavTab.SETTINGS -> SettingsScreen(
                                        uiState = uiState,
                                        accent = accentColor,
                                        onBack = vm::navigateBackFromSettings,
                                        onUpdateSettings = vm::updateSettings,
                                        onApplyQuickTheme = vm::applyQuickTheme,
                                        onOpenEffects = { vm.setEffectsOpen(true) },
                                        onOpenEq = { vm.setEqOpen(true) },
                                        onClearLyricsCache = vm::clearLyricsCache,
                                        onClearStreamCache = vm::clearStreamCache,
                                        onClearLocalAudio = vm::clearAllLocalAudio,
                                        onResetSpeedDial = vm::resetSpeedDial,
                                        onClearSearchHistory = vm::clearSearchHistory,
                                        onExportBackup = { exportBackupLauncher.launch("utmusic_backup.json") },
                                        onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                        onSignInYtm = vm::openYtmSignIn,
                                        onVerifyYtmSession = vm::verifyYtmSession,
                                        onSyncYtmLibrary = vm::syncYtmLibrary,
                                        onSignOutYtm = vm::signOutYtm,
                                        onClearBlockedContent = vm::clearBlockedContent,
                                        onCheckForUpdates = { vm.checkForUpdates() },
                                        onOpenUrl = { url ->
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        },
                                        onOpenCustomizeFont = { showCustomizeFont = true },
                                    )
                                }
                                }
                            }
                        }
                        }

                        // Dedicated full-screen Artist screen overlay (keeps MiniPlayer visible at bottom)
                        AnimatedVisibility(
                            visible = uiState.ytmBrowseOpen && uiState.ytmBrowseIsArtist,
                            enter = fadeIn(tween(240, easing = UtEasing)) +
                                slideInVertically(initialOffsetY = { it / 10 }, animationSpec = utSpring(0.88f, 360f)),
                            exit = fadeOut(tween(190, easing = UtEasing)) +
                                slideOutVertically(targetOffsetY = { it / 10 }, animationSpec = tween(190, easing = UtEasing)),
                        ) {
                            val artistDetail = uiState.ytmBrowseDetail
                            val artistName = artistDetail?.title.orEmpty()
                            val isBookmarked = remember(uiState.store.bookmarkedArtists, artistDetail) {
                                artistDetail != null && uiState.store.bookmarkedArtists.any {
                                    it.id == artistDetail.browseId || it.name.equals(artistName, ignoreCase = true)
                                }
                            }
                            val artistLibTracks = remember(uiState.allTracks, artistName) {
                                if (artistName.isBlank()) emptyList()
                                else uiState.allTracks.filter { it.artist.contains(artistName, ignoreCase = true) }
                            }
                            ArtistScreen(
                                detail = artistDetail,
                                isLoading = uiState.ytmBrowseLoading,
                                errorMessage = uiState.ytmBrowseError,
                                currentTrackId = uiState.currentTrack?.id,
                                isPlaying = uiState.isPlaying,
                                radioLoading = uiState.radioLoading,
                                isBookmarked = isBookmarked,
                                libraryTracks = artistLibTracks,
                                likedTrackIds = likedSet,
                                accent = accentColor,
                                isDark = isDarkTheme,
                                ambientBackgroundEnabled = settings.ambientBackground,
                                backgroundMotion = settings.backgroundMotion,
                                hasMiniPlayer = uiState.currentTrack != null,
                                onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                onShuffleTracks = vm::shuffleArtistTracks,
                                onStartRadio = {
                                    artistDetail?.let { vm.startArtistRadio(it, artistLibTracks) }
                                },
                                onOpenAlbum = vm::openYtmBrowse,
                                onToggleLike = vm::toggleLike,
                                onToggleBookmark = {
                                    artistDetail?.let {
                                        vm.toggleBookmarkArtist(it.browseId, it.title, it.artworkUrl)
                                    }
                                },
                                onShare = {
                                    val title = artistDetail?.title?.takeIf { it.isNotBlank() } ?: "Artist"
                                    val shareBody = if (artistDetail?.browseId?.startsWith("UC") == true) {
                                        "Listen to $title on YouTube Music\nhttps://music.youtube.com/channel/${artistDetail.browseId}"
                                    } else {
                                        "Listen to $title on Utmusic"
                                    }
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, title)
                                        putExtra(Intent.EXTRA_TEXT, shareBody)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share $title"))
                                },
                                onDismiss = { vm.closeYtmBrowse(forceCloseAll = true) },
                                downloadedTrackIds = downloadedSet,
                                pinnedTrackIds = pinnedSet,
                                userPlaylists = uiState.allPlaylists,
                                onTogglePin = vm::togglePin,
                                onPlayNext = vm::playNextInQueue,
                                onAddToQueue = vm::addToQueueEnd,
                                onAddToPlaylist = vm::addTrackToPlaylist,
                                onCreatePlaylistAndAdd = vm::createPlaylistWithTrack,
                                onStartTrackRadio = vm::startRadio,
                                onDownload = vm::enqueueDownload,
                                onRemoveDownload = vm::removeDownloadedTrack,
                            )
                        }

                        // Dedicated full-screen Album & YouTube Playlist screen overlay
                        AnimatedVisibility(
                            visible = uiState.ytmBrowseOpen && !uiState.ytmBrowseIsArtist,
                            enter = fadeIn(tween(240, easing = UtEasing)) +
                                slideInVertically(initialOffsetY = { it / 10 }, animationSpec = utSpring(0.88f, 360f)),
                            exit = fadeOut(tween(190, easing = UtEasing)) +
                                slideOutVertically(targetOffsetY = { it / 10 }, animationSpec = tween(190, easing = UtEasing)),
                        ) {
                            val colDetail = if (uiState.ytmBrowseOpen && !uiState.ytmBrowseIsArtist) {
                                uiState.ytmBrowseDetail ?: lastYtmCollectionDetail
                            } else {
                                lastYtmCollectionDetail
                            }
                            val colTracks = colDetail?.tracks.orEmpty()
                            val kindLabel = when (colDetail?.kind) {
                                "album" -> "Album"
                                "playlist" -> "Playlist"
                                else -> "Release"
                            }
                            CollectionScreen(
                                collectionKey = colDetail?.browseId?.ifBlank { "ytm_collection" } ?: "ytm_collection",
                                title = colDetail?.title.orEmpty(),
                                kindLabel = kindLabel,
                                subtitle = colDetail?.subtitle.orEmpty(),
                                description = colDetail?.description.orEmpty(),
                                artworkUrl = colDetail?.artworkUrl,
                                accentHex = colTracks.firstOrNull()?.accent ?: uiState.effectiveAccentHex,
                                accentSecondaryHex = colTracks.firstOrNull()?.accentSecondary ?: "#4F46E5",
                                tracks = colTracks,
                                relatedReleases = colDetail?.albums.orEmpty(),
                                isLoading = uiState.ytmBrowseLoading,
                                errorMessage = uiState.ytmBrowseError,
                                currentTrackId = uiState.currentTrack?.id,
                                isPlaying = uiState.isPlaying,
                                radioLoading = uiState.radioLoading,
                                likedTrackIds = likedSet,
                                downloadedTrackIds = downloadedSet,
                                accent = accentColor,
                                isDark = isDarkTheme,
                                ambientBackgroundEnabled = settings.ambientBackground,
                                backgroundMotion = settings.backgroundMotion,
                                hasMiniPlayer = uiState.currentTrack != null,
                                onPlayAll = { list ->
                                    if (list.isNotEmpty()) vm.playTrack(list.first(), list)
                                },
                                onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                onShuffleTracks = vm::shuffleArtistTracks,
                                onStartRadio = { vm.startCollectionRadio(colTracks) },
                                onDownloadAll = { vm.enqueueDownloads(colTracks) },
                                onOpenArtist = if (colDetail?.kind != "playlist") {
                                    { artistHint -> vm.openArtist("", artistHint, colDetail?.artworkUrl) }
                                } else {
                                    null
                                },
                                onOpenRelease = vm::openYtmBrowse,
                                onToggleLike = vm::toggleLike,
                                onShare = {
                                    val title = colDetail?.title?.takeIf { it.isNotBlank() } ?: kindLabel
                                    val bId = colDetail?.browseId.orEmpty()
                                    val shareBody = when {
                                        bId.startsWith("VL") ->
                                            "Listen to $title on YouTube Music\nhttps://music.youtube.com/playlist?list=${bId.removePrefix("VL")}"
                                        bId.startsWith("PL") ->
                                            "Listen to $title on YouTube Music\nhttps://music.youtube.com/playlist?list=$bId"
                                        bId.isNotBlank() ->
                                            "Listen to $title on YouTube Music\nhttps://music.youtube.com/browse/$bId"
                                        else -> "Listen to $title on Utmusic"
                                    }
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, title)
                                        putExtra(Intent.EXTRA_TEXT, shareBody)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share $title"))
                                },
                                onDismiss = { vm.closeYtmBrowse() },
                                pinnedTrackIds = pinnedSet,
                                userPlaylists = uiState.allPlaylists,
                                onTogglePin = vm::togglePin,
                                onPlayNext = vm::playNextInQueue,
                                onAddToQueue = vm::addToQueueEnd,
                                onAddToPlaylist = vm::addTrackToPlaylist,
                                onCreatePlaylistAndAdd = vm::createPlaylistWithTrack,
                                onGoToArtistTrack = { t -> vm.openArtist("", t.artist, t.artworkUrl) },
                                onStartTrackRadio = vm::startRadio,
                                onDownload = vm::enqueueDownload,
                                onRemoveDownload = vm::removeDownloadedTrack,
                            )
                        }

                        // Dedicated full-screen Local / User Playlist screen overlay
                        AnimatedVisibility(
                            visible = uiState.selectedPlaylist != null && !uiState.ytmBrowseOpen,
                            enter = fadeIn(tween(240, easing = UtEasing)) +
                                slideInVertically(initialOffsetY = { it / 10 }, animationSpec = utSpring(0.88f, 360f)),
                            exit = fadeOut(tween(190, easing = UtEasing)) +
                                slideOutVertically(targetOffsetY = { it / 10 }, animationSpec = tween(190, easing = UtEasing)),
                        ) {
                            lastSelectedPlaylist?.let { pl ->
                                val plTracks = uiState.playlistModalTracks
                                val isSmart = pl.source == "smart" || pl.id.startsWith("smart-")
                                val kindLabel = if (isSmart) "Smart Mix" else "Playlist"
                                CollectionScreen(
                                    collectionKey = pl.id,
                                    title = pl.name,
                                    kindLabel = kindLabel,
                                    subtitle = when {
                                        isSmart -> "Smart Mix"
                                        pl.source == "ytm" -> "YouTube Music"
                                        else -> "Your Playlist"
                                    },
                                    description = pl.description,
                                    artworkUrl = pl.artworkUrl ?: plTracks.firstOrNull()?.artworkUrl,
                                    accentHex = plTracks.firstOrNull()?.accent ?: pl.accent,
                                    accentSecondaryHex = plTracks.firstOrNull()?.accentSecondary ?: pl.accentSecondary,
                                    tracks = plTracks,
                                    relatedReleases = emptyList(),
                                    isLoading = false,
                                    errorMessage = null,
                                    currentTrackId = uiState.currentTrack?.id,
                                    isPlaying = uiState.isPlaying,
                                    radioLoading = uiState.radioLoading,
                                    likedTrackIds = likedSet,
                                    downloadedTrackIds = downloadedSet,
                                    accent = accentColor,
                                    isDark = isDarkTheme,
                                    ambientBackgroundEnabled = settings.ambientBackground,
                                    backgroundMotion = settings.backgroundMotion,
                                    hasMiniPlayer = uiState.currentTrack != null,
                                    onPlayAll = { vm.playPlaylist(pl) },
                                    onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                    onShuffleTracks = vm::shuffleArtistTracks,
                                    onStartRadio = { vm.startCollectionRadio(plTracks) },
                                    onDownloadAll = { vm.enqueueDownloads(plTracks) },
                                    onOpenArtist = null,
                                    onToggleLike = vm::toggleLike,
                                    onShare = {
                                        val shareBody = "Listen to ${pl.name} on Utmusic (${plTracks.size} songs)"
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, pl.name)
                                            putExtra(Intent.EXTRA_TEXT, shareBody)
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share ${pl.name}"))
                                    },
                                    onDismiss = vm::closePlaylist,
                                    pinnedTrackIds = pinnedSet,
                                    userPlaylists = uiState.allPlaylists,
                                    isEditablePlaylist = !isSmart && !pl.id.startsWith("ytm-") && !pl.source.startsWith("youtube:"),
                                    onTogglePin = vm::togglePin,
                                    onPlayNext = vm::playNextInQueue,
                                    onAddToQueue = vm::addToQueueEnd,
                                    onAddToPlaylist = vm::addTrackToPlaylist,
                                    onCreatePlaylistAndAdd = vm::createPlaylistWithTrack,
                                    onGoToArtistTrack = { t -> vm.openArtist("", t.artist, t.artworkUrl) },
                                    onStartTrackRadio = vm::startRadio,
                                    onDownload = vm::enqueueDownload,
                                    onRemoveDownload = vm::removeDownloadedTrack,
                                    onReorderTrack = { from, to -> vm.reorderPlaylistTracks(pl.id, from, to) },
                                    onRemoveTrack = { track -> vm.removeTrackFromPlaylist(pl.id, track.id) },
                                )
                            }
                        }
                    }

                    // Bottom floating Search FAB + MiniPlayer stack
                    val floatingGlassStyle = remember(isDarkTheme) {
                        HazeStyle(
                            backgroundColor = Color.Transparent,
                            tint = HazeTint(if (!isDarkTheme) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.20f)),
                            blurRadius = 6.dp,
                            noiseFactor = 0.02f,
                            fallbackTint = HazeTint(if (!isDarkTheme) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.42f)),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.End),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AnimatedVisibility(
                                visible = uiState.activeSection == RailSection.PLAYLISTS &&
                                    !uiState.ytmBrowseOpen &&
                                    uiState.selectedPlaylist == null &&
                                    !uiState.playerExpanded,
                                enter = fadeIn(tween(220, easing = UtEasing)) +
                                    scaleIn(initialScale = 0.82f, animationSpec = utSpring(0.78f, 400f)) +
                                    slideInVertically(initialOffsetY = { it / 2 }, animationSpec = utSpring(0.84f, 380f)),
                                exit = fadeOut(tween(170, easing = UtEasing)) +
                                    scaleOut(targetScale = 0.82f, animationSpec = tween(170, easing = UtEasing)) +
                                    slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(170, easing = UtEasing)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(56.dp)
                                        .widthIn(min = 56.dp)
                                        .tapScale(pressedScale = 0.94f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .hazeEffect(state = hazeState, style = floatingGlassStyle)
                                        .border(1.dp, tokens.glassPillBorder, RoundedCornerShape(18.dp))
                                        .clickable {
                                            newPlaylistName = ""
                                            newPlaylistDesc = ""
                                            showNewPlaylistDialog = true
                                        }
                                        .testTag("floating_new_playlist_fab"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "New playlist",
                                            tint = tokens.text,
                                            modifier = Modifier.size(24.dp),
                                        )
                                        AnimatedVisibility(
                                            visible = !fabHidden,
                                            enter = fadeIn(tween(200, easing = UtEasing)) +
                                                expandHorizontally(
                                                    expandFrom = Alignment.Start,
                                                    animationSpec = utSpring(0.86f, 380f),
                                                ),
                                            exit = fadeOut(tween(140, easing = UtEasing)) +
                                                shrinkHorizontally(
                                                    shrinkTowards = Alignment.Start,
                                                    animationSpec = tween(220, easing = UtEasing),
                                                ),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "New playlist",
                                                    color = tokens.text,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                                Spacer(Modifier.width(2.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = !fabHidden && !uiState.ytmBrowseOpen && uiState.selectedPlaylist == null && uiState.activeTab != NavTab.SEARCH && uiState.activeTab != NavTab.SETTINGS && !uiState.playerExpanded,
                                enter = fadeIn(tween(220, easing = UtEasing)) +
                                    scaleIn(initialScale = 0.78f, animationSpec = utSpring(0.76f, 400f)) +
                                    slideInVertically(initialOffsetY = { it / 2 }, animationSpec = utSpring(0.84f, 380f)),
                                exit = fadeOut(tween(170, easing = UtEasing)) +
                                    scaleOut(targetScale = 0.8f, animationSpec = tween(170, easing = UtEasing)) +
                                    slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(170, easing = UtEasing)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .hazeEffect(state = hazeState, style = floatingGlassStyle)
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
                        }

                        val morphVal = playerMorph.value.coerceIn(0f, 1f)
                        val isMorphActive = morphVal > 0.004f && morphVal < 0.996f
                        AnimatedVisibility(
                            visible = uiState.currentTrack != null,
                            enter = fadeIn(tween(240, easing = UtEasing)) +
                                slideInVertically(initialOffsetY = { it }, animationSpec = utSpring(0.85f, 360f)) +
                                scaleIn(initialScale = 0.94f, animationSpec = utSpring(0.85f, 360f)),
                            exit = fadeOut(tween(180, easing = UtEasing)) +
                                slideOutVertically(targetOffsetY = { it }, animationSpec = tween(200, easing = UtEasing)) +
                                scaleOut(targetScale = 0.94f, animationSpec = tween(200, easing = UtEasing)),
                        ) {
                            val track = uiState.currentTrack
                            if (track != null) {
                                val dur = uiState.durationMs.coerceAtLeast(1L)
                                val miniGlowColors = remember(activePalette, accentColor, dynAccentSoft) {
                                    listOf(
                                        activePalette.primary,
                                        activePalette.secondary,
                                        activePalette.highlight,
                                        activePalette.primary,
                                    )
                                }
                                val fallbackMiniTop = (rootSize.height.toFloat() - with(density) { 82.dp.toPx() }).coerceAtLeast(1f)
                                val miniTravelTop = {
                                    if (!miniPlayerRect.isEmpty && miniPlayerRect.top > 1f) miniPlayerRect.top
                                    else fallbackMiniTop
                                }
                                MiniPlayer(
                                    track = track,
                                    isPlaying = uiState.isPlaying,
                                    progressFraction = (uiState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                                    shape = settings.miniPlayerShape,
                                    accent = accentColor,
                                    glowColors = miniGlowColors,
                                    hazeState = hazeState,
                                    artworkAlpha = if (isMorphActive && isMorphArtTabActive) 0f else if (morphVal >= 0.996f) 0f else 1f,
                                    onArtworkBoundsChanged = { if (playerMorph.value < 0.004f) miniArtRect = it },
                                    onExpandDragStart = {
                                        isDraggingMorph = true
                                        morphDragStart = playerMorph.value
                                    },
                                    onExpandDrag = { pulled ->
                                        val travel = miniTravelTop()
                                        morphScope.launch {
                                            playerMorph.snapTo((morphDragStart + pulled / travel).coerceIn(0f, 1f))
                                        }
                                    },
                                    onExpandDragEnd = { velocityY ->
                                        morphScope.launch {
                                            val travel = miniTravelTop()
                                            val open = velocityY < -520f ||
                                                (playerMorph.value > 0.16f && velocityY < 520f)
                                            vm.setPlayerExpanded(open)
                                            playerMorph.animateTo(
                                                targetValue = if (open) 1f else 0f,
                                                animationSpec = spring(dampingRatio = 1f, stiffness = 260f),
                                                initialVelocity = (-velocityY / travel).coerceIn(-6f, 6f),
                                            )
                                            isDraggingMorph = false
                                        }
                                    },
                                    visualTranslationYProvider = {
                                        -miniTravelTop() * playerMorph.value.coerceIn(0f, 1f)
                                    },
                                    visualAlphaProvider = {
                                        (1f - (playerMorph.value.coerceIn(0f, 1f) / 0.24f)).coerceIn(0f, 1f)
                                    },
                                    onExpand = { vm.setPlayerExpanded(true) },
                                    onTogglePlay = vm::togglePlayPause,
                                    onNext = vm::handleNext,
                                    onPrev = vm::handlePrev,
                                    onStop = vm::stopPlayback,
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            if (playerMorph.value < 0.004f) {
                                                val r = coords.boundsInRoot()
                                                if (!r.isEmpty && r.width > 10f) miniPlayerRect = r
                                            }
                                        },
                                )
                            }
                        }
                    }

                    // Transient toast notice
                    AnimatedVisibility(
                        visible = !uiState.playerNotice.isNullOrBlank(),
                        enter = fadeIn(tween(220, easing = UtEasing)) +
                            slideInVertically(initialOffsetY = { -it }, animationSpec = utSpring(0.82f, 380f)) +
                            scaleIn(initialScale = 0.92f, animationSpec = utSpring(0.82f, 380f)),
                        exit = fadeOut(tween(180, easing = UtEasing)) +
                            slideOutVertically(targetOffsetY = { -it }, animationSpec = tween(180, easing = UtEasing)) +
                            scaleOut(targetScale = 0.94f, animationSpec = tween(180, easing = UtEasing)),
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

                    // Shared-bounds morphing Full-screen Now Playing sheet (no design change at rest)
                    val morphP = playerMorph.value.coerceIn(0f, 1f)
                    val showFullPlayer = uiState.currentTrack != null && (uiState.playerExpanded || morphP > 0.004f)
                    val isMorphFlying = morphP > 0.004f && morphP < 0.996f
                    val rootW = rootSize.width.toFloat().coerceAtLeast(1f)
                    val rootH = rootSize.height.toFloat().coerceAtLeast(1f)
                    val safeMiniRect = if (!miniPlayerRect.isEmpty) {
                        miniPlayerRect
                    } else {
                        val padX = with(density) { 12.dp.toPx() }
                        val barH = with(density) { 64.dp.toPx() }
                        val bottomPad = with(density) { 18.dp.toPx() }
                        Rect(padX, (rootH - barH - bottomPad).coerceAtLeast(0f), (rootW - padX).coerceAtLeast(padX + 1f), (rootH - bottomPad).coerceAtLeast(1f))
                    }
                    val safeMiniArtRect = if (!miniArtRect.isEmpty) {
                        miniArtRect
                    } else {
                        val artSz = with(density) { 44.dp.toPx() }
                        val l = safeMiniRect.left + with(density) { 12.dp.toPx() }
                        val t = safeMiniRect.top + (safeMiniRect.height - artSz) / 2f
                        Rect(l, t, l + artSz, t + artSz)
                    }
                    val safeFullArtRect = if (!fullArtRect.isEmpty) {
                        fullArtRect
                    } else {
                        val maxSz = with(density) { 310.dp.toPx() }
                        val sz = minOf(rootW * 0.86f, maxSz)
                        val l = (rootW - sz) / 2f
                        val t = rootH * 0.16f
                        Rect(l, t, l + sz, t + sz)
                    }

                    if (showFullPlayer) {
                        val currentTrack = uiState.currentTrack
                        val miniCornerPx = with(density) { 24.dp.toPx() }
                        val midCornerPx = with(density) { 30.dp.toPx() }
                        val invP = 1f - morphP
                        val sideP = 1f - invP * invP * invP
                        val bottomP = 1f - invP * invP * invP * invP
                        val currentContainerRect = Rect(
                            left = lerpF(safeMiniRect.left, 0f, sideP),
                            top = lerpF(safeMiniRect.top, 0f, morphP),
                            right = lerpF(safeMiniRect.right, rootW, sideP),
                            bottom = lerpF(safeMiniRect.bottom, rootH, bottomP),
                        )
                        val currentCornerPx = if (morphP < 0.7f) {
                            lerpF(miniCornerPx, midCornerPx, morphP / 0.7f)
                        } else {
                            lerpF(midCornerPx, 0f, (morphP - 0.7f) / 0.3f)
                        }
                        val morphShape = MorphContainerShape(currentContainerRect, currentCornerPx)

                        // Softening scrim behind the expanding card
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = (0.48f * morphP).coerceIn(0f, 0.48f) }
                                .background(Color.Black),
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = (morphP / 0.14f).coerceIn(0f, 1f)
                                    if (morphP < 0.998f) {
                                        shape = morphShape
                                        clip = true
                                    }
                                },
                        ) {
                            NowPlayingSheet(
                                uiState = uiState,
                                accent = accentColor,
                                activePalette = activePalette,
                                onCollapse = { vm.setPlayerExpanded(false) },
                                onTogglePlay = vm::togglePlayPause,
                                onNext = vm::handleNext,
                                onPrev = vm::handlePrev,
                                onSeekFraction = vm::seekToFraction,
                                onToggleLike = vm::toggleLike,
                                onToggleShuffle = vm::toggleShuffle,
                                onCycleRepeat = vm::cycleRepeat,
                                onCyclePlaybackMode = vm::cyclePlaybackMode,
                                onVolumeChange = vm::setVolume,
                                onOpenEffects = { vm.setEffectsOpen(true) },
                                onOpenEq = { vm.setEqOpen(true) },
                                onAdjustLyricOffset = vm::adjustLyricOffset,
                                onRefreshLyrics = vm::refreshLyrics,
                                onPlayTrack = { t, q -> vm.playTrack(t, q) },
                                onReorderQueue = vm::reorderQueue,
                                onRemoveFromQueue = vm::removeFromQueue,
                                onClearQueue = vm::clearQueue,
                                onAddTrackToPlaylist = vm::addTrackToPlaylist,
                                onCreatePlaylist = vm::createPlaylist,
                                onBlockTrack = vm::blockTrack,
                                onBlockArtist = vm::blockArtist,
                                onUpdateSettings = vm::updateSettings,
                                spectrumProvider = vm::getSpectrumLevels,
                                onUpdateEq = vm::updateEq,
                                externalMorphMode = true,
                                hideArtworkDuringMorph = isMorphFlying && isMorphArtTabActive,
                                morphContentAlphaProvider = { ((playerMorph.value - 0.04f) / 0.30f).coerceIn(0f, 1f) },
                                morphTranslationYProvider = { lerpF(safeMiniRect.top, 0f, playerMorph.value.coerceIn(0f, 1f)) },
                                onArtworkBoundsChanged = {
                                    val ca = ((playerMorph.value - 0.04f) / 0.30f).coerceIn(0f, 1f)
                                    val contentShift = (1f - ca) * with(density) { 26.dp.toPx() }
                                    val shift = lerpF(safeMiniRect.top, 0f, playerMorph.value.coerceIn(0f, 1f)) + contentShift
                                    fullArtRect = it.translate(0f, -shift)
                                },
                                onArtTabActiveChanged = { isMorphArtTabActive = it },
                                onMorphDragStart = {
                                    isDraggingMorph = true
                                    morphDragStart = playerMorph.value
                                },
                                onMorphDragFraction = { frac ->
                                    morphScope.launch {
                                        playerMorph.snapTo((morphDragStart - frac).coerceIn(0.02f, 1f))
                                    }
                                },
                                onMorphDragEnd = { _, velocityY ->
                                    val collapsedFrac = 1f - playerMorph.value
                                    val shouldCollapse = velocityY > 900f || (collapsedFrac > 0.16f && velocityY > -500f)
                                    morphScope.launch {
                                        vm.setPlayerExpanded(!shouldCollapse)
                                        playerMorph.animateTo(
                                            targetValue = if (shouldCollapse) 0f else 1f,
                                            animationSpec = spring(dampingRatio = 1f, stiffness = 260f),
                                            initialVelocity = (-velocityY / rootH).coerceIn(-6f, 6f),
                                        )
                                        isDraggingMorph = false
                                    }
                                },
                            )
                        }

                        // Floating shared artwork gliding between mini player pill and full player center
                        if (isMorphFlying && isMorphArtTabActive && currentTrack != null) {
                            val artLeft = lerpF(safeMiniArtRect.left, safeFullArtRect.left, morphP)
                            val artTop = currentContainerRect.top +
                                lerpF(safeMiniArtRect.top - safeMiniRect.top, safeFullArtRect.top, morphP)
                            val artW = lerpF(safeMiniArtRect.width, safeFullArtRect.width, morphP).coerceAtLeast(1f)
                            val artH = lerpF(safeMiniArtRect.height, safeFullArtRect.height, morphP).coerceAtLeast(1f)
                            val miniArtCornerPx = with(density) {
                                if (settings.miniPlayerShape == MiniPlayerShape.CIRCULAR) 22.dp.toPx() else 12.dp.toPx()
                            }
                            val fullArtCornerPx = with(density) { 24.dp.toPx() }
                            val artCornerDp = with(density) { lerpF(miniArtCornerPx, fullArtCornerPx, morphP).toDp() }
                            TrackArtwork(
                                track = currentTrack,
                                isPlaying = false,
                                iconSize = with(density) { lerpF(18.dp.toPx(), 56.dp.toPx(), morphP).toDp() },
                                modifier = Modifier
                                    .layout { measurable, _ ->
                                        val w = artW.roundToInt().coerceAtLeast(1)
                                        val h = artH.roundToInt().coerceAtLeast(1)
                                        val placeable = measurable.measure(Constraints.fixed(w, h))
                                        layout(w, h) {
                                            placeable.placeRelative(artLeft.roundToInt(), artTop.roundToInt())
                                        }
                                    }
                                    .clip(RoundedCornerShape(artCornerDp))
                                    .graphicsLayer {
                                        alpha = 1f
                                    },
                            )
                        }
                    }

                    // Modals with smooth scrim fade + spring scale/slide enter & exit
                    AnimatedModalOverlay(
                        visible = uiState.effectsOpen,
                        onDismiss = { vm.setEffectsOpen(false) },
                    ) {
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

                    AnimatedModalOverlay(
                        visible = uiState.eqOpen,
                        onDismiss = { vm.setEqOpen(false) },
                    ) {
                        EqualizerModal(
                            eq = uiState.store.eq,
                            isPlaying = uiState.isPlaying,
                            spectrumProvider = vm::getSpectrumLevels,
                            accent = accentColor,
                            onUpdateEq = vm::updateEq,
                            onDismiss = { vm.setEqOpen(false) },
                        )
                    }

                    AnimatedVisibility(
                        visible = showCustomizeFont,
                        enter = slideInVertically(initialOffsetY = { it }, animationSpec = utSpring(0.88f, 320f)) + fadeIn(tween(220)),
                        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(220)) + fadeOut(tween(180)),
                    ) {
                        CustomizeFontScreen(
                            uiState = uiState,
                            initialWeightOffset = settings.fontWeightOffset,
                            initialRoundness = settings.fontRoundness,
                            initialOpticalSize = settings.fontOpticalSize,
                            accent = accentColor,
                            onSave = { weightOffset, roundness, opticalSize ->
                                vm.updateSettings {
                                    it.copy(
                                        appFont = AppFont.ALLO,
                                        fontWeightOffset = weightOffset,
                                        fontRoundness = roundness,
                                        fontOpticalSize = opticalSize,
                                    )
                                }
                                showCustomizeFont = false
                            },
                            onBack = { showCustomizeFont = false },
                        )
                    }

                    AnimatedVisibility(
                        visible = uiState.ytmSignInOpen,
                        enter = slideInVertically(initialOffsetY = { it }, animationSpec = utSpring(0.88f, 320f)) + fadeIn(tween(220)),
                        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(220)) + fadeOut(tween(180)),
                    ) {
                        YtmSignInDialog(
                            accent = accentColor,
                            isVerifying = uiState.ytmSignInVerifying,
                            errorMessage = uiState.ytmSignInError,
                            onCaptureSession = vm::completeYtmSignIn,
                            onDismiss = vm::closeYtmSignIn,
                        )
                    }
                    if (showNewPlaylistDialog) {
                        AlertDialog(
                            onDismissRequest = { showNewPlaylistDialog = false },
                            title = { Text("New playlist") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = newPlaylistName,
                                        onValueChange = { newPlaylistName = it },
                                        label = { Text("Playlist name") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("floating_new_playlist_name_input"),
                                    )
                                    OutlinedTextField(
                                        value = newPlaylistDesc,
                                        onValueChange = { newPlaylistDesc = it },
                                        label = { Text("Description (optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        val cleanName = newPlaylistName.trim()
                                        if (cleanName.isNotEmpty()) {
                                            vm.createPlaylist(cleanName, newPlaylistDesc.trim())
                                            showNewPlaylistDialog = false
                                        }
                                    },
                                    modifier = Modifier.testTag("floating_new_playlist_confirm"),
                                ) {
                                    Text("Create", color = accentColor, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showNewPlaylistDialog = false }) {
                                    Text("Cancel")
                                }
                            },
                        )
                    }
                }
    }
}

private fun lerpF(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private class MorphContainerShape(
    private val rect: Rect,
    private val cornerPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = Outline.Rounded(
        RoundRect(
            left = rect.left,
            top = rect.top,
            right = rect.right,
            bottom = rect.bottom,
            cornerRadius = CornerRadius(cornerPx, cornerPx),
        ),
    )
}

