package com.usic.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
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

fun buildUsicTypography(appFont: AppFont): Typography {
    val uiFamily = if (appFont == AppFont.ALLO) SFProDisplayFontFamily else SFProDisplayFontFamily
    val titleFamily = if (appFont == AppFont.ALLO) SFProDisplayFontFamily else SFProDisplayFontFamily
    return Typography(
        displayLarge = TextStyle(fontFamily = titleFamily, fontWeight = FontWeight.ExtraBold, fontSize = 38.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp),
        displayMedium = TextStyle(fontFamily = titleFamily, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp),
        headlineMedium = TextStyle(fontFamily = titleFamily, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
        titleLarge = TextStyle(fontFamily = titleFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 22.sp, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontFamily = uiFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
        titleSmall = TextStyle(fontFamily = uiFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp),
        bodyLarge = TextStyle(fontFamily = uiFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
        bodyMedium = TextStyle(fontFamily = uiFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
        bodySmall = TextStyle(fontFamily = uiFamily, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 15.sp),
        labelLarge = TextStyle(fontFamily = uiFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp),
        labelMedium = TextStyle(fontFamily = uiFamily, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 14.sp),
        labelSmall = TextStyle(fontFamily = uiFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.4.sp),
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
    appFont: AppFont = AppFont.ALLO,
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

    CompositionLocalProvider(LocalUsicTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildUsicTypography(appFont),
            shapes = UsicShapes,
            content = content,
        )
    }
}
