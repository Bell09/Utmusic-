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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usic.player.R
import com.usic.player.model.AppFont
import com.usic.player.model.AppStyle
import com.usic.player.model.ThemeMode
import java.util.concurrent.ConcurrentHashMap

val SFProDisplayFontFamily by lazy {
    FontFamily(
        Font(R.font.sf_pro_display_regular, FontWeight.Normal),
        Font(R.font.sf_pro_display_medium, FontWeight.Medium),
        Font(R.font.sf_pro_display_semibold, FontWeight.SemiBold),
        Font(R.font.sf_pro_display_bold, FontWeight.Bold),
        Font(R.font.sf_pro_display_bold, FontWeight.ExtraBold),
    )
}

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

val MetropolisExtraBold by lazy {
    FontFamily(
        Font(R.font.metropolis_extrabold, FontWeight.ExtraBold),
    )
}

private fun singleFileFontFamily(resId: Int): FontFamily = FontFamily(
    Font(resId, FontWeight.Normal),
    Font(resId, FontWeight.Medium),
    Font(resId, FontWeight.SemiBold),
    Font(resId, FontWeight.Bold),
    Font(resId, FontWeight.ExtraBold),
)

val SailFontFamily by lazy { singleFileFontFamily(R.font.sail) }

private val fontFamilyCache = ConcurrentHashMap<AppFont, FontFamily>()
private val alloVariationCache = ConcurrentHashMap<Long, FontFamily>()

