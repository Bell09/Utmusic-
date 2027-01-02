package com.usic.player.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.AppFont
import com.usic.player.model.AppStyle
import com.usic.player.model.ThemeMode
import java.util.concurrent.ConcurrentHashMap

@OptIn(ExperimentalTextApi::class)
fun createAlloFontFamily(
    weightOffset: Int = 0,
    roundness: Int = 50,
    opticalSize: Int = 21,
): FontFamily {
    val rond = roundness.coerceIn(0, 100).toFloat()
    val opsz = opticalSize.coerceIn(9, 32).toFloat()
    fun variation(baseWeight: Int) = FontVariation.Settings(
        FontVariation.weight((baseWeight + weightOffset).coerceIn(100, 900)),
        FontVariation.Setting("ROND", rond),
        FontVariation.Setting("opsz", opsz),
    )
    return FontFamily(
        Font(R.font.allo_variable, FontWeight.Normal, variationSettings = variation(400)),
        Font(R.font.allo_variable, FontWeight.Medium, variationSettings = variation(500)),
        Font(R.font.allo_variable, FontWeight.SemiBold, variationSettings = variation(600)),
        Font(R.font.allo_variable, FontWeight.Bold, variationSettings = variation(700)),
        Font(R.font.allo_variable, FontWeight.ExtraBold, variationSettings = variation(800)),
    )
}

val AlloFontFamily by lazy { createAlloFontFamily() }

val LocalAlloFontFamily = staticCompositionLocalOf { AlloFontFamily }

private val alloVariationCache = ConcurrentHashMap<Long, FontFamily>()

fun fontFamilyFor(
    appFont: AppFont = AppFont.ALLO,
    weightOffset: Int = 0,
    roundness: Int = 50,
    opticalSize: Int = 21,
): FontFamily {
    val w = weightOffset.coerceIn(-300, 300)
    val r = roundness.coerceIn(0, 100)
    val o = opticalSize.coerceIn(9, 32)
    if (w == 0 && r == 50 && o == 21) return AlloFontFamily
    val key = ((w.toLong() + 1000L) shl 20) or ((r.toLong() and 0xFFL) shl 8) or (o.toLong() and 0xFFL)
    if (alloVariationCache.size > 96) alloVariationCache.clear()
    return alloVariationCache.getOrPut(key) { createAlloFontFamily(w, r, o) }
}

fun buildUsicTypography(
    appFont: AppFont = AppFont.ALLO,
    weightOffset: Int = 0,
    roundness: Int = 50,
    opticalSize: Int = 21,
): Typography {
    val family = fontFamilyFor(appFont, weightOffset, roundness, opticalSize)
    return Typography(
        displayLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.ExtraBold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = 0.sp),
        displayMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = 0.sp),
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 0.sp),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
        titleSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
        bodySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp),
        labelMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 15.sp),
        labelSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
    )
}

val UsicShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

data class UsicTokens(
    val accent: Color = Color(0xFFFA2D48),
    val bg: Color = Color.Black,
    val surface: Color = Color(0xFF0D0D0F),
    val surfaceVariant: Color = Color(0xFF1C1C1E),
    val outline: Color = Color(0x14FFFFFF),
    val text: Color = Color(0xFFF5F5F7),
    val textMuted: Color = Color(0xFF8A8A93),
    val textHeading: Color = Color(0xFFA6B1FF),
    val accentSoft: Color = Color(0xFF98A6FF),
    val textOnAccent: Color = Color.White,
    val primaryContainer: Color = Color(0xFF3E1922),
    val onPrimaryContainer: Color = Color(0xFFFFD9DE),
    val onSecondary: Color = Color.White,
    val secondaryContainer: Color = Color(0xFF2D1E32),
    val onSecondaryContainer: Color = Color(0xFFF3DAF5),
    val tertiary: Color = Color(0xFF5FC4E8),
    val onTertiary: Color = Color(0xFF0E1016),
    val tertiaryContainer: Color = Color(0xFF162D38),
    val onTertiaryContainer: Color = Color(0xFFCDE9F5),
    val isLight: Boolean = false,
    val appStyle: AppStyle = AppStyle.FROST,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val thumbnailCornerDp: Dp = 8.dp,
) {
    val smallThumbnailCornerDp: Dp
        get() = (thumbnailCornerDp * 0.75f).coerceAtLeast(0.dp)

    val cardBg: Color
        get() = when (appStyle) {
            AppStyle.GLASS -> if (isLight) Color.Black.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.07f)
            AppStyle.FROST -> if (isLight) surface.copy(alpha = 0.78f) else surface.copy(alpha = 0.84f)
            AppStyle.SOLID -> if (isLight) surface else surface
        }

    val cardBorder: Color
        get() = when (appStyle) {
            AppStyle.GLASS -> if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)
            AppStyle.FROST -> if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.08f)
            AppStyle.SOLID -> outline
        }

    val glassPillBg: Color
        get() = if (isLight) Color.White.copy(alpha = 0.74f) else Color.Black.copy(alpha = 0.36f)

    val glassPillBorder: Color
        get() = if (isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.22f)
}

