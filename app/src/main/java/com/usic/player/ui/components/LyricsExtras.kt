package com.usic.player.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.data.LyricsTranslation
import com.usic.player.model.LyricLine
import com.usic.player.model.LyricsAlignment
import com.usic.player.ui.theme.LocalAlloFontFamily
import kotlin.math.roundToLong

const val LYRICS_TEXT_POSITION_TOP = "TOP"
const val LYRICS_TEXT_POSITION_CENTER = "CENTER"
const val LYRICS_TEXT_POSITION_BOTTOM = "BOTTOM"

fun lyricsTextPositionAnchor(position: String): Float =
    when (position.uppercase()) {
        LYRICS_TEXT_POSITION_TOP -> 0.16f
        LYRICS_TEXT_POSITION_BOTTOM -> 0.56f
        else -> LYRICS_SCROLL_ANCHOR
    }

/**
 * Display-rate interpolated playback clock anchored to ExoPlayer's position for smooth
 * 60–120fps word/glyph sweeps without drifting ahead during stalls or buffering.
 */
@Composable
fun rememberLyricsSmoothedPosition(
    rawPositionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    speed: Float,
    durationMs: Long,
    offsetMs: Long,
    leadMs: Long,
): Long {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var smoothPosMs by remember { mutableLongStateOf(rawPositionMs) }
    LaunchedEffect(rawPositionMs, isPlaying, isBuffering, speed, safeDuration) {
        val anchorPos = rawPositionMs.coerceIn(0L, safeDuration)
        smoothPosMs = anchorPos
        if (isPlaying && !isBuffering) {
            val anchorFrameMs = withFrameMillis { it }
            val clampedSpeed = speed.coerceIn(0.2f, 2.0f)
            while (true) {
                val frameMs = withFrameMillis { it }
                val elapsed = ((frameMs - anchorFrameMs) * clampedSpeed).roundToLong().coerceIn(0L, 180L)
                smoothPosMs = (anchorPos + elapsed).coerceAtMost(safeDuration)
            }
        }
    }
    val appliedLead = if (isPlaying && !isBuffering) leadMs else 0L
    return smoothPosMs + offsetMs + appliedLead
}

