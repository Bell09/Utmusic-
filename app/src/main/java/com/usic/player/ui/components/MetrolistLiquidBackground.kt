/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Liquid background renderer ported verbatim from Metrolist's Android CPU
 * fallback path (PlatformLiquidBackgroundCanvas.android.kt): stack-blurred
 * artwork composited as three slowly rotating layers with fixed scrims.
 * Adapted only for Utmusic's package and Coil 2 artwork loading.
 */

package com.usic.player.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

private const val DARK_SCRIM_COLOR_1 = 0x78000000.toInt()
private const val DARK_SCRIM_COLOR_2 = 0x0DFFFFFF
private const val LIGHT_SCRIM_COLOR_1 = 0x3DFFFFFF
private const val LIGHT_SCRIM_COLOR_2 = 0x1AFFFFFF

internal class FastStackBlurBuffers(
    width: Int,
    height: Int,
    radius: Int,
) {
    val wh = width * height
    val r = IntArray(wh)
    val g = IntArray(wh)
    val b = IntArray(wh)
    val div = radius + radius + 1
    val divsum = ((div + 1) shr 1) * ((div + 1) shr 1)
    val temp = IntArray(256 * divsum) { it / divsum }
    val stack = IntArray(div * 3)
}

internal fun fastStackBlurInPlace(
    bitmap: Bitmap,
    radius: Int,
    pix: IntArray,
    buffers: FastStackBlurBuffers,
) {
    if (radius < 1) return
    val w = bitmap.width
    val h = bitmap.height
    bitmap.getPixels(pix, 0, w, 0, 0, w, h)

    val wm = w - 1
    val hm = h - 1
    val div = radius + radius + 1

    val r = buffers.r
    val g = buffers.g
    val b = buffers.b
    val temp = buffers.temp
    val stack = buffers.stack

    var yi = 0

    for (y in 0 until h) {
        val rowStart = y * w
        var rinsum = 0
        var ginsum = 0
        var binsum = 0
        var routsum = 0
        var goutsum = 0
        var boutsum = 0
        var rsum = 0
        var gsum = 0
        var bsum = 0

        for (i in -radius..radius) {
            val p = pix[rowStart + minOf(wm, maxOf(i, 0))]
            val si = (i + radius) * 3
            val pr = (p shr 16) and 0xff
            val pg = (p shr 8) and 0xff
            val pb = p and 0xff
            stack[si] = pr
            stack[si + 1] = pg
            stack[si + 2] = pb
            val rbs = radius + 1 - if (i < 0) -i else i
            rsum += pr * rbs
            gsum += pg * rbs
            bsum += pb * rbs
            if (i > 0) {
                rinsum += pr
                ginsum += pg
                binsum += pb
            } else {
                routsum += pr
                goutsum += pg
                boutsum += pb
            }
        }
        var stackpointer = radius

        for (x in 0 until w) {
            r[yi] = temp[rsum]
            g[yi] = temp[gsum]
            b[yi] = temp[bsum]

            rsum -= routsum
            gsum -= goutsum
            bsum -= boutsum

            var stackstart = stackpointer - radius + div
            if (stackstart >= div) stackstart -= div
            val so = stackstart * 3

            routsum -= stack[so]
            goutsum -= stack[so + 1]
            boutsum -= stack[so + 2]

            val p = pix[rowStart + minOf(x + radius + 1, wm)]
            val pr = (p shr 16) and 0xff
            val pg = (p shr 8) and 0xff
            val pb = p and 0xff
            stack[so] = pr
            stack[so + 1] = pg
            stack[so + 2] = pb

            rinsum += pr
            ginsum += pg
            binsum += pb

            rsum += rinsum
            gsum += ginsum
            bsum += binsum

            stackpointer = if (stackpointer + 1 == div) 0 else stackpointer + 1
            val sp = stackpointer * 3

            routsum += stack[sp]
            goutsum += stack[sp + 1]
            boutsum += stack[sp + 2]

            rinsum -= stack[sp]
            ginsum -= stack[sp + 1]
            binsum -= stack[sp + 2]

            yi++
        }
    }

    for (x in 0 until w) {
        var rinsum = 0
        var ginsum = 0
        var binsum = 0
        var routsum = 0
        var goutsum = 0
        var boutsum = 0
        var rsum = 0
        var gsum = 0
        var bsum = 0

        for (i in -radius..radius) {
            val idx = x + maxOf(0, i) * w
            val si = (i + radius) * 3
            val pr = r[idx]
            val pg = g[idx]
            val pb = b[idx]
            stack[si] = pr
            stack[si + 1] = pg
            stack[si + 2] = pb
            val rbs = radius + 1 - if (i < 0) -i else i
            rsum += pr * rbs
            gsum += pg * rbs
            bsum += pb * rbs
            if (i > 0) {
                rinsum += pr
                ginsum += pg
                binsum += pb
            } else {
                routsum += pr
                goutsum += pg
                boutsum += pb
            }
        }

        yi = x
        var stackpointer = radius
        for (y in 0 until h) {
            pix[yi] = (0xFF shl 24) or (temp[rsum] shl 16) or (temp[gsum] shl 8) or temp[bsum]

            rsum -= routsum
            gsum -= goutsum
            bsum -= boutsum

            var stackstart = stackpointer - radius + div
            if (stackstart >= div) stackstart -= div
            val so = stackstart * 3

            routsum -= stack[so]
            goutsum -= stack[so + 1]
            boutsum -= stack[so + 2]

            val p = x + minOf(y + radius + 1, hm) * w
            val pr = r[p]
            val pg = g[p]
            val pb = b[p]
            stack[so] = pr
            stack[so + 1] = pg
            stack[so + 2] = pb

            rinsum += pr
            ginsum += pg
            binsum += pb

            rsum += rinsum
            gsum += ginsum
            bsum += binsum

            stackpointer = if (stackpointer + 1 == div) 0 else stackpointer + 1
            val sp = stackpointer * 3

            routsum += stack[sp]
            goutsum += stack[sp + 1]
            boutsum += stack[sp + 2]

            rinsum -= stack[sp]
            ginsum -= stack[sp + 1]
            binsum -= stack[sp + 2]

            yi += w
        }
    }

    bitmap.setPixels(pix, 0, w, 0, 0, w, h)
}

