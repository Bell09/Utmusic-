package com.usic.player.data

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.usic.player.ui.theme.GradientPalette
import com.usic.player.ui.theme.Hsl
import com.usic.player.ui.theme.buildGradientPaletteFromSwatches
import com.usic.player.ui.theme.colorToHsl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

object PaletteExtractor {
    private val cache = LinkedHashMap<String, GradientPalette>(24, 0.75f, true)

    suspend fun extractFromUrl(
        context: Context,
        url: String,
        isDark: Boolean,
        fallback: GradientPalette,
    ): GradientPalette = withContext(Dispatchers.IO) {
        val key = "$url::${if (isDark) 'd' else 'l'}"
        synchronized(cache) { cache[key]?.let { return@withContext it } }

        val result = runCatching {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(96, 96)
                .allowHardware(false)
                .build()
            val res = loader.execute(request)
            if (res !is SuccessResult) return@runCatching fallback
            val bmp = (res.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                ?: return@runCatching fallback
            extractFromBitmap(bmp, isDark, fallback)
        }.getOrDefault(fallback)

        synchronized(cache) {
            if (cache.size >= 40) {
                val eldest = cache.keys.firstOrNull()
                if (eldest != null) cache.remove(eldest)
            }
            cache[key] = result
        }
        result
    }

    private fun extractFromBitmap(
        bitmap: Bitmap,
        isDark: Boolean,
        fallback: GradientPalette,
    ): GradientPalette {
        val palette = Palette.from(bitmap).resizeBitmapArea(64 * 64).maximumColorCount(16).generate()
        val ordered = if (isDark) {
            listOfNotNull(
                palette.vibrantSwatch,
                palette.dominantSwatch,
                palette.lightVibrantSwatch,
                palette.darkVibrantSwatch,
                palette.mutedSwatch,
                palette.darkMutedSwatch,
            ) + palette.swatches
        } else {
            listOfNotNull(
                palette.vibrantSwatch,
                palette.dominantSwatch,
                palette.lightVibrantSwatch,
                palette.mutedSwatch,
                palette.lightMutedSwatch,
                palette.darkVibrantSwatch,
            ) + palette.swatches
        }
        if (ordered.isEmpty()) return fallback

        val hsls = ordered.map { colorToHsl(Color(it.rgb)) }
        fun hueDist(a: Float, b: Float): Float {
            val d = abs(a - b) % 360f
            return min(d, 360f - d)
        }
        fun shift(hsl: Hsl, delta: Float): Hsl =
            Hsl((hsl.h + delta + 360f) % 360f, (hsl.s * 0.95f).coerceIn(0.3f, 0.78f), hsl.l)

        val primary = hsls.firstOrNull { it.s >= 0.14f } ?: hsls.first()
        val secondary = hsls.firstOrNull { it.s >= 0.12f && hueDist(it.h, primary.h) >= 26f } ?: shift(primary, 42f)
        val tertiary = hsls.firstOrNull {
            it.s >= 0.1f && hueDist(it.h, primary.h) >= 26f && hueDist(it.h, secondary.h) >= 26f
        } ?: shift(primary, -48f)
        val highlight = hsls.firstOrNull { it.s >= 0.22f && it.l in 0.35f..0.78f } ?: shift(secondary, 22f)

        return buildGradientPaletteFromSwatches(primary, secondary, tertiary, highlight, isDark)
    }
}
