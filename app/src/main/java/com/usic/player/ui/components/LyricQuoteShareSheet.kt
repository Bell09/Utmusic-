package com.usic.player.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.usic.player.model.LyricLine
import com.usic.player.model.Track
import com.usic.player.ui.theme.LocalAlloFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private enum class QuoteCardStyle(val label: String) {
    AMBIENT("Glow"),
    DARK("Midnight"),
    LIGHT("Paper"),
    ACCENT("Bold"),
}

@Composable
fun LyricQuoteShareDialog(
    track: Track,
    lyrics: List<LyricLine>,
    initialIndex: Int,
    accent: Color,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeInitial = initialIndex.coerceIn(0, (lyrics.lastIndex).coerceAtLeast(0))
    var selectedIndices by remember(track.id, safeInitial) {
        val initial = buildSet {
            if (safeInitial in lyrics.indices) add(safeInitial)
            if (safeInitial + 1 in lyrics.indices && lyrics[safeInitial].text.length < 44) {
                add(safeInitial + 1)
            }
        }
        mutableStateOf(initial)
    }
    var style by remember { mutableStateOf(QuoteCardStyle.AMBIENT) }
    var sharing by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val selectedLines = remember(selectedIndices, lyrics) {
        selectedIndices.sorted().mapNotNull { idx -> lyrics.getOrNull(idx)?.text?.trim()?.takeIf { it.isNotEmpty() } }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = Color(0xFF0E1017),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                .testTag("lyric_quote_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Share Lyric Card",
                        color = Color.White,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("lyric_quote_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color.White.copy(alpha = 0.78f),
                        )
                    }
                }

                // Live Preview Card (4:5 aspect ratio scaled nicely inside dialog)
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    LyricQuoteCardPreview(
                        track = track,
                        lines = selectedLines.ifEmpty { listOf("Select up to 4 lyric lines below") },
                        style = style,
                        accent = accent,
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .aspectRatio(4f / 5f),
                    )
                }

                // Card style selector
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(QuoteCardStyle.entries, key = { it.name }) { opt ->
                        val active = opt == style
                        val bg by animateColorAsState(
                            targetValue = if (active) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f),
                            animationSpec = tween(180),
                            label = "quote_style_bg",
                        )
                        val border by animateColorAsState(
                            targetValue = if (active) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.14f),
                            animationSpec = tween(180),
                            label = "quote_style_border",
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(bg)
                                .border(1.dp, border, CircleShape)
                                .clickable { style = opt }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                .testTag("lyric_quote_style_${opt.name.lowercase()}"),
                        ) {
                            Text(
                                text = opt.label,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }

                // Selectable lyric lines (1..4 lines)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Tap lines to include (${selectedLines.size}/4)",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 132.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.04f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
                        contentPadding = PaddingValues(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(lyrics, key = { i, l -> "qline_${i}_${l.startMs}" }) { idx, line ->
                            val txt = line.text.trim()
                            if (txt.isEmpty()) return@itemsIndexed
                            val isSelected = idx in selectedIndices
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (isSelected) accent.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable {
                                        selectedIndices = if (isSelected) {
                                            if (selectedIndices.size > 1) selectedIndices - idx else selectedIndices
                                        } else if (selectedIndices.size < 4) {
                                            selectedIndices + idx
                                        } else {
                                            (selectedIndices - selectedIndices.first()) + idx
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = txt,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.64f),
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Actions: Copy text & Share image
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable(enabled = selectedLines.isNotEmpty()) {
                                val textToCopy = buildString {
                                    append(selectedLines.joinToString("\n"))
                                    append("\n— ${track.title} · ${track.artist}")
                                }
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Lyric Quote", textToCopy))
                                copiedFeedback = true
                            }
                            .testTag("lyric_quote_copy"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (copiedFeedback) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = if (copiedFeedback) accent else Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (copiedFeedback) "Copied" else "Copy text",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable(enabled = selectedLines.isNotEmpty() && !sharing) {
                                sharing = true
                                val chosenStyle = style
                                val linesSnapshot = selectedLines.toList()
                                scope.launch {
                                    val shareIntent = runCatching {
                                        val bmp = renderLyricQuoteBitmap(
                                            context = context,
                                            track = track,
                                            lines = linesSnapshot,
                                            style = chosenStyle,
                                            accent = accent,
                                        )
                                        val dir = File(context.cacheDir, "shared_quotes").apply { mkdirs() }
                                        val outFile = File(dir, "lyric_quote.png")
                                        withContext(Dispatchers.IO) {
                                            FileOutputStream(outFile).use { fos ->
                                                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                                            }
                                            bmp.recycle()
                                        }
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            outFile,
                                        )
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "\"${linesSnapshot.joinToString(" / ")}\" — ${track.title} · ${track.artist}",
                                            )
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                    }.getOrNull()
                                    sharing = false
                                    if (shareIntent != null) {
                                        context.startActivity(Intent.createChooser(shareIntent, "Share lyric card"))
                                        onDismiss()
                                    }
                                }
                            }
                            .testTag("lyric_quote_share_image"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (sharing) {
                            ExpressiveLoadingIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                containerColor = Color.Transparent,
                                contained = false,
                                contentDescription = "Sharing lyric card",
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "Share card",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricQuoteCardPreview(
    track: Track,
    lines: List<String>,
    style: QuoteCardStyle,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val (bgBrush, textColor, mutedColor) = remember(style, accent) {
        when (style) {
            QuoteCardStyle.AMBIENT -> Triple(
                Brush.linearGradient(
                    listOf(
                        lerp(Color(0xFF141828), accent, 0.42f),
                        Color(0xFF0B0D14),
                        lerp(Color(0xFF18142C), accent, 0.28f),
                    ),
                ),
                Color.White,
                Color.White.copy(alpha = 0.72f),
            )
            QuoteCardStyle.DARK -> Triple(
                Brush.verticalGradient(listOf(Color(0xFF181A22), Color(0xFF0B0C10))),
                Color.White,
                Color.White.copy(alpha = 0.62f),
            )
            QuoteCardStyle.LIGHT -> Triple(
                Brush.verticalGradient(listOf(Color(0xFFFAF7F2), Color(0xFFECE6DC))),
                Color(0xFF17181C),
                Color(0xFF565863),
            )
            QuoteCardStyle.ACCENT -> Triple(
                Brush.linearGradient(listOf(accent, lerp(accent, Color(0xFF120C22), 0.56f))),
                Color.White,
                Color.White.copy(alpha = 0.80f),
            )
        }
    }

    Box(
        modifier = modifier
            .shadow(16.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(bgBrush)
            .border(
                width = 1.dp,
                color = if (style == QuoteCardStyle.LIGHT) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(22.dp),
            )
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top artwork + song info
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TrackArtwork(
                    track = track,
                    isPlaying = false,
                    showEqBadge = false,
                    iconSize = 18.dp,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(9.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = textColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        color = mutedColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Lyric quote body
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FormatQuote,
                    contentDescription = null,
                    tint = if (style == QuoteCardStyle.LIGHT) accent else textColor.copy(alpha = 0.48f),
                    modifier = Modifier.size(28.dp),
                )
                lines.forEach { ln ->
                    Text(
                        text = ln,
                        color = textColor,
                        fontFamily = LocalAlloFontFamily.current,
                        fontSize = when (lines.size) {
                            1 -> 19.sp
                            2 -> 17.sp
                            else -> 14.5.sp
                        },
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = when (lines.size) {
                            1 -> 24.sp
                            2 -> 21.sp
                            else -> 18.5.sp
                        },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Brand footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "UTMUSIC",
                    color = mutedColor.copy(alpha = 0.72f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.8.sp,
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (style == QuoteCardStyle.ACCENT) Color.White.copy(alpha = 0.85f) else accent),
                )
            }
        }
    }
}

private suspend fun renderLyricQuoteBitmap(
    context: Context,
    track: Track,
    lines: List<String>,
    style: QuoteCardStyle,
    accent: Color,
): Bitmap = withContext(Dispatchers.IO) {
    val width = 1080
    val height = 1350
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val (topCol, midCol, botCol, textCol, mutedCol) = when (style) {
        QuoteCardStyle.AMBIENT -> QuotePalette(
            lerp(Color(0xFF141828), accent, 0.42f).toArgb(),
            Color(0xFF0B0D14).toArgb(),
            lerp(Color(0xFF18142C), accent, 0.28f).toArgb(),
            android.graphics.Color.WHITE,
            android.graphics.Color.argb(184, 255, 255, 255),
        )
        QuoteCardStyle.DARK -> QuotePalette(
            Color(0xFF1A1C26).toArgb(),
            Color(0xFF11131A).toArgb(),
            Color(0xFF090A0E).toArgb(),
            android.graphics.Color.WHITE,
            android.graphics.Color.argb(162, 255, 255, 255),
        )
        QuoteCardStyle.LIGHT -> QuotePalette(
            Color(0xFFFAF7F2).toArgb(),
            Color(0xFFF3EFE8).toArgb(),
            Color(0xFFE9E2D7).toArgb(),
            Color(0xFF17181C).toArgb(),
            Color(0xFF565863).toArgb(),
        )
        QuoteCardStyle.ACCENT -> QuotePalette(
            accent.toArgb(),
            lerp(accent, Color(0xFF181229), 0.30f).toArgb(),
            lerp(accent, Color(0xFF0E0B1A), 0.58f).toArgb(),
            android.graphics.Color.WHITE,
            android.graphics.Color.argb(205, 255, 255, 255),
        )
    }

    // Background gradient
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(topCol, midCol, botCol),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val padX = 96f
    val topY = 104f
    val artSize = 148f

    // Load artwork via Coil if URL exists
    val artBmp: Bitmap? = track.artworkUrl?.takeIf { it.isNotBlank() }?.let { url ->
        runCatching {
            val loader = ImageLoader(context)
            val req = ImageRequest.Builder(context)
                .data(url)
                .size(256)
                .allowHardware(false)
                .build()
            (loader.execute(req) as? SuccessResult)?.drawable?.toBitmap()
        }.getOrNull()
    }

    val artRect = RectF(padX, topY, padX + artSize, topY + artSize)
    val artClip = Path().apply { addRoundRect(artRect, 28f, 28f, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(artClip)
    if (artBmp != null) {
        canvas.drawBitmap(artBmp, null, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    } else {
        canvas.drawRect(artRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent.toArgb() })
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 68f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val initial = track.title.firstOrNull()?.uppercaseChar()?.toString() ?: "♪"
        canvas.drawText(initial, artRect.centerX(), artRect.centerY() + 24f, monoPaint)
    }
    canvas.restore()

    // Title + artist next to artwork
    val textLeft = padX + artSize + 36f
    val metaWidth = (width - textLeft - padX).toInt().coerceAtLeast(100)
    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textCol
        textSize = 44f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = mutedCol
        textSize = 34f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    val titleLayout = StaticLayout.Builder.obtain(track.title, 0, track.title.length, titlePaint, metaWidth)
        .setMaxLines(2)
        .setEllipsize(android.text.TextUtils.TruncateAt.END)
        .build()
    canvas.save()
    canvas.translate(textLeft, topY + 24f)
    titleLayout.draw(canvas)
    canvas.restore()

    val artistLayout = StaticLayout.Builder.obtain(track.artist, 0, track.artist.length, artistPaint, metaWidth)
        .setMaxLines(1)
        .setEllipsize(android.text.TextUtils.TruncateAt.END)
        .build()
    canvas.save()
    canvas.translate(textLeft, topY + 34f + titleLayout.height)
    artistLayout.draw(canvas)
    canvas.restore()

    // Quote glyph
    val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (style == QuoteCardStyle.LIGHT) accent.toArgb() else android.graphics.Color.argb(120, 255, 255, 255)
        textSize = 190f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }
    val quoteText = lines.joinToString("\n\n")
    val lyricSize = when (lines.size) {
        1 -> 74f
        2 -> 64f
        3 -> 54f
        else -> 48f
    }
    val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textCol
        textSize = lyricSize
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val lyricLayout = StaticLayout.Builder.obtain(
        quoteText, 0, quoteText.length, lyricPaint, (width - padX * 2).toInt(),
    )
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.18f)
        .build()

    val blockCenterY = height * 0.54f
    val lyricTop = (blockCenterY - lyricLayout.height / 2f).coerceIn(360f, height - 220f - lyricLayout.height)
    canvas.drawText("“", padX - 10f, lyricTop - 10f, quotePaint)
    canvas.save()
    canvas.translate(padX, lyricTop)
    lyricLayout.draw(canvas)
    canvas.restore()

    // Footer brand
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = mutedCol
        textSize = 28f
        letterSpacing = 0.22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText("UTMUSIC", padX, height - 92f, footerPaint)
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (style == QuoteCardStyle.ACCENT) android.graphics.Color.WHITE else accent.toArgb()
    }
    canvas.drawCircle(width - padX - 14f, height - 102f, 14f, dotPaint)

    bitmap
}

private data class QuotePalette(
    val top: Int,
    val mid: Int,
    val bot: Int,
    val text: Int,
    val muted: Int,
)
