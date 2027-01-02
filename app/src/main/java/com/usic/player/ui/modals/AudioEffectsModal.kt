package com.usic.player.ui.modals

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.usic.player.R
import com.usic.player.model.AudioFx
import com.usic.player.model.formatSpeed
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.theme.LocalUsicTokens
import kotlin.math.roundToInt

@Composable
fun AudioEffectsModal(
    fx: AudioFx,
    isLockedToSong: Boolean,
    chainAcrossQueue: Boolean,
    accent: Color,
    onUpdateFx: (AudioFx) -> Unit,
    onToggleLock: () -> Unit,
    onToggleChain: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalUsicTokens.current

    val glassBg = if (tokens.isLight) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.20f)
    val glassBorder = if (tokens.isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.20f)
    val rowBg = if (tokens.isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.07f)

    Column(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .clip(RoundedCornerShape(24.dp))
                .background(glassBg)
                .border(1.dp, glassBorder, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
                .testTag("audio_effects_modal"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Audio Effects",
                    color = tokens.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onUpdateFx(AudioFx()) },
                    modifier = Modifier.testTag("fx_reset_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, "Reset effects", tint = tokens.textMuted)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("fx_close_button"),
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.cd_close), tint = tokens.text)
                }
            }

            // Speed
            FxSliderRow(
                label = "Speed",
                valueText = formatSpeed(fx.speed),
                value = fx.speed,
                valueRange = 0.2f..2.0f,
                steps = 8,
                accent = accent,
                onValueChange = { v ->
                    val snapped = ((v * 5f).roundToInt() / 5f).coerceIn(0.2f, 2.0f)
                    onUpdateFx(fx.copy(speed = snapped))
                },
            )

            // Pitch Shift
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(rowBg)
                    .border(0.75.dp, glassBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .clickable { onUpdateFx(fx.copy(pitchShift = !fx.pitchShift)) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("fx_pitch_shift_row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pitch Shift", color = tokens.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Tie pitch naturally to playback speed", color = tokens.textMuted, fontSize = 11.5.sp)
                }
                Switch(
                    checked = fx.pitchShift,
                    onCheckedChange = { onUpdateFx(fx.copy(pitchShift = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent),
                )
            }

            // Reverb
            FxSliderRow(
                label = "Reverb",
                valueText = "${fx.reverb}%",
                value = fx.reverb.toFloat(),
                valueRange = 0f..100f,
                steps = 9,
                accent = accent,
                onValueChange = { v -> onUpdateFx(fx.copy(reverb = ((v / 10f).roundToInt() * 10).coerceIn(0, 100))) },
            )

            // Muffle
            FxSliderRow(
                label = "Muffle",
                valueText = "${fx.muffle}%",
                value = fx.muffle.toFloat(),
                valueRange = 0f..100f,
                steps = 9,
                accent = accent,
                onValueChange = { v -> onUpdateFx(fx.copy(muffle = ((v / 10f).roundToInt() * 10).coerceIn(0, 100))) },
            )

            // 8D Spatial Panning
            FxSliderRow(
                label = "8D Spatial Panning",
                valueText = "${fx.circle}%",
                value = fx.circle.toFloat(),
                valueRange = 0f..100f,
                steps = 4,
                accent = accent,
                onValueChange = { v -> onUpdateFx(fx.copy(circle = ((v / 20f).roundToInt() * 20).coerceIn(0, 100))) },
            )

            // Lock to song & Carry queue toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FxPillToggle(
                    label = if (isLockedToSong) "Locked to Song" else "Lock to Song",
                    active = isLockedToSong,
                    accent = accent,
                    icon = { Icon(if (isLockedToSong) Icons.Rounded.Lock else Icons.Rounded.LockOpen, null, modifier = Modifier.size(16.dp)) },
                    onClick = onToggleLock,
                    modifier = Modifier.weight(1f).testTag("fx_lock_button"),
                )
                FxPillToggle(
                    label = if (chainAcrossQueue) "Carry Queue On" else "Carry Queue Off",
                    active = chainAcrossQueue,
                    accent = accent,
                    onClick = onToggleChain,
                    modifier = Modifier.weight(1f).testTag("fx_chain_button"),
                )
            }

            Button(
                onClick = {
                    onDismiss()
                    onOpenEqualizer()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.copy(alpha = 0.26f),
                    contentColor = tokens.text,
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("fx_open_eq_button"),
            ) {
                Icon(Icons.Rounded.Equalizer, null, modifier = Modifier.size(18.dp), tint = accent)
                Spacer(Modifier.width(8.dp))
                Text("Open Equalizer", fontWeight = FontWeight.Bold)
            }
        }
}

@Composable
private fun FxSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = tokens.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(valueText, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
        )
    }
}

@Composable
private fun FxPillToggle(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
) {
    val tokens = LocalUsicTokens.current
    val pillBg by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.22f) else {
            if (tokens.isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.07f)
        },
        animationSpec = UtColorTween,
        label = "fx_pill_bg",
    )
    val pillBorder by animateColorAsState(
        targetValue = if (active) accent else {
            if (tokens.isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.18f)
        },
        animationSpec = UtColorTween,
        label = "fx_pill_border",
    )
    val pillText by animateColorAsState(
        targetValue = if (active) accent else tokens.text,
        animationSpec = UtColorTween,
        label = "fx_pill_text",
    )
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(pillBg)
            .border(1.dp, pillBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(modifier = Modifier.padding(end = 6.dp)) { icon() }
        }
        Text(
            text = label,
            color = pillText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