private class AndroidLiquidBlurCache(
    val width: Int,
    val height: Int,
    val blurRadius: Int,
) {
    private val bitmapA: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val bitmapB: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val imageA: ImageBitmap = bitmapA.asImageBitmap()
    private val imageB: ImageBitmap = bitmapB.asImageBitmap()
    private var useA = true

    private val canvasA: AndroidCanvas = AndroidCanvas(bitmapA)
    private val canvasB: AndroidCanvas = AndroidCanvas(bitmapB)

    private val pixels = IntArray(width * height)
    private val blurBuffers = FastStackBlurBuffers(width, height, blurRadius)

    private val workMatrix = Matrix()

    private val layerPaint =
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG or AndroidPaint.DITHER_FLAG)
    private val scrimPaint =
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG or AndroidPaint.DITHER_FLAG).apply {
            style = AndroidPaint.Style.FILL
        }
    private val colorMatrix = ColorMatrix()
    private var cachedSaturation: Float = -1f

    private val w = width.toFloat()
    private val h = height.toFloat()
    private val maxDim = (max(w, h) * 1.3f).roundToInt().toFloat()
    private val pivot = maxDim / 2f
    private val offsetX = -(maxDim - w) / 2f
    private val offsetY = -(maxDim - h) / 2f

    private var lastResult: ImageBitmap? = null
    private var lastActive: Bitmap? = null
    private var lastPrevious: Bitmap? = null
    private var lastAlpha: Float = -1f
    private var lastRotation: Long = Long.MIN_VALUE

    private var lastIsDark: Boolean = true

    fun render(
        activeBitmap: Bitmap?,
        previousBitmap: Bitmap?,
        crossfadeAlpha: Float,
        rotationTimeMs: Long,
        saturation: Float,
        isDark: Boolean = true,
    ): ImageBitmap {
        val cached = lastResult
        if (cached != null &&
            activeBitmap === lastActive &&
            previousBitmap === lastPrevious &&
            crossfadeAlpha == lastAlpha &&
            rotationTimeMs == lastRotation &&
            saturation == cachedSaturation &&
            isDark == lastIsDark
        ) {
            return cached
        }
        lastActive = activeBitmap
        lastPrevious = previousBitmap
        lastAlpha = crossfadeAlpha
        lastRotation = rotationTimeMs
        lastIsDark = isDark

        useA = !useA
        val targetBmp = if (useA) bitmapA else bitmapB
        val targetCanvas = if (useA) canvasA else canvasB

        targetBmp.eraseColor(if (isDark) 0xFF0A0B10.toInt() else 0xFFF7F7FA.toInt())

        if (cachedSaturation != saturation) {
            cachedSaturation = saturation
            colorMatrix.setSaturation(saturation)
            layerPaint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        }

        val curRotM = -360f * (rotationTimeMs % 130_000L) / 130_000f
        val curRotN = 360f * (rotationTimeMs % 90_000L) / 90_000f
        val curRotO = 360f * (rotationTimeMs % 70_000L) / 70_000f

        if (previousBitmap != null && crossfadeAlpha < 1f) {
            drawLayers(targetCanvas, previousBitmap, 1f - crossfadeAlpha, curRotM, curRotN, curRotO)
        }
        drawLayers(targetCanvas, activeBitmap, crossfadeAlpha, curRotM, curRotN, curRotO)

        scrimPaint.color = if (isDark) DARK_SCRIM_COLOR_1 else LIGHT_SCRIM_COLOR_1
        targetCanvas.drawPaint(scrimPaint)
        scrimPaint.color = if (isDark) DARK_SCRIM_COLOR_2 else LIGHT_SCRIM_COLOR_2
        targetCanvas.drawPaint(scrimPaint)

        fastStackBlurInPlace(targetBmp, blurRadius, pixels, blurBuffers)

        val result = if (useA) imageA else imageB
        lastResult = result
        return result
    }

    private fun drawLayers(
        targetCanvas: AndroidCanvas,
        srcBitmap: Bitmap?,
        alpha: Float,
        curRotM: Float,
        curRotN: Float,
        curRotO: Float,
    ) {
        if (alpha <= 0f || srcBitmap == null || srcBitmap.isRecycled) return
        val srcH = srcBitmap.height.toFloat()
        if (srcBitmap.width <= 0 || srcH <= 0f) return

        layerPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)

        val scale = maxDim / srcH

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(curRotM, pivot, pivot)
        workMatrix.postTranslate(offsetX, offsetY)
        targetCanvas.drawBitmap(srcBitmap, workMatrix, layerPaint)

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(curRotN, pivot, pivot)
        workMatrix.postTranslate(offsetX - 0.95f * w, offsetY - 0.7f * h)
        targetCanvas.drawBitmap(srcBitmap, workMatrix, layerPaint)

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(curRotO, pivot, pivot)
        workMatrix.postTranslate(offsetX - 0.5f * w, offsetY + 0.7f * h)
        workMatrix.postRotate(curRotO, w / 2f, h / 2f)
        targetCanvas.drawBitmap(srcBitmap, workMatrix, layerPaint)
    }
}

