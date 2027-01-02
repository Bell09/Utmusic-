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

data class DynamicTextPalette(
    val text: Color,
    val textMuted: Color,
    val textHeading: Color,
    val accentSoft: Color,
    val textOnAccent: Color,
    val primary: Color = Color(0xFFFA2D48),
    val primaryContainer: Color = Color(0xFF3E1922),
    val onPrimaryContainer: Color = Color(0xFFFFD9DE),
    val secondary: Color = Color(0xFF8C2F8A),
    val onSecondary: Color = Color.White,
    val secondaryContainer: Color = Color(0xFF2D1E32),
    val onSecondaryContainer: Color = Color(0xFFF3DAF5),
    val tertiary: Color = Color(0xFF197294),
    val onTertiary: Color = Color.White,
    val tertiaryContainer: Color = Color(0xFF162D38),
    val onTertiaryContainer: Color = Color(0xFFCDE9F5),
    val surfaceTinted: Color = Color(0xFF101116),
    val surfaceVariantTinted: Color = Color(0xFF1D1E26),
)

private fun ensureContrast(
    seedHue: Float,
    seedSat: Float,
    initialL: Float,
    background: Color,
    isDarkBg: Boolean,
    minRatio: Float,
    maxSat: Float = seedSat,
    minL: Float = 0.06f,
    maxL: Float = 0.97f,
): Color {
    val sat = seedSat.coerceAtMost(maxSat)
    var l = initialL.coerceIn(minL, maxL)
    var c = hslToColor(seedHue, sat, l)
    var step = 0
    while (contrastRatio(c, background) < minRatio && step < 28) {
        l = if (isDarkBg) min(maxL, l + 0.022f) else max(minL, l - 0.022f)
        c = hslToColor(seedHue, sat, l)
        step++
    }
    return c
}

