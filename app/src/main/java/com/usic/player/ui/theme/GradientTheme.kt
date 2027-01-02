package com.usic.player.ui.theme

import androidx.compose.ui.graphics.Color
import com.usic.player.model.BackgroundMotion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class BackgroundMotionSpec(
    val id: BackgroundMotion,
    val label: String,
    val durationScale: Float,
    val orbAlphaBoost: Float,
    val orbitScale: Float,
    val liquidWarp: Float,
    val causticStrength: Float,
)

fun motionSpec(motion: BackgroundMotion): BackgroundMotionSpec = when (motion) {
    BackgroundMotion.AMBIENT -> BackgroundMotionSpec(
        id = motion,
        label = "Ambient",
        durationScale = 1.50f,
        orbAlphaBoost = 0.88f,
        orbitScale = 0.82f,
        liquidWarp = 0.78f,
        causticStrength = 0.30f,
    )
    BackgroundMotion.FLOWING -> BackgroundMotionSpec(
        id = motion,
        label = "Flowing",
        durationScale = 1.05f,
        orbAlphaBoost = 1.00f,
        orbitScale = 1.00f,
        liquidWarp = 1.08f,
        causticStrength = 0.45f,
    )
    BackgroundMotion.LIQUID -> BackgroundMotionSpec(
        id = motion,
        label = "Liquid",
        durationScale = 0.84f,
        orbAlphaBoost = 1.12f,
        orbitScale = 1.14f,
        liquidWarp = 1.38f,
        causticStrength = 0.65f,
    )
    BackgroundMotion.VIBRANT -> BackgroundMotionSpec(
        id = motion,
        label = "Vibrant",
        durationScale = 0.66f,
        orbAlphaBoost = 1.18f,
        orbitScale = 1.22f,
        liquidWarp = 1.50f,
        causticStrength = 0.74f,
    )
}

data class GradientPalette(
    val base: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val highlight: Color,
    val isDark: Boolean,
)

data class DynamicTextPalette(
    val text: Color,
    val textMuted: Color,
    val textHeading: Color,
    val accentSoft: Color,
    val textOnAccent: Color,
)

val DefaultDarkGradient = GradientPalette(
    base = Color(0xFF0B0D17),
    primary = Color(0xFF4A52D4),
    secondary = Color(0xFF8C2F8A),
    tertiary = Color(0xFF197294),
    highlight = Color(0xFF6B74FF),
    isDark = true,
)

val DefaultLightGradient = GradientPalette(
    base = Color(0xFFF4F5FC),
    primary = Color(0xFFAEB7F5),
    secondary = Color(0xFFE0B8EF),
    tertiary = Color(0xFFA9DDF0),
    highlight = Color(0xFFC9CEFF),
    isDark = false,
)

fun defaultGradientColors(isDark: Boolean): GradientPalette =
    if (isDark) DefaultDarkGradient else DefaultLightGradient

fun parseHexColor(hex: String, fallback: Color = Color(0xFFFA2D48)): Color {
    val clean = hex.trim().removePrefix("#")
    return try {
        when (clean.length) {
            6 -> Color(("FF$clean").toLong(16))
            8 -> Color(clean.toLong(16))
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

fun colorToHex(color: Color): String {
    val r = (color.red * 255f).toInt().coerceIn(0, 255)
    val g = (color.green * 255f).toInt().coerceIn(0, 255)
    val b = (color.blue * 255f).toInt().coerceIn(0, 255)
    return String.format("#%02x%02x%02x", r, g, b)
}

data class Hsl(val h: Float, val s: Float, val l: Float)

fun colorToHsl(c: Color): Hsl {
    val r = c.red
    val g = c.green
    val b = c.blue
    val maxV = max(r, max(g, b))
    val minV = min(r, min(g, b))
    val d = maxV - minV
    val l = (maxV + minV) / 2f
    if (d == 0f) return Hsl(0f, 0f, l)
    val s = if (l > 0.5f) d / (2f - maxV - minV) else d / (maxV + minV)
    val h = when (maxV) {
        r -> ((g - b) / d + if (g < b) 6f else 0f) / 6f
        g -> ((b - r) / d + 2f) / 6f
        else -> ((r - g) / d + 4f) / 6f
    }
    return Hsl(h * 360f, s, l)
}

fun hslToColor(h: Float, s: Float, l: Float, alpha: Float = 1f): Color {
    val hue = ((h % 360f) + 360f) % 360f
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r + m).coerceIn(0f, 1f),
        green = (g + m).coerceIn(0f, 1f),
        blue = (b + m).coerceIn(0f, 1f),
        alpha = alpha,
    )
}

fun lerpColor(a: Color, b: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = a.alpha + (b.alpha - a.alpha) * f,
    )
}

