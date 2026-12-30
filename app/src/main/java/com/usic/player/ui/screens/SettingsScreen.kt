package com.usic.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.usic.player.BuildConfig
import com.usic.player.R
import com.usic.player.audio.CrossfadeMath
import com.usic.player.data.LyricsTranslation
import com.usic.player.data.ytm.YtmAuthStatus
import com.usic.player.model.ACCENT_SWATCHES
import com.usic.player.model.AppFont
import com.usic.player.model.AppSettingsState
import com.usic.player.model.AppStyle
import com.usic.player.model.AudioQualityPreference
import com.usic.player.model.BackgroundMotion
import com.usic.player.model.CROSSFADE_PRESETS_MS
import com.usic.player.model.CrossfadeCurve
import com.usic.player.model.DialTileStyle
import com.usic.player.model.LyricsAlignment
import com.usic.player.model.LyricsTextSize
import com.usic.player.model.MiniPlayerShape
import com.usic.player.model.QuickThemeId
import com.usic.player.model.ThemeMode
import com.usic.player.model.formatBytes
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.components.UtQuickTween
import com.usic.player.ui.components.VerticalLabel
import com.usic.player.ui.components.headingGlowShadow
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.fontFamilyFor
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicUiState
import kotlin.math.roundToInt

enum class SettingsSection(val label: String) {
    ACCOUNT("Account"),
    APPEARANCE("Appearance"),
    PLAYER("Player"),
    CACHE("Cache"),
    DATABASE("Database"),
    STATS("Stats"),
}

private val SPONSOR_CATEGORY_PRESETS: List<Pair<String, List<String>>> = listOf(
    "Sponsor only" to listOf("sponsor"),
    "Standard" to listOf("sponsor", "selfpromo", "interaction"),
    "Extended" to listOf("sponsor", "selfpromo", "interaction", "intro", "outro"),
    "All categories" to listOf(
        "sponsor", "selfpromo", "interaction", "intro", "outro", "music_offtopic", "preview", "filler",
    ),
)