/** Applies a stronger progressive top/bottom edge fade mask when enabled. */
fun Modifier.lyricsProgressiveBlur(enabled: Boolean): Modifier =
    if (!enabled) {
        this
    } else {
        this
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val h = size.height.coerceAtLeast(1f)
                val topEnd = (92.dp.toPx() / h).coerceIn(0.10f, 0.30f)
                val bottomStart = (1f - 108.dp.toPx() / h).coerceIn(0.68f, 0.88f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        topEnd * 0.45f to Color.Black.copy(alpha = 0.25f),
                        topEnd to Color.Black,
                        bottomStart to Color.Black,
                        bottomStart + (1f - bottomStart) * 0.55f to Color.Black.copy(alpha = 0.25f),
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
    }

/**
 * Active lyric renderer wrapping [AnimatedWordLyrics] with optional subtle background-vocal line.
 */
@Composable
fun AnimatedGlyphLyrics(
    line: LyricLine,
    positionMs: Long,
    accent: Color,
    fontSize: Float,
    alignment: LyricsAlignment,
    style: LyricsAnimationStyle = LyricsAnimationStyle.APPLE,
    maxLines: Int = 4,
    lineHeightMultiplier: Float = 1.28f,
    fillWidth: Boolean = true,
    backgroundText: String? = null,
    modifier: Modifier = Modifier,
) {
    val colAlign = when (alignment) {
        LyricsAlignment.START -> Alignment.Start
        LyricsAlignment.CENTER -> Alignment.CenterHorizontally
        LyricsAlignment.END -> Alignment.End
    }
    val textAlign = when (alignment) {
        LyricsAlignment.START -> TextAlign.Start
        LyricsAlignment.CENTER -> TextAlign.Center
        LyricsAlignment.END -> TextAlign.End
    }
    val cleanBg = backgroundText?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals(line.text.trim(), ignoreCase = true)
    }

    Column(
        modifier = if (fillWidth) modifier.fillMaxWidth() else modifier,
        horizontalAlignment = colAlign,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AnimatedWordLyrics(
            line = line,
            positionMs = positionMs,
            accent = accent,
            fontSize = fontSize,
            alignment = alignment,
            style = style,
            maxLines = maxLines,
            lineHeightMultiplier = lineHeightMultiplier,
            fillWidth = fillWidth,
        )
        AnimatedVisibility(
            visible = cleanBg != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            if (cleanBg != null) {
                Text(
                    text = cleanBg,
                    color = Color.White.copy(alpha = 0.60f),
                    fontFamily = LocalAlloFontFamily.current,
                    fontSize = (fontSize * 0.72f).coerceAtLeast(11f).sp,
                    fontWeight = FontWeight.Medium,
                    fontStyle = FontStyle.Italic,
                    textAlign = textAlign,
                    lineHeight = (fontSize * 0.92f).sp,
                    maxLines = 2,
                    modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Multi-line selection + copy/share helpers
// ---------------------------------------------------------------------------

@Stable
class LyricsSelectionState {
    var selected by mutableStateOf<Set<Int>>(emptySet())
        private set

    val isActive: Boolean get() = selected.isNotEmpty()

    fun enter(index: Int) {
        selected = setOf(index)
    }

    fun toggle(index: Int) {
        selected = if (index in selected) selected - index else selected + index
    }

    fun clear() {
        selected = emptySet()
    }

    fun selectedText(lyrics: List<LyricLine>): String =
        selected.sorted()
            .mapNotNull { idx -> lyrics.getOrNull(idx)?.text?.trim()?.takeIf { it.isNotEmpty() } }
            .joinToString("\n")
}

@Composable
fun rememberLyricsSelectionState(): LyricsSelectionState = remember { LyricsSelectionState() }

fun copyLyricsToClipboard(context: Context, text: String) {
    if (text.isBlank()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Lyrics", text))
}

fun shareLyricsText(context: Context, text: String) {
    if (text.isBlank()) return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share lyrics"))
}

@Composable
fun LyricsSelectionBar(
    count: Int,
    accent: Color,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFF14161D).copy(alpha = 0.94f))
            .border(1.dp, accent.copy(alpha = 0.55f), CircleShape)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("lyrics_selection_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "$count selected",
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(end = 6.dp),
        )
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy selected lyrics",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onShare) {
            Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = "Share selected lyrics",
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancel selection",
                tint = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Timestamped lyrics editor dialog
// ---------------------------------------------------------------------------

private fun formatLrcTime(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val min = safe / 60_000L
    val sec = (safe % 60_000L) / 1000L
    val centi = (safe % 1000L) / 10L
    return String.format("%02d:%02d.%02d", min, sec, centi)
}

private val LRC_LINE_REGEX = Regex("""^\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]\s*(.*)$""")

private fun serializeLrc(lyrics: List<LyricLine>): String =
    lyrics.joinToString("\n") { line -> "[${formatLrcTime(line.startMs)}] ${line.text}" }

private fun parseEditedLrc(raw: String, fallbackEndMs: Long = 180_000L): List<LyricLine> {
    val parsed = mutableListOf<Pair<Long, String>>()
    var lastMs = 0L
    raw.lineSequence().forEach { rawLine ->
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return@forEach
        val match = LRC_LINE_REGEX.matchEntire(trimmed)
        if (match != null) {
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val fracRaw = match.groupValues[3]
            val fracMs = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
            }
            val ms = min * 60_000L + sec * 1000L + fracMs
            lastMs = ms
            parsed += ms to match.groupValues[4].trim()
        } else {
            lastMs += 3_000L
            parsed += lastMs to trimmed
        }
    }
    return parsed.mapIndexed { idx, (startMs, text) ->
        val endMs = parsed.getOrNull(idx + 1)?.first ?: maxOf(startMs + 3_000L, fallbackEndMs)
        LyricLine(startMs = startMs, endMs = endMs.coerceAtLeast(startMs + 250L), text = text)
    }
}

@Composable
fun LyricsEditorDialog(
    lyrics: List<LyricLine>,
    onDismiss: () -> Unit,
    onSave: (List<LyricLine>) -> Unit,
) {
    var draft by remember(lyrics) { mutableStateOf(serializeLrc(lyrics)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit lyrics") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                placeholder = { Text("[00:12.50] Lyric line") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(parseEditedLrc(draft)) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

// ---------------------------------------------------------------------------
// Translation + layout controls
// ---------------------------------------------------------------------------

@Composable
fun LyricsControlChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (selected) accent.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.07f))
                .border(
                    1.dp,
                    if (selected) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.14f),
                    RoundedCornerShape(9.dp),
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun LyricsTranslationControl(
    currentLanguage: String,
    showTranslations: Boolean,
    accent: Color,
    onSelectLanguage: (String) -> Unit,
    onToggleShow: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Translation", color = Color.White.copy(alpha = 0.68f), fontSize = 11.5.sp)
            LyricsControlChip(
                label = if (showTranslations) "Show" else "Hidden",
                selected = showTranslations,
                accent = accent,
                onClick = { onToggleShow(!showTranslations) },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LyricsControlChip(
                label = "Off",
                selected = currentLanguage.isBlank(),
                accent = accent,
                onClick = { onSelectLanguage("") },
            )
            LyricsTranslation.LANGUAGES.forEach { lang ->
                LyricsControlChip(
                    label = lang.label,
                    selected = currentLanguage == lang.code,
                    accent = accent,
                    onClick = { onSelectLanguage(lang.code) },
                )
            }
        }
    }
}

@Composable
fun LyricsLayoutControls(
    textPosition: String,
    clickToSeek: Boolean,
    progressiveBlur: Boolean,
    showTranslations: Boolean,
    showBackgroundLines: Boolean,
    accent: Color,
    onSelectTextPosition: (String) -> Unit,
    onToggleClickToSeek: (Boolean) -> Unit,
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleShowTranslations: (Boolean) -> Unit,
    onToggleBackgroundLines: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Position", color = Color.White.copy(alpha = 0.68f), fontSize = 11.5.sp)
            listOf(
                LYRICS_TEXT_POSITION_TOP to "Top",
                LYRICS_TEXT_POSITION_CENTER to "Center",
                LYRICS_TEXT_POSITION_BOTTOM to "Bottom",
            ).forEach { (value, label) ->
                LyricsControlChip(
                    label = label,
                    selected = textPosition.equals(value, ignoreCase = true),
                    accent = accent,
                    onClick = { onSelectTextPosition(value) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LyricsControlChip(
                label = "Tap to seek",
                selected = clickToSeek,
                accent = accent,
                onClick = { onToggleClickToSeek(!clickToSeek) },
            )
            LyricsControlChip(
                label = "Edge blur",
                selected = progressiveBlur,
                accent = accent,
                onClick = { onToggleProgressiveBlur(!progressiveBlur) },
            )
            LyricsControlChip(
                label = "Translations",
                selected = showTranslations,
                accent = accent,
                onClick = { onToggleShowTranslations(!showTranslations) },
            )
            LyricsControlChip(
                label = "Bg vocals",
                selected = showBackgroundLines,
                accent = accent,
                onClick = { onToggleBackgroundLines(!showBackgroundLines) },
            )
        }
    }
}