fun lerpPalette(from: GradientPalette, to: GradientPalette, t: Float): GradientPalette =
    GradientPalette(
        base = lerpColor(from.base, to.base, t),
        primary = lerpColor(from.primary, to.primary, t),
        secondary = lerpColor(from.secondary, to.secondary, t),
        tertiary = lerpColor(from.tertiary, to.tertiary, t),
        highlight = lerpColor(from.highlight, to.highlight, t),
        isDark = to.isDark,
    )

private fun hueDistance(a: Float, b: Float): Float {
    val diff = abs(a - b) % 360f
    return min(diff, 360f - diff)
}

private fun shiftHue(hsl: Hsl, delta: Float): Hsl =
    Hsl(
        h = (hsl.h + delta + 360f) % 360f,
        s = (hsl.s * 0.95f).coerceIn(0.3f, 0.78f),
        l = hsl.l,
    )

fun buildGradientPaletteFromSwatches(
    primaryHsl: Hsl,
    secondaryHsl: Hsl,
    tertiaryHsl: Hsl,
    highlightHsl: Hsl,
    isDark: Boolean,
): GradientPalette {
    return if (isDark) {
        GradientPalette(
            base = hslToColor(primaryHsl.h, primaryHsl.s.coerceIn(0.14f, 0.42f), 0.065f),
            primary = hslToColor(primaryHsl.h, primaryHsl.s.coerceIn(0.38f, 0.85f), 0.34f),
            secondary = hslToColor(secondaryHsl.h, secondaryHsl.s.coerceIn(0.34f, 0.82f), 0.30f),
            tertiary = hslToColor(tertiaryHsl.h, tertiaryHsl.s.coerceIn(0.30f, 0.78f), 0.27f),
            highlight = hslToColor(highlightHsl.h, highlightHsl.s.coerceIn(0.42f, 0.90f), 0.46f),
            isDark = true,
        )
    } else {
        GradientPalette(
            base = hslToColor(primaryHsl.h, primaryHsl.s.coerceIn(0.10f, 0.28f), 0.94f),
            primary = hslToColor(primaryHsl.h, primaryHsl.s.coerceIn(0.32f, 0.65f), 0.75f),
            secondary = hslToColor(secondaryHsl.h, secondaryHsl.s.coerceIn(0.28f, 0.60f), 0.79f),
            tertiary = hslToColor(tertiaryHsl.h, tertiaryHsl.s.coerceIn(0.26f, 0.56f), 0.81f),
            highlight = hslToColor(highlightHsl.h, highlightHsl.s.coerceIn(0.35f, 0.68f), 0.82f),
            isDark = false,
        )
    }
}

fun gradientColorsFromHexPair(
    primaryHex: String,
    secondaryHex: String?,
    isDark: Boolean,
): GradientPalette {
    val primaryHsl = colorToHsl(parseHexColor(primaryHex))
    val secondaryRaw = secondaryHex?.let { colorToHsl(parseHexColor(it)) }
    val secondaryHsl = if (secondaryRaw != null && secondaryRaw.s >= 0.12f && hueDistance(secondaryRaw.h, primaryHsl.h) >= 26f) {
        secondaryRaw
    } else {
        shiftHue(primaryHsl, 42f)
    }
    val tertiaryHsl = shiftHue(primaryHsl, -48f)
    val highlightHsl = shiftHue(secondaryHsl, 22f)
    return buildGradientPaletteFromSwatches(primaryHsl, secondaryHsl, tertiaryHsl, highlightHsl, isDark)
}

fun computeVibrantBg(accentHex: String): Color {
    val c = parseHexColor(accentHex)
    val dr = (c.red * 255f * 0.16f + 8f).toInt().coerceIn(0, 255)
    val dg = (c.green * 255f * 0.16f + 8f).toInt().coerceIn(0, 255)
    val db = (c.blue * 255f * 0.16f + 10f).toInt().coerceIn(0, 255)
    return Color(dr, dg, db)
}

private fun channelToLinear(v: Float): Float =
    if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)