private val DURATION_FILTER_OPTIONS = listOf(30, 45, 60, 90)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: UsicUiState,
    accent: Color,
    onBack: () -> Unit,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit,
    onApplyQuickTheme: (QuickThemeId) -> Unit,
    onOpenEffects: () -> Unit,
    onOpenEq: () -> Unit,
    onClearLyricsCache: () -> Unit,
    onClearStreamCache: () -> Unit,
    onClearLocalAudio: () -> Unit,
    onResetSpeedDial: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onSignInYtm: () -> Unit,
    onVerifyYtmSession: () -> Unit,
    onSyncYtmLibrary: () -> Unit,
    onSignOutYtm: () -> Unit,
    onClearBlockedContent: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onOpenCustomizeFont: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    var section by remember { mutableStateOf(SettingsSection.APPEARANCE) }
    var showSwatches by remember { mutableStateOf(false) }
    var showFontPicker by remember { mutableStateOf(false) }
    var fontQuery by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf<String?>(null) }

    val settings = uiState.store.settings
    val bottomPadding = if (uiState.currentTrack != null) 152.dp else 96.dp

    Row(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
    ) {
        // Dedicated vertical left settings rail
        Column(
            modifier = Modifier
                .width(38.dp)
                .fillMaxHeight()
                .padding(top = 6.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onBack() }
                    .testTag("settings_back_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = tokens.text,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SettingsSection.entries.forEach { sec ->
                    val active = section == sec
                    val secColor by animateColorAsState(
                        targetValue = if (active) tokens.textHeading else tokens.textMuted.copy(alpha = 0.78f),
                        animationSpec = UtColorTween,
                        label = "sec_color_${sec.name}",
                    )
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .heightIn(min = 74.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { section = sec }
                            .testTag("settings_sec_${sec.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        VerticalLabel(
                            text = sec.label,
                            color = secColor,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        // Settings content pane with full-height vertical directional slide transition
        AnimatedContent(
            targetState = section,
            transitionSpec = {
                val movingDown = targetState.ordinal > initialState.ordinal
                val enter = slideInVertically(
                    animationSpec = tween(360, easing = FastOutSlowInEasing),
                    initialOffsetY = { h -> if (movingDown) h else -h },
                ) + fadeIn(tween(240, easing = FastOutSlowInEasing))
                val exit = slideOutVertically(
                    animationSpec = tween(360, easing = FastOutSlowInEasing),
                    targetOffsetY = { h -> if (movingDown) -h else h },
                ) + fadeOut(tween(200, easing = FastOutSlowInEasing))
                (enter togetherWith exit).using(SizeTransform(clip = true))
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clipToBounds(),
            label = "settings_section_slide",
        ) { currentSection ->
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 6.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 14.dp, top = 8.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = currentSection.label,
                            color = tokens.textHeading,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.8).sp,
                        )
                    }
                }

            item {
                AnimatedVisibility(
                    visible = !toast.isNullOrBlank(),
                    enter = expandVertically(tween(220, easing = UtEasing)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(180, easing = UtEasing)) + fadeOut(tween(140)),
                ) {
                    toast?.let { msg ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(msg, color = tokens.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            when (currentSection) {
                SettingsSection.ACCOUNT -> {
                    item {
                        val status = uiState.ytmAuthStatus
                        val profile = when (status) {
                            is YtmAuthStatus.Authenticated -> status.account
                            is YtmAuthStatus.Expired -> status.account
                            else -> null
                        }
                        SettingsCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!profile?.avatarUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = profile?.avatarUrl,
                                            contentDescription = "Account avatar",
                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Person, null, tint = accent, modifier = Modifier.size(26.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile?.displayName ?: uiState.user?.displayName ?: "Listener",
                                        color = tokens.text,
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = profile?.email ?: profile?.handle
                                            ?: "YouTube Music, LRCLIB lyrics & local audio",
                                        color = tokens.textMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            when (status) {
                                is YtmAuthStatus.Checking -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    ) {
                                        CircularProgressIndicator(color = accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Text("Checking YouTube Music session…", color = tokens.textMuted, fontSize = 13.sp)
                                    }
                                }

                                is YtmAuthStatus.Authenticated -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF10B981).copy(alpha = 0.14f))
                                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Connected to YouTube Music",
                                            color = tokens.text,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = onSyncYtmLibrary,
                                            enabled = !uiState.ytmLibrarySyncing,
                                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.textOnAccent),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("settings_ytm_sync"),
                                        ) {
                                            Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(17.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (uiState.ytmLibrarySyncing) "Syncing…" else "Sync library", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = onVerifyYtmSession,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("settings_ytm_verify"),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, null, tint = tokens.text, modifier = Modifier.size(17.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Verify", color = tokens.text, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = onSignOutYtm,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("settings_ytm_signout"),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sign out of YouTube Music", color = Color(0xFFFCA5A5), fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                is YtmAuthStatus.Expired -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.WarningAmber, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(18.dp))
                                        Text(status.reason, color = tokens.text, fontSize = 12.5.sp, lineHeight = 16.sp)
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = onSignInYtm,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.textOnAccent),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("settings_ytm_reauth"),
                                    ) {
                                        Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sign in again", fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = onSignOutYtm,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Text("Clear saved session", color = Color(0xFFFCA5A5), fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                is YtmAuthStatus.Error, YtmAuthStatus.SignedOut -> {
                                    if (status is YtmAuthStatus.Error) {
                                        Text(
                                            text = status.message,
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(bottom = 10.dp),
                                        )
                                    }
                                    Text(
                                        text = "Sign in with your Google account directly inside Utmusic to sync your YouTube Music playlists, liked songs, artists, and albums. Session credentials stay encrypted on this device.",
                                        color = tokens.textMuted,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = onSignInYtm,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.textOnAccent),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("settings_ytm_signin"),
                                    ) {
                                        Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sign in to YouTube Music", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsSection.APPEARANCE -> {
                    item {
                        SettingsCard {
                            Text("Quick style presets", color = tokens.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    QuickThemeId.DEFAULT to "Utmusic",
                                    QuickThemeId.GOOGLE to "Vibrant",
                                ).forEach { (preset, label) ->
                                    val active = settings.quickTheme == preset
                                    val presetBg by animateColorAsState(
                                        targetValue = if (active) accent.copy(alpha = 0.2f) else tokens.surfaceVariant.copy(alpha = 0.5f),
                                        animationSpec = UtColorTween,
                                        label = "preset_bg_${preset.name}",
                                    )
                                    val presetBorder by animateColorAsState(
                                        targetValue = if (active) accent else tokens.outline,
                                        animationSpec = UtColorTween,
                                        label = "preset_border_${preset.name}",
                                    )
                                    val presetText by animateColorAsState(
                                        targetValue = if (active) accent else tokens.text,
                                        animationSpec = UtColorTween,
                                        label = "preset_text_${preset.name}",
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(presetBg)
                                            .border(1.dp, presetBorder, RoundedCornerShape(12.dp))
                                            .clickable { onApplyQuickTheme(preset) }
                                            .testTag("preset_${preset.name.lowercase()}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            color = presetText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SettingsActionRow(
                            title = "Accent color",
                            subtitle = ACCENT_SWATCHES.find { it.hex.equals(settings.accentColor, true) }?.name ?: settings.accentColor,
                            trailing = {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(settings.accentColor))
                                        .border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                                )
                            },
                            onClick = { showSwatches = !showSwatches },
                            testTag = "settings_accent_picker",
                        )
                    }

                    if (currentSection == SettingsSection.APPEARANCE) {
                        item {
                            AnimatedVisibility(
                                visible = showSwatches,
                                enter = expandVertically(tween(240, easing = UtEasing)) + fadeIn(tween(200)),
                                exit = shrinkVertically(tween(200, easing = UtEasing)) + fadeOut(tween(150)),
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                ) {
                                    ACCENT_SWATCHES.forEach { sw ->
                                        val selected = settings.accentColor.equals(sw.hex, true)
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColor(sw.hex))
                                                .border(if (selected) 3.dp else 1.dp, if (selected) Color.White else Color.White.copy(0.25f), CircleShape)
                                                .clickable {
                                                    onUpdateSettings { it.copy(accentColor = sw.hex, quickTheme = QuickThemeId.CUSTOM) }
                                                }
                                                .testTag("swatch_${sw.name.lowercase().replace(' ', '_')}"),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (selected) Icon(Icons.Rounded.Check, sw.name, tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SettingsActionRow(
                            title = "Font",
                            subtitle = "${AppFont.entries.size} fonts · Tap to choose",
                            trailing = {
                                AnimatedContent(
                                    targetState = settings.appFont,
                                    transitionSpec = {
                                        (fadeIn(UtQuickTween) + slideInVertically { it / 2 }) togetherWith
                                            (fadeOut(tween(120)) + slideOutVertically { -it / 2 })
                                    },
                                    label = "settings_font_label",
                                ) { font ->
                                    Text(
                                        text = font.label,
                                        color = accent,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = fontFamilyFor(
                                            font,
                                            settings.fontWeightOffset,
                                            settings.fontRoundness,
                                            settings.fontOpticalSize,
                                        ),
                                    )
                                }
                            },
                            onClick = { showFontPicker = !showFontPicker },
                            testTag = "settings_font_picker",
                        )
                    }

                    if (showFontPicker) {
                        item(key = "font_search_bar") {
                            Row(
                                modifier = Modifier
                                    .animateItem()
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, tokens.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    if (fontQuery.isEmpty()) {
                                        Text(
                                            text = "Search ${AppFont.entries.size} fonts…",
                                            color = tokens.textMuted,
                                            fontSize = 13.5.sp,
                                        )
                                    }
                                    BasicTextField(
                                        value = fontQuery,
                                        onValueChange = { fontQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = tokens.text, fontSize = 13.5.sp),
                                        cursorBrush = SolidColor(accent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_font_search"),
                                    )
                                }
                                if (fontQuery.isNotEmpty()) {
                                    IconButton(onClick = { fontQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            tint = tokens.textMuted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        val filteredFonts = AppFont.entries.filter { font ->
                            fontQuery.isBlank() || font.label.contains(fontQuery.trim(), ignoreCase = true)
                        }

                        items(filteredFonts, key = { "font_${it.name}" }) { font ->
                            val selected = settings.appFont == font
                            val itemColor by animateColorAsState(
                                targetValue = if (selected) accent else tokens.text,
                                animationSpec = UtColorTween,
                                label = "font_opt_${font.name}",
                            )
                            val sampleFamily = fontFamilyFor(
                                font,
                                settings.fontWeightOffset,
                                settings.fontRoundness,
                                settings.fontOpticalSize,
                            )
                            Row(
                                modifier = Modifier
                                    .animateItem()
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onUpdateSettings { it.copy(appFont = font) }
                                    }
                                    .padding(horizontal = 8.dp)
                                    .testTag("font_option_${font.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "Aa",
                                    color = if (selected) accent else tokens.textMuted,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = sampleFamily,
                                    modifier = Modifier.width(34.dp),
                                )
                                Text(
                                    text = font.label,
                                    color = itemColor,
                                    fontSize = 15.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontFamily = sampleFamily,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected font",
                                        tint = accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SettingsActionRow(
                            title = "Customize font",
                            subtitle = if (settings.appFont == AppFont.ALLO) {
                                "Weight ${settings.fontWeightOffset} · Roundness ${settings.fontRoundness} · Optical ${settings.fontOpticalSize}"
                            } else {
                                "Tune Allo weight, roundness & optical size"
                            },
                            trailing = {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Customize font",
                                    tint = accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = onOpenCustomizeFont,
                            testTag = "settings_customize_font_button",
                        )
                    }

                    item {
                        val scalePct = (settings.fontScale * 100f).roundToInt()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text("Font size", color = tokens.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (scalePct == 100) "Default size" else "Tap percentage to reset",
                                        color = tokens.textMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                                Text(
                                    text = "$scalePct%",
                                    color = accent,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            onUpdateSettings { it.copy(fontScale = 1.0f) }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("settings_font_size_reset"),
                                )
                            }
                            Slider(
                                value = settings.fontScale.coerceIn(0.75f, 1.35f),
                                onValueChange = { raw ->
                                    val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.75f, 1.35f)
                                    if (snapped != settings.fontScale) {
                                        onUpdateSettings { it.copy(fontScale = snapped) }
                                    }
                                },
                                valueRange = 0.75f..1.35f,
                                steps = 11,
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = tokens.outline,
                                ),
                                modifier = Modifier.testTag("settings_font_size_slider"),
                            )
                        }
                    }

                    item {
                        SettingsCycleRow(
                            title = "Theme mode",
                            value = settings.themeMode.name.lowercase().replaceFirstChar { it.uppercase() },
                            accent = accent,
                            onClick = {
                                val next = when (settings.themeMode) {
                                    ThemeMode.DARK -> ThemeMode.LIGHT
                                    ThemeMode.LIGHT -> ThemeMode.VIBRANT
                                    ThemeMode.VIBRANT -> ThemeMode.DARK
                                }
                                onUpdateSettings { it.copy(themeMode = next, quickTheme = QuickThemeId.CUSTOM) }
                            },
                            testTag = "settings_theme_mode",
                        )
                    }

                    item {
                        SettingsToggleRow(
                            title = "Animated dynamic background",
                            subtitle = "Harmonic ambient orbs behind content",
                            checked = settings.ambientBackground,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(ambientBackground = v) } },
                            testTag = "settings_ambient_toggle",
                        )
                    }

                    item {
                        SettingsToggleRow(
                            title = "Dynamic artwork colors",
                            subtitle = "UI colors adapt to the playing song",
                            checked = settings.ambientFollowsArtwork,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(ambientFollowsArtwork = v) } },
                            testTag = "settings_artwork_colors_toggle",
                        )
                    }

                    item {
                        SettingsCycleRow(
                            title = "Background motion",
                            value = settings.backgroundMotion.name.lowercase().replaceFirstChar { it.uppercase() },
                            accent = accent,
                            onClick = {
                                val next = when (settings.backgroundMotion) {
                                    BackgroundMotion.AMBIENT -> BackgroundMotion.FLOWING
                                    BackgroundMotion.FLOWING -> BackgroundMotion.VIBRANT
                                    BackgroundMotion.VIBRANT -> BackgroundMotion.AMBIENT
                                }
                                onUpdateSettings { it.copy(backgroundMotion = next) }
                            },
                            testTag = "settings_motion",
                        )
                    }

                    item {
                        SettingsCycleRow(
                            title = "Surface style",
                            value = settings.appStyle.name.lowercase().replaceFirstChar { it.uppercase() },
                            accent = accent,
                            onClick = {
                                val next = when (settings.appStyle) {
                                    AppStyle.GLASS -> AppStyle.FROST
                                    AppStyle.FROST -> AppStyle.SOLID
                                    AppStyle.SOLID -> AppStyle.GLASS
                                }
                                onUpdateSettings { it.copy(appStyle = next, quickTheme = QuickThemeId.CUSTOM) }
                            },
                            testTag = "settings_surface_style",
                        )
                    }

                    item {
                        SettingsCycleRow(
                            title = "Mini player shape",
                            value = settings.miniPlayerShape.name.lowercase().replaceFirstChar { it.uppercase() },
                            accent = accent,
                            onClick = {
                                val next = if (settings.miniPlayerShape == MiniPlayerShape.SQUARED) {
                                    MiniPlayerShape.CIRCULAR
                                } else {
                                    MiniPlayerShape.SQUARED
                                }
                                onUpdateSettings { it.copy(miniPlayerShape = next) }
                            },
                            testTag = "settings_mini_shape",
                        )
                    }

                    item {
                        SettingsCycleRow(
                            title = "Thumbnail roundness",
                            value = when (settings.dialTileStyle) {
                                DialTileStyle.EDGE -> "Light"
                                DialTileStyle.GLASS -> "Medium"
                                DialTileStyle.NONE -> "None"
                            },
                            accent = accent,
                            onClick = {
                                val next = when (settings.dialTileStyle) {
                                    DialTileStyle.EDGE -> DialTileStyle.GLASS
                                    DialTileStyle.GLASS -> DialTileStyle.NONE
                                    DialTileStyle.NONE -> DialTileStyle.EDGE
                                }
                                onUpdateSettings { it.copy(dialTileStyle = next) }
                            },
                            testTag = "settings_thumbnail_roundness",
                        )
                    }
                }

                SettingsSection.PLAYER -> {
                    item {
                        SettingsToggleRow(
                            title = "Carry audio effects across queue",
                            subtitle = "Keep speed, reverb, and muffle active on next song",
                            checked = settings.audioFxChain,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(audioFxChain = v) } },
                            testTag = "settings_fx_chain_toggle",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Audio Effects",
                            subtitle = "Speed, pitch shift, reverb, muffle & 8D spatial",
                            trailing = { Icon(Icons.Rounded.AutoAwesome, null, tint = accent, modifier = Modifier.size(20.dp)) },
                            onClick = onOpenEffects,
                            testTag = "settings_open_fx",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Advanced Equalizer",
                            subtitle = "Dynamic tone pad or 7-band manual EQ",
                            trailing = { Icon(Icons.Rounded.Equalizer, null, tint = accent, modifier = Modifier.size(20.dp)) },
                            onClick = onOpenEq,
                            testTag = "settings_open_eq",
                        )
                    }
                    item {
                        SettingsCycleRow(
                            title = "Audio quality",
                            value = settings.audioQuality.label,
                            accent = accent,
                            onClick = {
                                val next = when (settings.audioQuality) {
                                    AudioQualityPreference.AUTO -> AudioQualityPreference.HIGH
                                    AudioQualityPreference.HIGH -> AudioQualityPreference.LOW
                                    AudioQualityPreference.LOW -> AudioQualityPreference.AUTO
                                }
                                onUpdateSettings { it.copy(audioQuality = next) }
                            },
                            testTag = "settings_audio_quality",
                        )
                    }
                    item {
                        CrossfadeSettingsCard(
                            crossfadeMs = settings.crossfadeMs,
                            curve = settings.crossfadeCurve,
                            crossfadeOnSkip = settings.crossfadeOnSkip,
                            gaplessPlayback = settings.gaplessPlayback,
                            accent = accent,
                            onDurationChange = { ms -> onUpdateSettings { it.copy(crossfadeMs = ms) } },
                            onCurveChange = { next -> onUpdateSettings { it.copy(crossfadeCurve = next) } },
                            onSkipToggle = { enabled -> onUpdateSettings { it.copy(crossfadeOnSkip = enabled) } },
                            onGaplessToggle = { enabled -> onUpdateSettings { it.copy(gaplessPlayback = enabled) } },
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "SponsorBlock",
                            subtitle = "Skip sponsor and promo segments automatically",
                            checked = settings.sponsorBlockEnabled,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(sponsorBlockEnabled = v) } },
                            testTag = "settings_sponsorblock_toggle",
                        )
                    }
                    item {
                        SettingsCycleRow(
                            title = "SponsorBlock categories",
                            value = sponsorCategoryLabel(settings.sponsorBlockCategories),
                            accent = accent,
                            onClick = {
                                val currentIdx = SPONSOR_CATEGORY_PRESETS.indexOfFirst {
                                    it.second.toSet() == settings.sponsorBlockCategories.toSet()
                                }
                                val next = SPONSOR_CATEGORY_PRESETS[(currentIdx + 1).mod(SPONSOR_CATEGORY_PRESETS.size)].second
                                onUpdateSettings { it.copy(sponsorBlockCategories = next) }
                            },
                            testTag = "settings_sponsorblock_categories",
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "Return YouTube Dislike",
                            subtitle = "Show like and dislike counts on the player",
                            checked = settings.rydEnabled,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(rydEnabled = v) } },
                            testTag = "settings_ryd_toggle",
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "Spread shuffle",
                            subtitle = "Keep songs by the same artist apart in shuffled queues",
                            checked = settings.spreadShuffle,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(spreadShuffle = v) } },
                            testTag = "settings_spread_shuffle_toggle",
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "Pause on mute",
                            subtitle = "Pause playback when device media volume is muted",
                            checked = settings.pauseOnMute,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(pauseOnMute = v) } },
                            testTag = "settings_pause_on_mute_toggle",
                        )
                    }
                    item {
                        SettingsCycleRow(
                            title = "Lyrics text size",
                            value = settings.lyricsTextSize.label,
                            accent = accent,
                            onClick = {
                                val next = when (settings.lyricsTextSize) {
                                    LyricsTextSize.SMALL -> LyricsTextSize.MEDIUM
                                    LyricsTextSize.MEDIUM -> LyricsTextSize.LARGE
                                    LyricsTextSize.LARGE -> LyricsTextSize.XLARGE
                                    LyricsTextSize.XLARGE -> LyricsTextSize.SMALL
                                }
                                onUpdateSettings { it.copy(lyricsTextSize = next) }
                            },
                            testTag = "settings_lyrics_text_size",
                        )
                    }
                    item {
                        SettingsCycleRow(
                            title = "Lyrics alignment",
                            value = settings.lyricsAlignment.label,
                            accent = accent,
                            onClick = {
                                val next = when (settings.lyricsAlignment) {
                                    LyricsAlignment.START -> LyricsAlignment.CENTER
                                    LyricsAlignment.CENTER -> LyricsAlignment.END
                                    LyricsAlignment.END -> LyricsAlignment.START
                                }
                                onUpdateSettings { it.copy(lyricsAlignment = next) }
                            },
                            testTag = "settings_lyrics_alignment",
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "Lyrics auto-scroll",
                            subtitle = "Follow the active synced lyric line",
                            checked = settings.lyricsAutoScroll,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(lyricsAutoScroll = v) } },
                            testTag = "settings_lyrics_autoscroll_toggle",
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "Keep screen on for lyrics",
                            subtitle = "Prevent the display from sleeping in lyrics view",
                            checked = settings.lyricsKeepScreenOn,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(lyricsKeepScreenOn = v) } },
                            testTag = "settings_lyrics_screen_on_toggle",
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "Romanize lyrics",
                            subtitle = "Show romanized text under foreign-language lines",
                            checked = settings.lyricsRomanize,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(lyricsRomanize = v) } },
                            testTag = "settings_lyrics_romanize_toggle",
                        )
                    }
                    item {
                        SettingsCycleRow(
                            title = "Translate lyrics",
                            value = LyricsTranslation.languageLabel(settings.lyricsTranslationLanguage),
                            accent = accent,
                            onClick = {
                                val next = LyricsTranslation.nextLanguage(settings.lyricsTranslationLanguage)
                                onUpdateSettings { it.copy(lyricsTranslationLanguage = next) }
                            },
                            testTag = "settings_lyrics_translation_language",
                        )
                    }
                }

                SettingsSection.CACHE -> {
                    item {
                        SettingsCard {
                            Text("Storage usage", color = tokens.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "App settings & metadata: ${formatBytes(uiState.storageBytes)}",
                                color = tokens.textMuted,
                                fontSize = 13.sp,
                            )
                            Text(
                                text = "Saved local audio: ${uiState.store.localTracks.size} songs (${formatBytes(uiState.localAudioBytes)})",
                                color = tokens.textMuted,
                                fontSize = 13.sp,
                            )
                            Text(
                                text = "Cached lyrics: ${uiState.lyricsCacheCount} entries",
                                color = tokens.textMuted,
                                fontSize = 13.sp,
                            )
                            Text(
                                text = "Cached stream URLs: ${uiState.streamCacheCount} entries",
                                color = tokens.textMuted,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    item {
                        SettingsActionRow(
                            title = "Clear cached lyrics",
                            subtitle = "${uiState.lyricsCacheCount} cached lyric entries",
                            trailing = { Icon(Icons.Rounded.GraphicEq, null, tint = tokens.textMuted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                onClearLyricsCache()
                                toast = "Cleared cached lyrics."
                            },
                            testTag = "settings_clear_lyrics",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Clear cached stream URLs",
                            subtitle = "${uiState.streamCacheCount} resolved YouTube Music streams",
                            trailing = { Icon(Icons.Rounded.Refresh, null, tint = tokens.textMuted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                onClearStreamCache()
                                toast = "Cleared cached stream URLs."
                            },
                            testTag = "settings_clear_streams",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Clear saved local songs",
                            subtitle = "${uiState.store.localTracks.size} songs · ${formatBytes(uiState.localAudioBytes)}",
                            trailing = { Text("Clear", color = Color(0xFFFCA5A5), fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                onClearLocalAudio()
                                toast = "Removed all imported local songs."
                            },
                            testTag = "settings_clear_local",
                        )
                    }
                }

                SettingsSection.DATABASE -> {
                    item {
                        SettingsActionRow(
                            title = "Reset quick picks",
                            subtitle = "Clear pinned Speed Dial tracks",
                            trailing = { Icon(Icons.Rounded.Restore, null, tint = tokens.textMuted, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                onResetSpeedDial()
                                toast = "Speed Dial pins reset."
                            },
                            testTag = "settings_reset_quick_picks",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Clear search history",
                            subtitle = "${uiState.store.searchHistory.size} saved searches",
                            trailing = { Text("Clear", color = tokens.textMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                onClearSearchHistory()
                                toast = "Search history cleared."
                            },
                            testTag = "settings_clear_history",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Backup",
                            subtitle = "Export settings, likes, and playlists as JSON",
                            trailing = { Icon(Icons.Rounded.Save, null, tint = accent, modifier = Modifier.size(20.dp)) },
                            onClick = { onExportBackup() },
                            testTag = "settings_backup_export",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Restore",
                            subtitle = "Import a saved Utmusic JSON backup file",
                            trailing = { Icon(Icons.Rounded.UploadFile, null, tint = accent, modifier = Modifier.size(20.dp)) },
                            onClick = { onImportBackup() },
                            testTag = "settings_backup_import",
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "Hide explicit tracks",
                            subtitle = "Filter explicit songs from feeds and search",
                            checked = settings.contentFilterExplicit,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(contentFilterExplicit = v) } },
                            testTag = "settings_filter_explicit_toggle",
                        )
                    }
                    item {
                        SettingsToggleRow(
                            title = "Hide short tracks",
                            subtitle = "Filter tracks shorter than the minimum duration",
                            checked = settings.contentFilterShort,
                            accent = accent,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(contentFilterShort = v) } },
                            testTag = "settings_filter_short_toggle",
                        )
                    }
                    item {
                        SettingsCycleRow(
                            title = "Minimum track duration",
                            value = "${settings.contentFilterMinDurationSec}s",
                            accent = accent,
                            onClick = {
                                val idx = DURATION_FILTER_OPTIONS.indexOf(settings.contentFilterMinDurationSec)
                                val next = DURATION_FILTER_OPTIONS[(idx + 1).mod(DURATION_FILTER_OPTIONS.size)]
                                onUpdateSettings { it.copy(contentFilterMinDurationSec = next) }
                            },
                            testTag = "settings_filter_min_duration",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Blocked tracks & artists",
                            subtitle = "${uiState.store.blockedTrackIds.size} tracks · ${uiState.store.blockedArtists.size} artists blocked",
                            trailing = { Text("Clear", color = tokens.textMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                onClearBlockedContent()
                                toast = "Blocked tracks and artists cleared."
                            },
                            testTag = "settings_clear_blocked",
                        )
                    }
                    item {
                        SettingsActionRow(
                            title = "Check for updates",
                            subtitle = when {
                                uiState.updateChecking -> "Checking GitHub releases…"
                                uiState.updateInfo != null -> "Update ${uiState.updateInfo?.version.orEmpty()} available (current ${BuildConfig.VERSION_NAME})"
                                !uiState.updateError.isNullOrBlank() -> uiState.updateError
                                else -> "Current version ${BuildConfig.VERSION_NAME}"
                            },
                            trailing = {
                                if (uiState.updateChecking) {
                                    CircularProgressIndicator(
                                        color = accent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(Icons.Rounded.Refresh, null, tint = accent, modifier = Modifier.size(20.dp))
                                }
                            },
                            onClick = onCheckForUpdates,
                            testTag = "settings_check_updates",
                        )
                    }
                    uiState.updateInfo?.let { info ->
                        item {
                            SettingsActionRow(
                                title = "Open update ${info.version}",
                                subtitle = info.url,
                                trailing = { Icon(Icons.Rounded.UploadFile, null, tint = accent, modifier = Modifier.size(20.dp)) },
                                onClick = { onOpenUrl(info.url) },
                                testTag = "settings_open_update",
                            )
                        }
                    }
                }

                SettingsSection.STATS -> {
                    val stats = uiState.listeningStats
                    item {
                        SettingsCard {
                            Text("Overview", color = tokens.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            statLine("Tracks", stats.totalTracks.toString(), tokens)
                            statLine("Artists", stats.totalArtists.toString(), tokens)
                            statLine("Albums", stats.totalAlbums.toString(), tokens)
                            statLine("Liked songs", stats.likedCount.toString(), tokens)
                            statLine("Playlists", stats.playlistCount.toString(), tokens)
                            statLine("Local songs", stats.localCount.toString(), tokens)
                            statLine("Total plays", stats.totalPlays.toString(), tokens)
                            statLine("Listening time", formatListeningDuration(stats.totalListeningMs), tokens)
                        }
                    }
                    if (stats.topArtists.isNotEmpty()) {
                        item {
                            SettingsCard {
                                Text("Top artists", color = tokens.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                stats.topArtists.forEachIndexed { idx, artist ->
                                    statLine("${idx + 1}. ${artist.artist}", "${artist.plays} plays", tokens)
                                }
                            }
                        }
                    }
                    if (stats.topTracks.isNotEmpty()) {
                        item {
                            SettingsCard {
                                Text("Top tracks", color = tokens.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                stats.topTracks.forEachIndexed { idx, stat ->
                                    statLine(
                                        "${idx + 1}. ${stat.track.title}",
                                        "${stat.track.artist} · ${stat.plays} plays",
                                        tokens,
                                    )
                                }
                            }
                        }
                    }
                    item {
                        SettingsCard {
                            Text("Recently played", color = tokens.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            if (stats.recentTracks.isEmpty()) {
                                Text("No listening history yet.", color = tokens.textMuted, fontSize = 12.5.sp)
                            } else {
                                stats.recentTracks.forEach { track ->
                                    statLine(track.title, track.artist, tokens)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
        content()
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
    testTag: String,
) {
    val tokens = LocalUsicTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = tokens.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = tokens.textMuted, fontSize = 12.sp)
        }
        trailing()
    }
}

@Composable
private fun SettingsCycleRow(
    title: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    SettingsActionRow(
        title = title,
        subtitle = "Tap to cycle",
        trailing = {
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    (fadeIn(UtQuickTween) + slideInVertically { it / 2 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically { -it / 2 })
                },
                label = "cycle_value_$testTag",
            ) { v ->
                Text(
                    text = v,
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        onClick = onClick,
        testTag = testTag,
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val tokens = LocalUsicTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = tokens.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = tokens.textMuted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
            ),
        )
    }
}

@Composable
private fun statLine(label: String, value: String, tokens: com.usic.player.ui.theme.UsicTokens) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = tokens.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            color = tokens.textMuted,
            fontSize = 12.5.sp,
            maxLines = 1,
        )
    }
}

private fun sponsorCategoryLabel(categories: List<String>): String =
    SPONSOR_CATEGORY_PRESETS.firstOrNull { it.second.toSet() == categories.toSet() }?.first
        ?: if (categories.isEmpty()) "None" else "${categories.size} categories"

private fun formatListeningDuration(ms: Long): String {
    val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrossfadeSettingsCard(
    crossfadeMs: Int,
    curve: CrossfadeCurve,
    crossfadeOnSkip: Boolean,
    gaplessPlayback: Boolean,
    accent: Color,
    onDurationChange: (Int) -> Unit,
    onCurveChange: (CrossfadeCurve) -> Unit,
    onSkipToggle: (Boolean) -> Unit,
    onGaplessToggle: (Boolean) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    val enabled = crossfadeMs > 0
    val durationLabel = CrossfadeMath.formatDuration(crossfadeMs)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Crossfade",
                    color = tokens.textHeading,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(shadow = headingGlowShadow(accent, tokens.isLight, blurRadius = 10f, alpha = 0.24f)),
                )
                Text(
                    text = if (enabled) {
                        "Overlap tracks for $durationLabel using ${curve.label.lowercase()} fade"
                    } else {
                        "Blend smoothly from one track into the next"
                    },
                    color = tokens.textMuted,
                    fontSize = 12.sp,
                )
            }
            AnimatedContent(
                targetState = durationLabel,
                transitionSpec = {
                    (fadeIn(UtQuickTween) + slideInVertically { it / 2 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically { -it / 2 })
                },
                label = "crossfade_duration_label",
            ) { label ->
                Text(
                    text = label,
                    color = if (enabled) accent else tokens.textMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    style = if (enabled) {
                        TextStyle(shadow = headingGlowShadow(accent, tokens.isLight, blurRadius = 8f, alpha = 0.28f))
                    } else TextStyle.Default,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }

        // Preset duration chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CROSSFADE_PRESETS_MS.forEach { presetMs ->
                val selected = crossfadeMs == presetMs
                val chipBg by animateColorAsState(
                    targetValue = if (selected) accent.copy(alpha = 0.22f) else tokens.surfaceVariant.copy(alpha = 0.42f),
                    animationSpec = UtColorTween,
                    label = "cf_chip_bg_$presetMs",
                )
                val chipBorder by animateColorAsState(
                    targetValue = if (selected) accent else tokens.outline.copy(alpha = 0.55f),
                    animationSpec = UtColorTween,
                    label = "cf_chip_border_$presetMs",
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tapScale()
                        .clip(RoundedCornerShape(10.dp))
                        .background(chipBg)
                        .border(1.dp, chipBorder, RoundedCornerShape(10.dp))
                        .clickable { onDurationChange(presetMs) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("settings_crossfade_preset_${presetMs / 1000}s"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = CrossfadeMath.formatDuration(presetMs),
                        color = if (selected) accent else tokens.text,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

        // Fine-tune slider (0s..12s in 0.5s increments)
        Slider(
            value = (crossfadeMs / 1000f).coerceIn(0f, 12f),
            onValueChange = { raw ->
                val snappedMs = ((raw * 2f).roundToInt() * 500).coerceIn(0, 12_000)
                if (snappedMs != crossfadeMs) {
                    onDurationChange(snappedMs)
                }
            },
            valueRange = 0f..12f,
            steps = 23,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = tokens.outline.copy(alpha = 0.6f),
            ),
            modifier = Modifier.testTag("settings_crossfade_slider"),
        )

        AnimatedVisibility(
            visible = enabled,
            enter = expandVertically(tween(240, easing = UtEasing)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(200, easing = UtEasing)) + fadeOut(tween(150)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Visual preview of the overlapping outgoing and incoming fade curves
                CrossfadeCurvePreview(
                    curve = curve,
                    accent = accent,
                    mutedColor = tokens.textMuted.copy(alpha = 0.55f),
                    gridColor = tokens.outline.copy(alpha = 0.3f),
                )

                Text(
                    text = "Fade curve",
                    color = tokens.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CrossfadeCurve.entries.forEach { option ->
                        val selected = curve == option
                        val optBg by animateColorAsState(
                            targetValue = if (selected) accent.copy(alpha = 0.22f) else tokens.surfaceVariant.copy(alpha = 0.4f),
                            animationSpec = UtColorTween,
                            label = "cf_curve_bg_${option.name}",
                        )
                        val optBorder by animateColorAsState(
                            targetValue = if (selected) accent else tokens.outline.copy(alpha = 0.5f),
                            animationSpec = UtColorTween,
                            label = "cf_curve_border_${option.name}",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .tapScale()
                                .clip(RoundedCornerShape(12.dp))
                                .background(optBg)
                                .border(1.dp, optBorder, RoundedCornerShape(12.dp))
                                .clickable { onCurveChange(option) }
                                .padding(horizontal = 6.dp)
                                .testTag("settings_crossfade_curve_${option.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.label,
                                color = if (selected) accent else tokens.text,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Text(
                    text = curve.subtitle,
                    color = tokens.textMuted,
                    fontSize = 11.5.sp,
                )

                SettingsToggleRow(
                    title = "Crossfade on manual skip",
                    subtitle = "Blend smoothly when tapping next or previous",
                    checked = crossfadeOnSkip,
                    accent = accent,
                    onCheckedChange = onSkipToggle,
                    testTag = "settings_crossfade_skip_toggle",
                )
            }
        }

        SettingsToggleRow(
            title = "Gapless playback",
            subtitle = "Preload the next track early for seamless transitions",
            checked = gaplessPlayback,
            accent = accent,
            onCheckedChange = onGaplessToggle,
            testTag = "settings_gapless_toggle",
        )
    }
}

@Composable
private fun CrossfadeCurvePreview(
    curve: CrossfadeCurve,
    accent: Color,
    mutedColor: Color,
    gridColor: Color,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(gridColor.copy(alpha = 0.25f))
            .border(1.dp, gridColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val samples = 48
            val outPath = Path()
            val inPath = Path()

            // Subtle midline reference
            drawLine(
                color = gridColor,
                start = Offset(0f, h * 0.5f),
                end = Offset(w, h * 0.5f),
                strokeWidth = 1.dp.toPx(),
            )

            for (i in 0..samples) {
                val t = i.toFloat() / samples
                val (outG, inG) = CrossfadeMath.computeGains(t, curve)
                val x = t * w
                val outY = h - (outG * h)
                val inY = h - (inG * h)
                if (i == 0) {
                    outPath.moveTo(x, outY)
                    inPath.moveTo(x, inY)
                } else {
                    outPath.lineTo(x, outY)
                    inPath.lineTo(x, inY)
                }
            }

            // Soft glow underneath incoming curve
            drawPath(
                path = inPath,
                color = accent.copy(alpha = 0.28f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
            )
            // Outgoing curve
            drawPath(
                path = outPath,
                color = mutedColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
            // Incoming curve
            drawPath(
                path = inPath,
                color = accent,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}