@Composable
fun MetrolistLiquidBackground(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isDark: Boolean = true,
) {
    val context = LocalContext.current
    var activeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previousBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val crossfade = remember { Animatable(1f) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            val current = activeBitmap
            if (current != null) {
                previousBitmap = current
                activeBitmap = null
                crossfade.snapTo(0f)
                crossfade.animateTo(1f, tween(METRO_LIQUID_CROSSFADE_MS))
                previousBitmap = null
            } else {
                crossfade.snapTo(1f)
            }
            return@LaunchedEffect
        }
        val loaded = loadMetroLiquidArtwork(context, artworkUrl) ?: return@LaunchedEffect
        val current = activeBitmap
        if (current != null && current !== loaded) {
            previousBitmap = current
            activeBitmap = loaded
            crossfade.snapTo(0f)
            crossfade.animateTo(1f, tween(METRO_LIQUID_CROSSFADE_MS))
            previousBitmap = null
        } else if (current == null) {
            activeBitmap = loaded
            crossfade.snapTo(1f)
        }
    }

    // Rotation clock; the 130s/90s/70s periods are applied inside the cache, exactly like Metrolist.
    // Metrolist advances this clock at >= 50ms intervals, so the stack blur re-renders at ~20fps.
    var rotationTimeMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        val baseMs = rotationTimeMs
        var startNanos = 0L
        var lastPushedMs = -METRO_LIQUID_FRAME_INTERVAL_MS
        while (true) {
            withFrameNanos { nanos ->
                if (startNanos == 0L) startNanos = nanos
                val elapsedMs = (nanos - startNanos) / 1_000_000L
                if (elapsedMs - lastPushedMs >= METRO_LIQUID_FRAME_INTERVAL_MS) {
                    rotationTimeMs = baseMs + elapsedMs
                    lastPushedMs = elapsedMs
                }
            }
        }
    }

    val cacheHolder = remember { MetroLiquidCacheHolder() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas
        val active = activeBitmap ?: return@Canvas

        // The cache renders into a viewport-aspect bitmap capped at 128px, matching Metrolist.
        val maxTargetDim = 128f
        val aspect = width / height
        val scaledW: Int
        val scaledH: Int
        if (aspect >= 1f) {
            scaledW = maxTargetDim.roundToInt()
            scaledH = (maxTargetDim / aspect).roundToInt().coerceAtLeast(1)
        } else {
            scaledW = (maxTargetDim * aspect).roundToInt().coerceAtLeast(1)
            scaledH = maxTargetDim.roundToInt()
        }

        var cache = cacheHolder.cache
        if (cache == null || cache.width != scaledW || cache.height != scaledH) {
            cache = AndroidLiquidBlurCache(scaledW, scaledH, METRO_LIQUID_BLUR_RADIUS)
            cacheHolder.cache = cache
        }

        val rendered =
            cache.render(
                activeBitmap = active,
                previousBitmap = previousBitmap,
                crossfadeAlpha = crossfade.value,
                rotationTimeMs = rotationTimeMs,
                saturation = if (isDark) 2.3f else 1.55f,
                isDark = isDark,
            )

        // Overscan the composited cache by 1.3x and center it, as in Metrolist's CPU renderer.
        val bw = (width * 1.3f).roundToInt()
        val bh = (height * 1.3f).roundToInt()
        val tx = -(bw - width.roundToInt()) / 2
        val ty = -(bh - height.roundToInt()) / 2
        drawImage(
            image = rendered,
            dstOffset = IntOffset(tx, ty),
            dstSize = IntSize(bw, bh),
            filterQuality = FilterQuality.Low,
        )

        // Soft airy wash in light mode keeps artwork color breathing through with high text readability.
        if (!isDark) {
            drawRect(Color.White.copy(alpha = 0.68f))
        }
    }
}

private class MetroLiquidCacheHolder {
    var cache: AndroidLiquidBlurCache? = null
}

private const val METRO_LIQUID_BLUR_RADIUS = 20
private const val METRO_LIQUID_CROSSFADE_MS = 1000
private const val METRO_LIQUID_FRAME_INTERVAL_MS = 50L

private suspend fun loadMetroLiquidArtwork(
    context: Context,
    url: String,
): Bitmap? =
    withContext(Dispatchers.IO) {
        runCatching {
            val request =
                ImageRequest
                    .Builder(context)
                    .data(url)
                    .size(256, 256)
                    .allowHardware(false)
                    .build()
            val result = context.imageLoader.execute(request)
            val drawable = (result as? SuccessResult)?.drawable ?: return@runCatching null
            (drawable as? BitmapDrawable)?.bitmap ?: drawable.toBitmap(256, 256)
        }.getOrNull()
    }
