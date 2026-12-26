package com.usic.player.ui.screens

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.ACCENT_SWATCHES
import com.usic.player.model.AppSettingsState
import com.usic.player.model.AppStyle
import com.usic.player.model.BackgroundMotion
import com.usic.player.model.DialTileStyle
import com.usic.player.model.MiniPlayerShape
import com.usic.player.model.QuickThemeId
import com.usic.player.model.ThemeMode
import com.usic.player.model.formatBytes
import com.usic.player.ui.components.VerticalLabel
import com.usic.player.ui.theme.LocalUsicTokens
import com.usic.player.ui.theme.parseHexColor
import com.usic.player.viewmodel.UsicUiState

enum class SettingsSection(val label: String) {
    ACCOUNT("Account"),
    APPEARANCE("Appearance"),
    PLAYER("Player"),
    CACHE("Cache"),
    DATABASE("Database"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: UsicUiState,
    accent: Color,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onUpdateSettings: ((AppSettingsState) -> AppSettingsState) -> Unit,
    onApplyQuickTheme: (QuickThemeId) -> Unit,
    onOpenEffects: () -> Unit,
    onOpenEq: () -> Unit,
    onClearLyricsCache: () -> Unit,
    onClearLocalAudio: () -> Unit,
    onResetSpeedDial: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalUsicTokens.current
    val context = LocalContext.current
    var section by remember { mutableStateOf(SettingsSection.APPEARANCE) }
    var showSwatches by remember { mutableStateOf(false) }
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
                .width(34.dp)
                .fillMaxHeight()
                .padding(top = 6.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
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
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(68.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { section = sec }
                            .testTag("settings_sec_${sec.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .offset(x = 1.dp)
                                    .width(2.5.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(accent),
                            )
                        }
                        VerticalLabel(
                            text = sec.label,
                            color = if (active) tokens.textHeading else tokens.textMuted.copy(alpha = 0.78f),
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        // Settings content pane
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(start = 6.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = section.label,
                        color = tokens.textHeading,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                    )
                }
            }

            if (!toast.isNullOrBlank()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.16f))
                            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(toast!!, color = tokens.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            when (section) {
                SettingsSection.ACCOUNT -> {
                    item {
                        SettingsCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Person, null, tint = accent, modifier = Modifier.size(24.dp))
                                }
                                Column {
                                    Text(
                                        text = uiState.user?.displayName ?: "Guest Listener",
                                        color = tokens.text,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "Live charts, Audius streams & local audio",
                                        color = tokens.textMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        CustomTabsIntent.Builder().build()
                                            .launchUrl(context, Uri.parse("https://music.youtube.com/"))
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_open_ytm"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open YouTube Music", color = tokens.text, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = onSignOut,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0x33EF4444),
                                    contentColor = Color(0xFFFCA5A5),
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_sign_out"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (uiState.user?.isGuest == true) "Exit guest" else "Sign out", fontWeight = FontWeight.SemiBold)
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
                                    QuickThemeId.APPLE to "Glass",
                                    QuickThemeId.GOOGLE to "Vibrant",
                                ).forEach { (preset, label) ->
                                    val active = settings.quickTheme == preset
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) accent.copy(alpha = 0.2f) else tokens.surfaceVariant.copy(alpha = 0.5f))
                                            .border(1.dp, if (active) accent else tokens.outline, RoundedCornerShape(12.dp))
                                            .clickable { onApplyQuickTheme(preset) }
                                            .testTag("preset_${preset.name.lowercase()}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (active) accent else tokens.text,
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

                    if (showSwatches) {
                        item {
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
            Text(
                text = value,
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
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
