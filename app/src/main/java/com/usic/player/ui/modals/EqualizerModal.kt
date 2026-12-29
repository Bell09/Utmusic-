package com.usic.player.ui.modals

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.usic.player.R
import com.usic.player.audio.SpectrumAudioProcessor
import com.usic.player.model.EQ_LABELS
import com.usic.player.model.EQ_PRESETS
import com.usic.player.model.EqSettings
import com.usic.player.model.EqualizerMode
import com.usic.player.ui.components.UtColorTween
import com.usic.player.ui.components.UtEasing
import com.usic.player.ui.components.UtQuickTween
import com.usic.player.ui.components.tapScale
import com.usic.player.ui.theme.LocalUsicTokens
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun EqualizerModal(
    eq: EqSettings,
    isPlaying: Boolean,
    spectrumProvider: () -> FloatArray,
    accent: Color,
    onUpdateEq: (EqSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .clip(RoundedCornerShape(24.dp))
            .background(if (tokens.isLight) Color(0xFFF6F7FB) else Color(0xFF0E1016))
            .border(1.dp, tokens.cardBorder, RoundedCornerShape(24.dp))
            .verticalScroll(rememberScrollState())
            .padding(18.dp)
            .testTag("equalizer_modal"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        EqualizerControlsBody(
            eq = eq,
            isPlaying = isPlaying,
            spectrumProvider = spectrumProvider,
            accent = accent,
            onUpdateEq = onUpdateEq,
            onDismiss = onDismiss,
            embedded = false,
        )
    }
}

@Composable
fun InlineEqualizerPanel(
    eq: EqSettings,
    isPlaying: Boolean,
    spectrumProvider: () -> FloatArray,
    accent: Color,
    secondaryColor: Color = accent,
    onUpdateEq: (EqSettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag("inline_equalizer_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EqualizerControlsBody(
            eq = eq,
            isPlaying = isPlaying,
            spectrumProvider = spectrumProvider,
            accent = accent,
            secondaryColor = secondaryColor,
            onUpdateEq = onUpdateEq,
            onDismiss = onClose,
            embedded = true,
        )
    }
}

@Composable
private fun EqualizerControlsBody(
    eq: EqSettings,
    isPlaying: Boolean,
    spectrumProvider: () -> FloatArray,
    accent: Color,
    secondaryColor: Color = accent,
    onUpdateEq: (EqSettings) -> Unit,
    onDismiss: () -> Unit,
    embedded: Boolean,
) {
    val tokens = LocalUsicTokens.current
    val headingColor = if (embedded) lerp(Color.White, accent, 0.22f) else tokens.textHeading
    val bodyTextColor = if (embedded) lerp(Color.White, secondaryColor, 0.16f).copy(alpha = 0.90f) else tokens.text
    val mutedColor = if (embedded) lerp(Color.White, secondaryColor, 0.24f).copy(alpha = 0.64f) else tokens.textMuted
    val cardBgColor = if (embedded) Color.Transparent else tokens.cardBg
    val cardBorderColor = if (embedded) lerp(Color.White, accent, 0.35f).copy(alpha = 0.22f) else tokens.cardBorder
    val onAccentColor = if (embedded) lerp(Color.White, accent, 0.14f) else tokens.textOnAccent
    val effectiveBands = remember(eq.bands, eq.mode, eq.toneX, eq.toneY, eq.focused) {
        if (eq.mode == EqualizerMode.DYNAMIC) {
            computeToneBands(eq.toneX, eq.toneY, eq.focused)
        } else {
            List(7) { idx -> eq.bands.getOrElse(idx) { 0f }.coerceIn(-12f, 12f) }
        }
    }

    // Header
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Equalizer",
                color = headingColor,
                fontSize = if (embedded) 22.sp else 21.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = when {
                    !eq.enabled -> "Bypassed"
                    eq.mode == EqualizerMode.DYNAMIC -> "Dynamic tone · ${if (eq.focused) "Focused" else "Broad"}"
                    else -> "Preset: ${eq.preset}"
                },
                color = mutedColor,
                fontSize = 11.5.sp,
            )
        }
        Switch(
            checked = eq.enabled,
            onCheckedChange = { onUpdateEq(eq.copy(enabled = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent),
            modifier = Modifier
                .tapScale(pressedScale = 0.92f)
                .testTag("eq_enable_switch"),
        )
        IconButton(
            onClick = {
                onUpdateEq(EqSettings(enabled = eq.enabled, mode = eq.mode, preset = "Flat"))
            },
            modifier = Modifier
                .tapScale(pressedScale = 0.84f)
                .testTag("eq_reset_button"),
        ) {
            Icon(Icons.Rounded.Refresh, "Reset EQ", tint = mutedColor)
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .tapScale(pressedScale = 0.84f)
                .testTag("eq_close_button"),
        ) {
            Icon(Icons.Rounded.Close, stringResource(R.string.cd_close), tint = headingColor)
        }
    }

    // Real-time audio spectrum + EQ response curve visualizer
    RealTimeEqVisualizer(
        bandsDb = effectiveBands,
        eqEnabled = eq.enabled,
        isPlaying = isPlaying,
        spectrumProvider = spectrumProvider,
        accent = accent,
        secondaryAccent = if (embedded) lerp(Color.White, secondaryColor, 0.36f) else headingColor,
        isLight = if (embedded) false else tokens.isLight,
        transparent = embedded,
        modifier = Modifier
            .fillMaxWidth()
            .height(if (embedded) 128.dp else 148.dp)
            .testTag("eq_live_visualizer"),
    )

    // Dynamic / Manual segmented switch
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (embedded) Color.White.copy(alpha = 0.05f)
                else if (tokens.isLight) Color.Black.copy(0.06f)
                else Color.White.copy(0.08f),
            )
            .then(
                if (embedded) Modifier.border(1.dp, cardBorderColor, RoundedCornerShape(12.dp))
                else Modifier,
            )
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(EqualizerMode.MANUAL to "Manual", EqualizerMode.DYNAMIC to "Dynamic").forEach { (mode, label) ->
            val active = eq.mode == mode
            val segBg by animateColorAsState(
                targetValue = when {
                    active && embedded -> accent.copy(alpha = 0.28f)
                    active -> accent
                    else -> Color.Transparent
                },
                animationSpec = UtColorTween,
                label = "eq_seg_bg",
            )
            val segBorder by animateColorAsState(
                targetValue = if (active && embedded) accent.copy(alpha = 0.55f) else Color.Transparent,
                animationSpec = UtColorTween,
                label = "eq_seg_border",
            )
            val segText by animateColorAsState(
                targetValue = if (active) onAccentColor else mutedColor,
                animationSpec = UtColorTween,
                label = "eq_seg_text",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .tapScale(pressedScale = 0.94f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(segBg)
                    .then(
                        if (embedded) Modifier.border(1.dp, segBorder, RoundedCornerShape(9.dp))
                        else Modifier,
                    )
                    .clickable { onUpdateEq(eq.copy(mode = mode)) }
                    .testTag("eq_mode_${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = segText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    // Preset selector chips (works from both Manual & Dynamic — switches to Manual with applied curve)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EQ_PRESETS.forEach { (name, vals) ->
            val active = eq.mode == EqualizerMode.MANUAL && eq.preset == name
            val chipBg by animateColorAsState(
                targetValue = when {
                    active && embedded -> accent.copy(alpha = 0.28f)
                    active -> accent
                    embedded -> Color.White.copy(alpha = 0.04f)
                    tokens.isLight -> Color.Black.copy(0.06f)
                    else -> Color.White.copy(0.10f)
                },
                animationSpec = UtColorTween,
                label = "eq_chip_bg",
            )
            val chipBorder by animateColorAsState(
                targetValue = when {
                    active && embedded -> accent.copy(alpha = 0.65f)
                    active -> accent
                    embedded -> cardBorderColor
                    else -> Color.White.copy(alpha = if (tokens.isLight) 0.08f else 0.14f)
                },
                animationSpec = UtColorTween,
                label = "eq_chip_border",
            )
            val chipText by animateColorAsState(
                targetValue = if (active) onAccentColor else bodyTextColor,
                animationSpec = UtColorTween,
                label = "eq_chip_text",
            )
            Box(
                modifier = Modifier
                    .tapScale(pressedScale = 0.92f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(chipBg)
                    .border(
                        1.dp,
                        chipBorder,
                        RoundedCornerShape(18.dp),
                    )
                    .clickable {
                        onUpdateEq(
                            eq.copy(
                                enabled = true,
                                mode = EqualizerMode.MANUAL,
                                preset = name,
                                bands = vals,
                            ),
                        )
                    }
                    .padding(horizontal = 13.dp, vertical = 8.dp)
                    .testTag("eq_preset_${name.lowercase().replace(' ', '_')}"),
            ) {
                Text(
                    text = name,
                    color = chipText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    AnimatedContent(
        targetState = eq.mode,
        transitionSpec = {
            (fadeIn(UtQuickTween) + scaleIn(initialScale = 0.96f, animationSpec = tween(220, easing = UtEasing))) togetherWith
                (fadeOut(tween(150)) + scaleOut(targetScale = 0.96f))
        },
        label = "eq_mode_body",
    ) { currentMode ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (currentMode == EqualizerMode.MANUAL) {
                // Custom 7-band vertical faders
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Custom frequencies",
                        color = bodyTextColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Double-tap band to reset",
                        color = mutedColor,
                        fontSize = 11.sp,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (embedded) 172.dp else 196.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EQ_LABELS.forEachIndexed { idx, label ->
                        val bandVal = eq.bands.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
                        VerticalEqFader(
                            label = label,
                            valueDb = bandVal,
                            enabled = eq.enabled,
                            accent = accent,
                            labelColor = mutedColor,
                            valueColor = if (eq.enabled) headingColor else mutedColor,
                            onValueChange = { nextVal ->
                                val next = eq.bands.toMutableList()
                                while (next.size < 7) next.add(0f)
                                next[idx] = nextVal.coerceIn(-12f, 12f)
                                onUpdateEq(eq.copy(enabled = true, preset = "Custom", bands = next))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("eq_band_$idx"),
                        )
                    }
                }
            } else {
                // Interactive 2D tone pad
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (embedded) 1.75f else 1.45f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (embedded) Color.Transparent
                            else if (tokens.isLight) Color.Black.copy(0.06f)
                            else Color.Black.copy(0.36f),
                        )
                        .border(1.dp, cardBorderColor, RoundedCornerShape(18.dp))
                        .pointerInput(eq.focused, eq.enabled) {
                            detectTapGestures { offset ->
                                val tx = ((offset.x / size.width.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
                                val ty = (1f - (offset.y / size.height.toFloat()) * 2f).coerceIn(-1f, 1f)
                                onUpdateEq(eq.copy(enabled = true, toneX = tx, toneY = ty, bands = computeToneBands(tx, ty, eq.focused)))
                            }
                        }
                        .pointerInput(eq.focused, eq.enabled) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val tx = ((change.position.x / size.width.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
                                val ty = (1f - (change.position.y / size.height.toFloat()) * 2f).coerceIn(-1f, 1f)
                                onUpdateEq(eq.copy(enabled = true, toneX = tx, toneY = ty, bands = computeToneBands(tx, ty, eq.focused)))
                            }
                        }
                        .testTag("eq_tone_pad"),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawLine(mutedColor.copy(0.24f), Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 2f)
                        drawLine(mutedColor.copy(0.24f), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 2f)

                        val px = ((eq.toneX + 1f) / 2f) * size.width
                        val py = ((1f - eq.toneY) / 2f) * size.height
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(accent.copy(alpha = 0.55f), Color.Transparent),
                                center = Offset(px, py),
                                radius = 78f,
                            ),
                            radius = 78f,
                            center = Offset(px, py),
                        )
                        drawCircle(color = accent, radius = 15f, center = Offset(px, py))
                        drawCircle(color = Color.White, radius = 6.5f, center = Offset(px, py))
                    }
                    Text("Mid-Forward", color = mutedColor, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                    Text("Scooped", color = mutedColor, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
                    Text("Warm", color = mutedColor, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp))
                    Text("Bright", color = mutedColor, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
                }

                // Broad / Focused curve shape toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(false to "Broad", true to "Focused").forEach { (isFocused, label) ->
                        val active = eq.focused == isFocused
                        val curveBg by animateColorAsState(
                            targetValue = if (active) accent.copy(0.22f) else cardBgColor,
                            animationSpec = UtColorTween,
                            label = "eq_curve_bg",
                        )
                        val curveBorder by animateColorAsState(
                            targetValue = if (active) accent else cardBorderColor,
                            animationSpec = UtColorTween,
                            label = "eq_curve_border",
                        )
                        val curveText by animateColorAsState(
                            targetValue = if (active) accent else bodyTextColor,
                            animationSpec = UtColorTween,
                            label = "eq_curve_text",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .tapScale(pressedScale = 0.94f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(curveBg)
                                .border(1.dp, curveBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    onUpdateEq(eq.copy(focused = isFocused, bands = computeToneBands(eq.toneX, eq.toneY, isFocused)))
                                }
                                .testTag("eq_curve_${label.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, color = curveText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    // L/R Balance slider (wired to SpectrumAudioProcessor in real time)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("L / R Balance", color = bodyTextColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            val balText = when {
                abs(eq.balance) < 0.05f -> "Center"
                eq.balance < 0f -> "L ${(-eq.balance * 100).roundToInt()}%"
                else -> "R ${(eq.balance * 100).roundToInt()}%"
            }
            Text(balText, color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = eq.balance,
            onValueChange = { onUpdateEq(eq.copy(balance = it.coerceIn(-1f, 1f))) },
            valueRange = -1f..1f,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.testTag("eq_balance_slider"),
        )
    }
}

@Composable
private fun RealTimeEqVisualizer(
    bandsDb: List<Float>,
    eqEnabled: Boolean,
    isPlaying: Boolean,
    spectrumProvider: () -> FloatArray,
    accent: Color,
    secondaryAccent: Color,
    isLight: Boolean,
    transparent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val barCount = SpectrumAudioProcessor.BAR_COUNT
    val smoothedBars = remember { FloatArray(barCount) }
    val peakHold = remember { FloatArray(barCount) }
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying) {
        while (true) {
            withFrameNanos { nanos ->
                val raw = spectrumProvider()
                var anyActive = false
                for (i in 0 until barCount) {
                    val target = if (isPlaying) raw.getOrElse(i) { 0f }.coerceIn(0f, 1f) else 0f
                    val current = smoothedBars[i]
                    val rate = if (target > current) 0.55f else 0.14f
                    val next = current + (target - current) * rate
                    smoothedBars[i] = if (next < 0.01f) 0f else next
                    if (smoothedBars[i] > peakHold[i]) {
                        peakHold[i] = smoothedBars[i]
                    } else {
                        peakHold[i] = (peakHold[i] - 0.008f).coerceAtLeast(smoothedBars[i])
                    }
                    if (smoothedBars[i] > 0.01f || peakHold[i] > 0.01f) anyActive = true
                }
                frameTick = nanos
                if (!isPlaying && !anyActive) {
                    // Stay idle until playback resumes
                }
            }
        }
    }

    val curveColor = if (eqEnabled) accent else secondaryAccent.copy(alpha = 0.45f)
    val bgColor = when {
        transparent -> Color.Transparent
        isLight -> Color.Black.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.48f)
    }
    val gridColor = when {
        transparent -> lerp(Color.White, accent, 0.30f).copy(alpha = 0.18f)
        isLight -> Color.Black.copy(alpha = 0.09f)
        else -> Color.White.copy(alpha = 0.10f)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .border(1.dp, gridColor, RoundedCornerShape(18.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 14.dp)) {
            // Read frameTick so Canvas invalidates each animation frame
            val _tick = frameTick
            val w = size.width
            val h = size.height
            val midY = h / 2f

            // Reference dB lines (+12 / 0 / -12)
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            drawLine(gridColor, Offset(0f, h * 0.15f), Offset(w, h * 0.15f), strokeWidth = 1.2f, pathEffect = dash)
            drawLine(gridColor.copy(alpha = gridColor.alpha * 1.6f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.6f)
            drawLine(gridColor, Offset(0f, h * 0.85f), Offset(w, h * 0.85f), strokeWidth = 1.2f, pathEffect = dash)

            // Real-time spectrum bars with peak-hold dots
            val gap = 4.dp.toPx()
            val barW = ((w - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
            val barBrush = Brush.verticalGradient(
                0f to secondaryAccent.copy(alpha = 0.85f),
                0.55f to accent.copy(alpha = 0.65f),
                1f to accent.copy(alpha = 0.18f),
            )
            for (i in 0 until barCount) {
                val x = i * (barW + gap)
                val norm = smoothedBars[i].coerceIn(0f, 1f)
                val minH = 4.dp.toPx()
                val barH = max(minH, norm * h * 0.88f)
                drawRoundRect(
                    brush = barBrush,
                    topLeft = Offset(x, h - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
                val peak = peakHold[i]
                if (peak > 0.04f) {
                    val py = (h - peak * h * 0.88f).coerceIn(2f, h - 2f)
                    drawRoundRect(
                        color = secondaryAccent.copy(alpha = 0.9f),
                        topLeft = Offset(x, py - 2.dp.toPx()),
                        size = Size(barW, 2.5.dp.toPx()),
                        cornerRadius = CornerRadius(2f, 2f),
                    )
                }
            }

            // Smooth cubic Bézier EQ response curve overlaid on top
            val pts = bandsDb.mapIndexed { idx, db ->
                val x = if (bandsDb.size > 1) idx * (w / (bandsDb.size - 1)) else w / 2f
                val normalized = if (eqEnabled) (db / 12f).coerceIn(-1f, 1f) else 0f
                val y = midY - normalized * (h * 0.35f)
                Offset(x, y)
            }

            if (pts.size >= 2) {
                val curvePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.lastIndex) {
                        val p0 = pts[i]
                        val p1 = pts[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(curvePath)
                    lineTo(pts.last().x, midY)
                    lineTo(pts.first().x, midY)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        0f to curveColor.copy(alpha = 0.24f),
                        1f to curveColor.copy(alpha = 0.02f),
                    ),
                )
                drawPath(
                    path = curvePath,
                    color = curveColor.copy(alpha = 0.32f),
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path = curvePath,
                    color = curveColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                )
                pts.forEach { pt ->
                    drawCircle(color = curveColor, radius = 4.5.dp.toPx(), center = pt)
                    drawCircle(color = Color.White, radius = 2.dp.toPx(), center = pt)
                }
            }
        }

        // Top-left live status badge & top-right scale labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (transparent) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.38f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) accent else Color.Gray),
                )
                Text(
                    text = if (isPlaying) "LIVE" else "IDLE",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                )
            }
            Text(
                text = "+12 dB",
                color = if (isLight) Color.Black.copy(0.45f) else Color.White.copy(0.45f),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Text(
            text = "-12 dB",
            color = if (isLight) Color.Black.copy(0.45f) else Color.White.copy(0.45f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun VerticalEqFader(
    label: String,
    valueDb: Float,
    enabled: Boolean,
    accent: Color,
    labelColor: Color,
    valueColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedDb by animateFloatAsState(
        targetValue = valueDb,
        animationSpec = tween(durationMillis = 80),
        label = "eq_fader_$label",
    )
    val trackColor = if (enabled) accent else labelColor.copy(alpha = 0.4f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "${if (valueDb > 0.4f) "+" else ""}${valueDb.roundToInt()}",
            color = valueColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { onValueChange(0f) },
                        onTap = { offset ->
                            val norm = (1f - offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            onValueChange((norm * 24f - 12f).roundToInt().toFloat())
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val norm = (1f - change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                        onValueChange(((norm * 24f - 12f) * 2f).roundToInt() / 2f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val padY = 10.dp.toPx()
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val midY = padY + usableH / 2f
                val trackW = 4.dp.toPx()

                // Background rail
                drawRoundRect(
                    color = labelColor.copy(alpha = 0.22f),
                    topLeft = Offset(cx - trackW / 2f, padY),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW, trackW),
                )

                // Zero tick mark
                drawLine(
                    color = labelColor.copy(alpha = 0.45f),
                    start = Offset(cx - 8.dp.toPx(), midY),
                    end = Offset(cx + 8.dp.toPx(), midY),
                    strokeWidth = 1.4f,
                )

                val norm = (animatedDb / 12f).coerceIn(-1f, 1f)
                val thumbY = midY - norm * (usableH / 2f)

                // Bipolar fill from 0 dB center line
                val fillTop = min(midY, thumbY)
                val fillH = max(midY, thumbY) - fillTop
                if (fillH > 1f) {
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(cx - trackW / 2f, fillTop),
                        size = Size(trackW, fillH),
                        cornerRadius = CornerRadius(trackW, trackW),
                    )
                }

                // Glowing thumb knob
                drawCircle(
                    color = trackColor.copy(alpha = 0.28f),
                    radius = 12.dp.toPx(),
                    center = Offset(cx, thumbY),
                )
                drawCircle(
                    color = trackColor,
                    radius = 7.5.dp.toPx(),
                    center = Offset(cx, thumbY),
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.2.dp.toPx(),
                    center = Offset(cx, thumbY),
                )
            }
        }

        Text(
            text = label,
            color = labelColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

private fun computeToneBands(toneX: Float, toneY: Float, focused: Boolean): List<Float> {
    val spread = if (focused) 1.35f else 0.9f
    return List(7) { i ->
        val p = (i - 3) / 3f // -1 (low) to +1 (high)
        val tilt = p * toneX * 6.5f
        val midShape = (1f - min(1f, abs(p) * spread)) * toneY * 7.5f - abs(p) * toneY * 2f
        (tilt + midShape).coerceIn(-12f, 12f)
    }
}
