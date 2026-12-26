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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.AppFont
import com.usic.player.model.AppStyle
import com.usic.player.model.ThemeMode

val SFProDisplayFontFamily = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.Normal),
    Font(R.font.sf_pro_display_medium, FontWeight.Medium),
    Font(R.font.sf_pro_display_semibold, FontWeight.SemiBold),
    Font(R.font.sf_pro_display_bold, FontWeight.Bold),
    Font(R.font.sf_pro_display_bold, FontWeight.ExtraBold),
)

val AlloFontFamily = FontFamily(
    Font(R.font.allo_variable, FontWeight.Normal),
    Font(R.font.allo_variable, FontWeight.Medium),
    Font(R.font.allo_variable, FontWeight.SemiBold),
    Font(R.font.allo_variable, FontWeight.Bold),
    Font(R.font.metropolis_extrabold, FontWeight.ExtraBold),
)

val MetropolisExtraBold = FontFamily(
    Font(R.font.metropolis_extrabold, FontWeight.ExtraBold),
)

private fun singleFileFontFamily(resId: Int): FontFamily = FontFamily(
    Font(resId, FontWeight.Normal),
    Font(resId, FontWeight.Medium),
    Font(resId, FontWeight.SemiBold),
    Font(resId, FontWeight.Bold),
    Font(resId, FontWeight.ExtraBold),
)

val SailFontFamily = singleFileFontFamily(R.font.sail)
val LibraSansFontFamily = singleFileFontFamily(R.font.plus_jakarta_sans)
val TanPearlFontFamily = singleFileFontFamily(R.font.fraunces)
val DreamAvenueFontFamily = singleFileFontFamily(R.font.cormorant_garamond)
val KugileFontFamily = singleFileFontFamily(R.font.cinzel)
val OleagieFontFamily = singleFileFontFamily(R.font.playfair_display)
val AfraFontFamily = singleFileFontFamily(R.font.syne)
val ArsenicaFontFamily = singleFileFontFamily(R.font.bodoni_moda)
val FrunchySageFontFamily = singleFileFontFamily(R.font.berkshire_swash)

fun fontFamilyFor(appFont: AppFont): FontFamily = when (appFont) {
    AppFont.SAIL -> SailFontFamily
    AppFont.SYSTEM -> FontFamily.Default
    AppFont.LIBRA_SANS -> LibraSansFontFamily
    AppFont.TAN_PEARL -> TanPearlFontFamily
    AppFont.DREAM_AVENUE -> DreamAvenueFontFamily
    AppFont.KUGILE -> KugileFontFamily
    AppFont.OLEAGIE -> OleagieFontFamily
    AppFont.AFRA -> AfraFontFamily
    AppFont.ARSENICA -> ArsenicaFontFamily
    AppFont.FRUNCHY_SAGE -> FrunchySageFontFamily
}

fun buildUsicTypography(appFont: AppFont): Typography {
    val family = fontFamilyFor(appFont)
    val isScriptOrSerif = appFont == AppFont.SAIL ||
        appFont == AppFont.FRUNCHY_SAGE ||
        appFont == AppFont.DREAM_AVENUE ||
        appFont == AppFont.TAN_PEARL ||
        appFont == AppFont.OLEAGIE ||
        appFont == AppFont.ARSENICA
    val displayTracking = if (isScriptOrSerif) 0.sp else (-0.4).sp
    return Typography(
        displayLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.ExtraBold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = displayTracking),
        displayMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = displayTracking),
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
    val isLight: Boolean = false,
    val appStyle: AppStyle = AppStyle.FROST,
    val themeMode: ThemeMode = ThemeMode.DARK,
) {
    val cardBg: Color
        get() = when (appStyle) {
            AppStyle.GLASS -> if (isLight) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.07f)
            AppStyle.FROST -> if (isLight) Color(0xFFF4F4F6) else Color(0xFF141418).copy(alpha = 0.88f)
            AppStyle.SOLID -> if (isLight) Color(0xFFF7F7F9) else Color(0xFF121216)
        }

    val cardBorder: Color
        get() = when (appStyle) {
            AppStyle.GLASS -> if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)
            AppStyle.FROST -> if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f)
            AppStyle.SOLID -> if (isLight) Color(0xFFE5E5EA) else outline
        }

    val glassPillBg: Color
        get() = if (isLight) Color.White.copy(alpha = 0.68f) else Color.Black.copy(alpha = 0.36f)

    val glassPillBorder: Color
        get() = if (isLight) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.22f)
}

val LocalUsicTokens = staticCompositionLocalOf { UsicTokens() }

@Composable
fun UsicTheme(
    tokens: UsicTokens,
    appFont: AppFont = AppFont.SAIL,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (tokens.isLight) {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.textOnAccent,
            secondary = tokens.accentSoft,
            background = tokens.bg,
            onBackground = tokens.text,
            surface = tokens.surface,
            onSurface = tokens.text,
            surfaceVariant = tokens.surfaceVariant,
            onSurfaceVariant = tokens.textMuted,
            outline = tokens.outline,
        )
    } else {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.textOnAccent,
            secondary = tokens.accentSoft,
            background = tokens.bg,
            onBackground = tokens.text,
            surface = tokens.surface,
            onSurface = tokens.text,
            surfaceVariant = tokens.surfaceVariant,
            onSurfaceVariant = tokens.textMuted,
            outline = tokens.outline,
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

    CompositionLocalProvider(
        LocalUsicTokens provides tokens,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildUsicTypography(appFont),
            shapes = UsicShapes,
            content = content,
        )
    }
}