private fun createFontFamily(appFont: AppFont): FontFamily = when (appFont) {
    AppFont.ALLO -> AlloFontFamily
    AppFont.LUXURY_CORMORANT -> singleFileFontFamily(R.font.cormorant_garamond)
    AppFont.LUXURY_CINZEL -> singleFileFontFamily(R.font.cinzel)
    AppFont.LUXURY_PLAYFAIR -> singleFileFontFamily(R.font.playfair_display)
    AppFont.SAIL -> SailFontFamily
    AppFont.SYSTEM -> FontFamily.Default
    AppFont.UF_AGAINST -> singleFileFontFamily(R.font.uf_against)
    AppFont.UF_AMADI_VINTAGE -> singleFileFontFamily(R.font.uf_amadi_vintage)
    AppFont.UF_AMAGARAPATI -> singleFileFontFamily(R.font.uf_amagarapati)
    AppFont.UF_ANEFITY -> singleFileFontFamily(R.font.uf_anefity)
    AppFont.UF_ANGERIS_DISCO -> singleFileFontFamily(R.font.uf_angeris_disco)
    AppFont.UF_BAMINE -> singleFileFontFamily(R.font.uf_bamine)
    AppFont.UF_BOLLGO -> singleFileFontFamily(R.font.uf_bollgo)
    AppFont.UF_BORGENY -> singleFileFontFamily(R.font.uf_borgeny)
    AppFont.UF_BOVERKY -> singleFileFontFamily(R.font.uf_boverky)
    AppFont.UF_BRILLIANT_HONEY -> singleFileFontFamily(R.font.uf_brilliant_honey)
    AppFont.UF_CARGEN -> singleFileFontFamily(R.font.uf_cargen)
    AppFont.UF_CORDON_BLEU -> singleFileFontFamily(R.font.uf_cordon_bleu)
    AppFont.UF_CS_AMERTA_DISTORT -> singleFileFontFamily(R.font.uf_cs_amerta_distort)
    AppFont.UF_DEGLION -> singleFileFontFamily(R.font.uf_deglion)
    AppFont.UF_DELIGHTED_B -> singleFileFontFamily(R.font.uf_delighted_b)
    AppFont.UF_DIAMOND_DUST -> singleFileFontFamily(R.font.uf_diamond_dust)
    AppFont.UF_EIGHART_VINTAGE -> singleFileFontFamily(R.font.uf_eighart_vintage)
    AppFont.UF_EVORIA -> singleFileFontFamily(R.font.uf_evoria)
    AppFont.UF_FALL_IS_COMING -> singleFileFontFamily(R.font.uf_fall_is_coming)
    AppFont.UF_FOLIAGE_BOLD -> singleFileFontFamily(R.font.uf_foliage_bold)
    AppFont.UF_FUGO -> singleFileFontFamily(R.font.uf_fugo)
    AppFont.UF_GALLIENT -> singleFileFontFamily(R.font.uf_gallient)
    AppFont.UF_GERYNA -> singleFileFontFamily(R.font.uf_geryna)
    AppFont.UF_GHINA -> singleFileFontFamily(R.font.uf_ghina)
    AppFont.UF_GILLIE_QUEST -> singleFileFontFamily(R.font.uf_gillie_quest)
    AppFont.UF_HUTAN_BERKABUT -> singleFileFontFamily(R.font.uf_hutan_berkabut)
    AppFont.UF_KETINSTE -> singleFileFontFamily(R.font.uf_ketinste)
    AppFont.UF_KUGILE -> singleFileFontFamily(R.font.uf_kugile)
    AppFont.UF_LAVONE -> singleFileFontFamily(R.font.uf_lavone)
    AppFont.UF_LEMON_SMASH -> singleFileFontFamily(R.font.uf_lemon_smash)
    AppFont.UF_MARIGE_THIN -> singleFileFontFamily(R.font.uf_marige_thin)
    AppFont.UF_MAYFEST -> singleFileFontFamily(R.font.uf_mayfest)
    AppFont.UF_MAYFORD_DISPLAY -> singleFileFontFamily(R.font.uf_mayford_display)
    AppFont.UF_MEFONGA -> singleFileFontFamily(R.font.uf_mefonga)
    AppFont.UF_MEYLDA -> singleFileFontFamily(R.font.uf_meylda)
    AppFont.UF_MOGLAN -> singleFileFontFamily(R.font.uf_moglan)
    AppFont.UF_MOLING -> singleFileFontFamily(R.font.uf_moling)
    AppFont.UF_NESTINE_REFRACTED -> singleFileFontFamily(R.font.uf_nestine_refracted)
    AppFont.UF_PARAGONE_SERIF -> singleFileFontFamily(R.font.uf_paragone_serif)
    AppFont.UF_PICABRO -> singleFileFontFamily(R.font.uf_picabro)
    AppFont.UF_PIXELTA -> singleFileFontFamily(R.font.uf_pixelta)
    AppFont.UF_QANTHURA -> singleFileFontFamily(R.font.uf_qanthura)
    AppFont.UF_QUASTRO -> singleFileFontFamily(R.font.uf_quastro)
    AppFont.UF_QUESHA -> singleFileFontFamily(R.font.uf_quesha)
    AppFont.UF_QUIN -> singleFileFontFamily(R.font.uf_quin)
    AppFont.UF_RACLIE -> singleFileFontFamily(R.font.uf_raclie)
    AppFont.UF_RADEYN -> singleFileFontFamily(R.font.uf_radeyn)
    AppFont.UF_REGAIN -> singleFileFontFamily(R.font.uf_regain)
    AppFont.UF_ROGSANT_SOFT -> singleFileFontFamily(R.font.uf_rogsant_soft)
    AppFont.UF_ROLIVE -> singleFileFontFamily(R.font.uf_rolive)
    AppFont.UF_SALIRIC -> singleFileFontFamily(R.font.uf_saliric)
    AppFont.UF_SANDY_KING -> singleFileFontFamily(R.font.uf_sandy_king)
    AppFont.UF_SWEET_REVENGE -> singleFileFontFamily(R.font.uf_sweet_revenge)
    AppFont.UF_THE_QUNDIES -> singleFileFontFamily(R.font.uf_the_qundies)
    AppFont.UF_THEDOUGH -> singleFileFontFamily(R.font.uf_thedough)
}

fun fontFamilyFor(
    appFont: AppFont,
    weightOffset: Int = 0,
    roundness: Int = 50,
    opticalSize: Int = 21,
): FontFamily {
    if (appFont == AppFont.ALLO) {
        val w = weightOffset.coerceIn(-300, 300)
        val r = roundness.coerceIn(0, 100)
        val o = opticalSize.coerceIn(9, 32)
        if (w == 0 && r == 50 && o == 21) return AlloFontFamily
        val key = ((w.toLong() + 1000L) shl 20) or ((r.toLong() and 0xFFL) shl 8) or (o.toLong() and 0xFFL)
        if (alloVariationCache.size > 96) alloVariationCache.clear()
        return alloVariationCache.getOrPut(key) { createAlloFontFamily(w, r, o) }
    }
    return fontFamilyCache.getOrPut(appFont) { createFontFamily(appFont) }
}

fun buildUsicTypography(
    appFont: AppFont,
    weightOffset: Int = 0,
    roundness: Int = 50,
    opticalSize: Int = 21,
): Typography {
    val family = fontFamilyFor(appFont, weightOffset, roundness, opticalSize)
    val displayTracking = if (appFont != AppFont.SYSTEM) 0.sp else (-0.4).sp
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