fun computeDynamicTextPalette(
    colors: GradientPalette,
    bgReference: Color,
    accentHex: String,
): DynamicTextPalette {
    val primaryHsl = colorToHsl(colors.primary)
    val secondaryHsl = colorToHsl(colors.secondary)
    val tertiaryHsl = colorToHsl(colors.tertiary)
    val highlightHsl = colorToHsl(colors.highlight)
    val isDarkBg = relativeLuminance(bgReference) < 0.36f

    // Match the actual effective luminance of MetrolistLiquidBackground in both modes.
    val effectiveBg = if (isDarkBg) {
        lerpColor(
            bgReference,
            lerpColor(colors.primary, colors.secondary, 0.42f),
            0.26f,
        )
    } else {
        lerpColor(
            Color(0xFFFAF9FC),
            lerpColor(colors.primary, colors.secondary, 0.38f),
            0.20f,
        )
    }

    val pHue = primaryHsl.h
    val sHue = if (secondaryHsl.s >= 0.12f) secondaryHsl.h else (pHue + 36f) % 360f
    val tHue = if (tertiaryHsl.s >= 0.12f) tertiaryHsl.h else (pHue + 312f) % 360f
    val hHue = if (highlightHsl.s >= 0.16f) highlightHsl.h else pHue
    val baseSat = max(primaryHsl.s, highlightHsl.s).coerceIn(0.18f, 0.88f)

    // Material 3 Expressive readable body text (very crisp on both dark and light liquid surfaces)
    val textColor = ensureContrast(
        seedHue = pHue,
        seedSat = if (isDarkBg) (baseSat * 0.18f).coerceIn(0.06f, 0.22f) else (baseSat * 0.24f).coerceIn(0.10f, 0.28f),
        initialL = if (isDarkBg) 0.94f else 0.12f,
        background = effectiveBg,
        isDarkBg = isDarkBg,
        minRatio = if (isDarkBg) 10.5f else 9.0f,
    )

    // Material 3 Expressive readable secondary/muted text (artists, timestamps, inactive labels)
    val mutedColor = ensureContrast(
        seedHue = pHue,
        seedSat = if (isDarkBg) (baseSat * 0.26f).coerceIn(0.10f, 0.30f) else (baseSat * 0.26f).coerceIn(0.12f, 0.30f),
        initialL = if (isDarkBg) 0.76f else 0.32f,
        background = effectiveBg,
        isDarkBg = isDarkBg,
        minRatio = if (isDarkBg) 5.5f else 5.0f,
    )

    // Material 3 Expressive primary accent derived faithfully from artwork hue
    val expressivePrimary = ensureContrast(
        seedHue = pHue,
        seedSat = if (isDarkBg) (baseSat * 0.82f).coerceIn(0.46f, 0.84f) else (baseSat * 0.78f).coerceIn(0.44f, 0.78f),
        initialL = if (isDarkBg) 0.76f else 0.36f,
        background = effectiveBg,
        isDarkBg = isDarkBg,
        minRatio = if (isDarkBg) 5.8f else 4.9f,
    )

    // Expressive heading color (Home, Search, Library, active nav label)
    val headingColor = ensureContrast(
        seedHue = hHue,
        seedSat = if (isDarkBg) (baseSat * 0.72f).coerceIn(0.38f, 0.78f) else (baseSat * 0.76f).coerceIn(0.42f, 0.76f),
        initialL = if (isDarkBg) 0.84f else 0.28f,
        background = effectiveBg,
        isDarkBg = isDarkBg,
        minRatio = if (isDarkBg) 7.0f else 5.8f,
    )

    val expressiveSecondary = ensureContrast(
        seedHue = sHue,
        seedSat = if (isDarkBg) (secondaryHsl.s * 0.74f).coerceIn(0.34f, 0.72f) else (secondaryHsl.s * 0.70f).coerceIn(0.34f, 0.68f),
        initialL = if (isDarkBg) 0.76f else 0.38f,
        background = effectiveBg,
        isDarkBg = isDarkBg,
        minRatio = if (isDarkBg) 5.4f else 4.6f,
    )

    val expressiveTertiary = ensureContrast(
        seedHue = tHue,
        seedSat = if (isDarkBg) (tertiaryHsl.s * 0.76f).coerceIn(0.34f, 0.74f) else (tertiaryHsl.s * 0.72f).coerceIn(0.34f, 0.68f),
        initialL = if (isDarkBg) 0.78f else 0.37f,
        background = effectiveBg,
        isDarkBg = isDarkBg,
        minRatio = if (isDarkBg) 5.4f else 4.6f,
    )

    val primaryContainer = if (isDarkBg) {
        hslToColor(pHue, (baseSat * 0.45f).coerceIn(0.20f, 0.48f), 0.20f)
    } else {
        hslToColor(pHue, (baseSat * 0.68f).coerceIn(0.30f, 0.72f), 0.90f)
    }
    val onPrimaryContainer = if (isDarkBg) {
        hslToColor(pHue, (baseSat * 0.65f).coerceIn(0.30f, 0.72f), 0.92f)
    } else {
        hslToColor(pHue, (baseSat * 0.72f).coerceIn(0.32f, 0.76f), 0.14f)
    }

    val secondaryContainer = if (isDarkBg) {
        hslToColor(sHue, (secondaryHsl.s * 0.38f).coerceIn(0.16f, 0.42f), 0.20f)
    } else {
        hslToColor(sHue, (secondaryHsl.s * 0.56f).coerceIn(0.24f, 0.60f), 0.91f)
    }
    val onSecondaryContainer = if (isDarkBg) {
        hslToColor(sHue, (secondaryHsl.s * 0.55f).coerceIn(0.22f, 0.62f), 0.92f)
    } else {
        hslToColor(sHue, (secondaryHsl.s * 0.64f).coerceIn(0.26f, 0.68f), 0.15f)
    }

    val tertiaryContainer = if (isDarkBg) {
        hslToColor(tHue, (tertiaryHsl.s * 0.38f).coerceIn(0.16f, 0.42f), 0.21f)
    } else {
        hslToColor(tHue, (tertiaryHsl.s * 0.56f).coerceIn(0.24f, 0.60f), 0.91f)
    }
    val onTertiaryContainer = if (isDarkBg) {
        hslToColor(tHue, (tertiaryHsl.s * 0.55f).coerceIn(0.22f, 0.62f), 0.92f)
    } else {
        hslToColor(tHue, (tertiaryHsl.s * 0.64f).coerceIn(0.26f, 0.68f), 0.15f)
    }

    val surfaceTinted = if (isDarkBg) {
        hslToColor(pHue, (baseSat * 0.20f).coerceIn(0.06f, 0.22f), 0.065f)
    } else {
        hslToColor(pHue, (baseSat * 0.22f).coerceIn(0.06f, 0.24f), 0.975f)
    }
    val surfaceVariantTinted = if (isDarkBg) {
        hslToColor(pHue, (baseSat * 0.22f).coerceIn(0.08f, 0.24f), 0.13f)
    } else {
        hslToColor(pHue, (baseSat * 0.24f).coerceIn(0.08f, 0.26f), 0.925f)
    }

    val accentColor = parseHexColor(accentHex)
    val textOnAccent = if (relativeLuminance(accentColor) > 0.42f) Color(0xFF0E1016) else Color.White
    val onSecondary = if (relativeLuminance(expressiveSecondary) > 0.42f) Color(0xFF0E1016) else Color.White
    val onTertiary = if (relativeLuminance(expressiveTertiary) > 0.42f) Color(0xFF0E1016) else Color.White

    return DynamicTextPalette(
        text = textColor,
        textMuted = mutedColor,
        textHeading = headingColor,
        accentSoft = expressiveSecondary,
        textOnAccent = textOnAccent,
        primary = expressivePrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = expressiveSecondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = expressiveTertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        surfaceTinted = surfaceTinted,
        surfaceVariantTinted = surfaceVariantTinted,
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