fun relativeLuminance(c: Color): Float =
    0.2126f * channelToLinear(c.red) +
        0.7152f * channelToLinear(c.green) +
        0.0722f * channelToLinear(c.blue)

fun contrastRatio(a: Color, b: Color): Float {
    val l1 = relativeLuminance(a)
    val l2 = relativeLuminance(b)
    return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
}

fun computeDynamicTextPalette(
    colors: GradientPalette,
    bgReference: Color,
    accentHex: String,
): DynamicTextPalette {
    val primaryHsl = colorToHsl(colors.primary)
    val highlightHsl = colorToHsl(colors.highlight)
    val isDarkBg = relativeLuminance(bgReference) < 0.34f

    val effectiveBg = lerpColor(
        bgReference,
        lerpColor(colors.primary, colors.secondary, 0.4f),
        if (isDarkBg) 0.28f else 0.22f,
    )

    val textHue = if (highlightHsl.s > 0.12f) highlightHsl.h else primaryHsl.h
    val baseHueSat = max(primaryHsl.s, highlightHsl.s)
    var textL = if (isDarkBg) 0.89f else 0.16f
    val textS = if (isDarkBg) (baseHueSat * 0.62f).coerceIn(0.28f, 0.56f) else (baseHueSat * 0.65f).coerceIn(0.32f, 0.62f)
    var textColor = hslToColor(textHue, textS, textL)
    repeat(10) {
        if (contrastRatio(textColor, effectiveBg) < 7.8f) {
            textL = if (isDarkBg) min(0.97f, textL + 0.015f) else max(0.05f, textL - 0.015f)
            textColor = hslToColor(textHue, textS, textL)
        }
    }

    var mutedL = if (isDarkBg) 0.72f else 0.34f
    val mutedS = (baseHueSat * 0.58f).coerceIn(0.26f, 0.54f)
    var mutedColor = hslToColor(primaryHsl.h, mutedS, mutedL)
    repeat(12) {
        if (contrastRatio(mutedColor, effectiveBg) < 4.7f) {
            mutedL = if (isDarkBg) min(0.92f, mutedL + 0.025f) else max(0.12f, mutedL - 0.025f)
            mutedColor = hslToColor(primaryHsl.h, mutedS, mutedL)
        }
    }

    val headingHue = if (highlightHsl.s >= 0.15f) highlightHsl.h else primaryHsl.h
    var headingL = if (isDarkBg) 0.76f else 0.30f
    val headingS = (baseHueSat * 0.92f).coerceIn(0.48f, 0.92f)
    var headingColor = hslToColor(headingHue, headingS, headingL)
    repeat(12) {
        if (contrastRatio(headingColor, effectiveBg) < 4.9f) {
            headingL = if (isDarkBg) min(0.92f, headingL + 0.025f) else max(0.14f, headingL - 0.025f)
            headingColor = hslToColor(headingHue, headingS, headingL)
        }
    }

    val accentSoft = hslToColor(headingHue, headingS.coerceIn(0.45f, 0.90f), if (isDarkBg) 0.74f else 0.42f)
    val accentColor = parseHexColor(accentHex)
    val textOnAccent = if (relativeLuminance(accentColor) > 0.44f) Color(0xFF0C1018) else Color.White

    return DynamicTextPalette(
        text = textColor,
        textMuted = mutedColor.copy(alpha = if (isDarkBg) 0.90f else 0.92f),
        textHeading = headingColor,
        accentSoft = accentSoft,
        textOnAccent = textOnAccent,
    )
}

fun boostVibrantGlowColor(
    color: Color,
    isDarkSurface: Boolean,
    minSat: Float = 0.78f,
    maxSat: Float = 1.0f,
    lightnessBoost: Float = 0f,
): Color {
    val hsl = colorToHsl(color)
    val boostedS = if (hsl.s < 0.08f) hsl.s else max(hsl.s * 1.22f, minSat).coerceIn(minSat, maxSat)
    val targetL = if (isDarkSurface) {
        (hsl.l.coerceIn(0.56f, 0.72f) + lightnessBoost).coerceIn(0.52f, 0.90f)
    } else {
        (hsl.l.coerceIn(0.42f, 0.56f) + lightnessBoost * 0.5f).coerceIn(0.38f, 0.72f)
    }
    return hslToColor(hsl.h, boostedS, targetL, alpha = 1f)
}

fun fastOutSlowIn(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).pow(3) / 2f
}