val LocalUsicTokens = staticCompositionLocalOf { UsicTokens() }

@Composable
fun UsicTheme(
    tokens: UsicTokens,
    appFont: AppFont = AppFont.ALLO,
    fontScale: Float = 1.0f,
    fontWeightOffset: Int = 0,
    fontRoundness: Int = 50,
    fontOpticalSize: Int = 21,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (tokens.isLight) {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.textOnAccent,
            primaryContainer = tokens.primaryContainer,
            onPrimaryContainer = tokens.onPrimaryContainer,
            secondary = tokens.accentSoft,
            onSecondary = tokens.onSecondary,
            secondaryContainer = tokens.secondaryContainer,
            onSecondaryContainer = tokens.onSecondaryContainer,
            tertiary = tokens.tertiary,
            onTertiary = tokens.onTertiary,
            tertiaryContainer = tokens.tertiaryContainer,
            onTertiaryContainer = tokens.onTertiaryContainer,
            background = tokens.bg,
            onBackground = tokens.text,
            surface = tokens.surface,
            onSurface = tokens.text,
            surfaceVariant = tokens.surfaceVariant,
            onSurfaceVariant = tokens.textMuted,
            outline = tokens.outline,
            outlineVariant = tokens.outline.copy(alpha = 0.55f),
        )
    } else {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.textOnAccent,
            primaryContainer = tokens.primaryContainer,
            onPrimaryContainer = tokens.onPrimaryContainer,
            secondary = tokens.accentSoft,
            onSecondary = tokens.onSecondary,
            secondaryContainer = tokens.secondaryContainer,
            onSecondaryContainer = tokens.onSecondaryContainer,
            tertiary = tokens.tertiary,
            onTertiary = tokens.onTertiary,
            tertiaryContainer = tokens.tertiaryContainer,
            onTertiaryContainer = tokens.onTertiaryContainer,
            background = tokens.bg,
            onBackground = tokens.text,
            surface = tokens.surface,
            onSurface = tokens.text,
            surfaceVariant = tokens.surfaceVariant,
            onSurfaceVariant = tokens.textMuted,
            outline = tokens.outline,
            outlineVariant = tokens.outline.copy(alpha = 0.55f),
        )
    }

    val currentDensity = LocalDensity.current
    val animatedFontScale by animateFloatAsState(
        targetValue = fontScale.coerceIn(0.75f, 1.35f),
        animationSpec = tween(durationMillis = 180),
        label = "global_font_scale",
    )
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * animatedFontScale,
    )
    val alloFamily = fontFamilyFor(appFont, fontWeightOffset, fontRoundness, fontOpticalSize)

    CompositionLocalProvider(
        LocalUsicTokens provides tokens,
        LocalAlloFontFamily provides alloFamily,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildUsicTypography(
                appFont = appFont,
                weightOffset = fontWeightOffset,
                roundness = fontRoundness,
                opticalSize = fontOpticalSize,
            ),
            shapes = UsicShapes,
            content = content,
        )
    }
}
