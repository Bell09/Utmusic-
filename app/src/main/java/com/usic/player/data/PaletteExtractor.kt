package com.usic.player.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.usic.player.ui.theme.GradientPalette
import com.usic.player.ui.theme.Hsl
import com.usic.player.ui.theme.buildGradientPaletteFromSwatches
import com.usic.player.ui.theme.colorToHsl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object PaletteExtractor {
    private val cache = LinkedHashMap<String, GradientPalette>(32, 0.75f, true)
    private val blurredCache = LinkedHashMap<String, Bitmap>(16, 0.75f, true)

    suspend fun extractFromUrl(
        context: Context,
        url: String,
        isDark: Boolean,
        fallback: GradientPalette,
    ): GradientPalette = withContext(Dispatchers.IO) {
        val key = "$url::${if (isDark) 'd' else 'l'}"
        synchronized(cache) { cache[key]?.let { return@withContext it } }

        val result = runCatching {
            val loader = context.imageLoader
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(96, 96)
                .allowHardware(false)
                .build()
            val res = loader.execute(request)
            if (res !is SuccessResult) return@runCatching fallback
            val bmp = (res.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                ?: return@runCatching fallback
            cacheBlurredBitmapIfAbsent(url, bmp)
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

    suspend fun loadBlurredArtwork(
        context: Context,
        url: String,
    ): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(blurredCache) { blurredCache[url]?.let { return@withContext it } }

        runCatching {
            val loader = context.imageLoader
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(96, 96)
                .allowHardware(false)
                .build()
            val res = loader.execute(request)
            if (res !is SuccessResult) return@runCatching null
            val bmp = (res.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                ?: return@runCatching null
            cacheBlurredBitmapIfAbsent(url, bmp)
        }.getOrNull()
    }

    private fun cacheBlurredBitmapIfAbsent(url: String, source: Bitmap): Bitmap {
        synchronized(blurredCache) {
            blurredCache[url]?.let { return it }
        }
        val blurred = createLiquidBlurBitmap(source)
        synchronized(blurredCache) {
            if (blurredCache.size >= 20) {
                val eldest = blurredCache.keys.firstOrNull()
                if (eldest != null) blurredCache.remove(eldest)
            }
            blurredCache[url] = blurred
        }
        return blurred
    }

    private fun createLiquidBlurBitmap(source: Bitmap): Bitmap {
        val targetSize = 96
        val work = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val safeSrc = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: work
        } else {
            source
        }
        if (safeSrc !== work) {
            val cm = ColorMatrix().apply { setSaturation(1.26f) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(cm)
            }
            Canvas(work).drawBitmap(
                safeSrc,
                null,
                Rect(0, 0, targetSize, targetSize),
                paint,
            )
            if (safeSrc !== source) {
                safeSrc.recycle()
            }
        }
        prefixBoxBlur(work, radius = 10, passes = 3)
        return work
    }

    private fun prefixBoxBlur(bitmap: Bitmap, radius: Int, passes: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 1 || h <= 1 || radius <= 0) return

        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val maxDim = max(w, h)
        val prefR = IntArray(maxDim + 1)
        val prefG = IntArray(maxDim + 1)
        val prefB = IntArray(maxDim + 1)

        repeat(passes) {
            // Horizontal pass: pixels -> temp
            for (y in 0 until h) {
                val rowOff = y * w
                prefR[0] = 0
                prefG[0] = 0
                prefB[0] = 0
                for (x in 0 until w) {
                    val p = pixels[rowOff + x]
                    prefR[x + 1] = prefR[x] + ((p shr 16) and 0xFF)
                    prefG[x + 1] = prefG[x] + ((p shr 8) and 0xFF)
                    prefB[x + 1] = prefB[x] + (p and 0xFF)
                }
                for (x in 0 until w) {
                    val lo = max(0, x - radius)
                    val hi = min(w - 1, x + radius)
                    val count = hi - lo + 1
                    val r = (prefR[hi + 1] - prefR[lo]) / count
                    val g = (prefG[hi + 1] - prefG[lo]) / count
                    val b = (prefB[hi + 1] - prefB[lo]) / count
                    temp[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }

            // Vertical pass: temp -> pixels
            for (x in 0 until w) {
                prefR[0] = 0
                prefG[0] = 0
                prefB[0] = 0
                for (y in 0 until h) {
                    val p = temp[y * w + x]
                    prefR[y + 1] = prefR[y] + ((p shr 16) and 0xFF)
                    prefG[y + 1] = prefG[y] + ((p shr 8) and 0xFF)
                    prefB[y + 1] = prefB[y] + (p and 0xFF)
                }
                for (y in 0 until h) {
                    val lo = max(0, y - radius)
                    val hi = min(h - 1, y + radius)
                    val count = hi - lo + 1
                    val r = (prefR[hi + 1] - prefR[lo]) / count
                    val g = (prefG[hi + 1] - prefG[lo]) / count
                    val b = (prefB[hi + 1] - prefB[lo]) / count
                    pixels[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }

        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun extractFromBitmap(
        bitmap: Bitmap,
        isDark: Boolean,
        fallback: GradientPalette,
    ): GradientPalette {
        val palette = Palette.from(bitmap)
            .resizeBitmapArea(64 * 64)
            .maximumColorCount(24)
            .generate()
        val allSwatches = palette.swatches
        if (allSwatches.isEmpty()) return fallback

        val maxPop = allSwatches.maxOf { it.population }.coerceAtLeast(1).toFloat()

        data class ScoredSwatch(
            val hsl: Hsl,
            val score: Float,
            val popRatio: Float,
        )

        val scored = allSwatches.map { sw ->
            val hsl = colorToHsl(Color(sw.rgb))
            val popRatio = sw.population.toFloat() / maxPop
            // Ignore extreme near-black / near-white washes when scoring primary expressive hue
            val lightnessScore = 1f - abs(hsl.l - 0.50f).coerceIn(0f, 0.50f) * 1.4f
            val chromaScore = (hsl.s * 1.15f).coerceIn(0f, 1.0f)
            val totalScore = popRatio * 0.52f + chromaScore * 0.34f + lightnessScore * 0.14f
            ScoredSwatch(hsl = hsl, score = totalScore, popRatio = popRatio)
        }.sortedByDescending { it.score }

        fun hueDist(a: Float, b: Float): Float {
            val d = abs(a - b) % 360f
            return min(d, 360f - d)
        }
        fun shift(hsl: Hsl, delta: Float): Hsl =
            Hsl((hsl.h + delta + 360f) % 360f, (hsl.s * 0.90f).coerceIn(0.28f, 0.78f), hsl.l)

        val primaryCandidate = scored.firstOrNull { it.hsl.s >= 0.18f && it.hsl.l in 0.16f..0.82f }
            ?: scored.firstOrNull { it.hsl.s >= 0.12f }
            ?: scored.first()
        val primary = primaryCandidate.hsl

        val secondary = scored.firstOrNull {
            it.hsl.s >= 0.16f && it.hsl.l in 0.14f..0.84f && hueDist(it.hsl.h, primary.h) >= 28f
        }?.hsl ?: shift(primary, 38f)

        val tertiary = scored.firstOrNull {
            it.hsl.s >= 0.14f &&
                it.hsl.l in 0.14f..0.86f &&
                hueDist(it.hsl.h, primary.h) >= 28f &&
                hueDist(it.hsl.h, secondary.h) >= 28f
        }?.hsl ?: shift(primary, -46f)

        val highlight = scored.firstOrNull {
            it.hsl.s >= 0.24f && it.hsl.l in 0.32f..0.78f && hueDist(it.hsl.h, primary.h) <= 110f
        }?.hsl ?: shift(secondary, 20f)

        return buildGradientPaletteFromSwatches(primary, secondary, tertiary, highlight, isDark)
    }
}
