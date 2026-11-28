package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxScriptFamily

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val NotoSansFontFamily = FontFamily(
    Font(R.font.noto_sans, FontWeight.Normal),
    Font(R.font.noto_sans, FontWeight.Medium),
    Font(R.font.noto_sans, FontWeight.SemiBold),
    Font(R.font.noto_sans, FontWeight.Bold)
)

val NotoKannadaFontFamily = FontFamily(
    Font(R.font.noto_sans_kannada, FontWeight.Normal),
    Font(R.font.noto_sans_kannada, FontWeight.Medium),
    Font(R.font.noto_sans_kannada, FontWeight.SemiBold),
    Font(R.font.noto_sans_kannada, FontWeight.Bold)
)

val NotoDevanagariFontFamily = FontFamily(
    Font(R.font.noto_sans_devanagari, FontWeight.Normal),
    Font(R.font.noto_sans_devanagari, FontWeight.Medium),
    Font(R.font.noto_sans_devanagari, FontWeight.SemiBold),
    Font(R.font.noto_sans_devanagari, FontWeight.Bold)
)

val NotoBengaliFontFamily = FontFamily(
    Font(R.font.noto_sans_bengali, FontWeight.Normal),
    Font(R.font.noto_sans_bengali, FontWeight.Medium),
    Font(R.font.noto_sans_bengali, FontWeight.SemiBold),
    Font(R.font.noto_sans_bengali, FontWeight.Bold)
)

val NotoTamilFontFamily = FontFamily(
    Font(R.font.noto_sans_tamil, FontWeight.Normal),
    Font(R.font.noto_sans_tamil, FontWeight.Medium),
    Font(R.font.noto_sans_tamil, FontWeight.SemiBold),
    Font(R.font.noto_sans_tamil, FontWeight.Bold)
)

val NotoTeluguFontFamily = FontFamily(
    Font(R.font.noto_sans_telugu, FontWeight.Normal),
    Font(R.font.noto_sans_telugu, FontWeight.Medium),
    Font(R.font.noto_sans_telugu, FontWeight.SemiBold),
    Font(R.font.noto_sans_telugu, FontWeight.Bold)
)

val NotoMalayalamFontFamily = FontFamily(
    Font(R.font.noto_sans_malayalam, FontWeight.Normal),
    Font(R.font.noto_sans_malayalam, FontWeight.Medium),
    Font(R.font.noto_sans_malayalam, FontWeight.SemiBold),
    Font(R.font.noto_sans_malayalam, FontWeight.Bold)
)

val NotoGujaratiFontFamily = FontFamily(
    Font(R.font.noto_sans_gujarati, FontWeight.Normal),
    Font(R.font.noto_sans_gujarati, FontWeight.Medium),
    Font(R.font.noto_sans_gujarati, FontWeight.SemiBold),
    Font(R.font.noto_sans_gujarati, FontWeight.Bold)
)

val NotoGurmukhiFontFamily = FontFamily(
    Font(R.font.noto_sans_gurmukhi, FontWeight.Normal),
    Font(R.font.noto_sans_gurmukhi, FontWeight.Medium),
    Font(R.font.noto_sans_gurmukhi, FontWeight.SemiBold),
    Font(R.font.noto_sans_gurmukhi, FontWeight.Bold)
)

val NotoOriyaFontFamily = FontFamily(
    Font(R.font.noto_sans_oriya, FontWeight.Normal),
    Font(R.font.noto_sans_oriya, FontWeight.Medium),
    Font(R.font.noto_sans_oriya, FontWeight.SemiBold),
    Font(R.font.noto_sans_oriya, FontWeight.Bold)
)

val NotoArabicFontFamily = FontFamily(
    Font(R.font.noto_sans_arabic, FontWeight.Normal),
    Font(R.font.noto_sans_arabic, FontWeight.Medium),
    Font(R.font.noto_sans_arabic, FontWeight.SemiBold),
    Font(R.font.noto_sans_arabic, FontWeight.Bold)
)

val NotoMeeteiMayekFontFamily = FontFamily(
    Font(R.font.noto_sans_meetei_mayek, FontWeight.Normal),
    Font(R.font.noto_sans_meetei_mayek, FontWeight.Medium),
    Font(R.font.noto_sans_meetei_mayek, FontWeight.SemiBold),
    Font(R.font.noto_sans_meetei_mayek, FontWeight.Bold)
)

val NotoOlChikiFontFamily = FontFamily(
    Font(R.font.noto_sans_ol_chiki, FontWeight.Normal),
    Font(R.font.noto_sans_ol_chiki, FontWeight.Medium),
    Font(R.font.noto_sans_ol_chiki, FontWeight.SemiBold),
    Font(R.font.noto_sans_ol_chiki, FontWeight.Bold)
)

fun fontFamilyForScript(scriptFamily: VoxScriptFamily): FontFamily = when (scriptFamily) {
    VoxScriptFamily.LATIN -> InterFontFamily
    VoxScriptFamily.DEVANAGARI -> NotoDevanagariFontFamily
    VoxScriptFamily.KANNADA -> NotoKannadaFontFamily
    VoxScriptFamily.BENGALI -> NotoBengaliFontFamily
    VoxScriptFamily.TAMIL -> NotoTamilFontFamily
    VoxScriptFamily.TELUGU -> NotoTeluguFontFamily
    VoxScriptFamily.MALAYALAM -> NotoMalayalamFontFamily
    VoxScriptFamily.GUJARATI -> NotoGujaratiFontFamily
    VoxScriptFamily.GURMUKHI -> NotoGurmukhiFontFamily
    VoxScriptFamily.ODIA -> NotoOriyaFontFamily
    VoxScriptFamily.ARABIC -> NotoArabicFontFamily
    VoxScriptFamily.MEETEI_MAYEK -> NotoMeeteiMayekFontFamily
    VoxScriptFamily.OL_CHIKI -> NotoOlChikiFontFamily
}

fun voxBodyFontFamily(language: VoxLanguage): FontFamily = fontFamilyForScript(language.scriptFamily)

fun voxDisplayFontFamily(language: VoxLanguage): FontFamily = fontFamilyForScript(language.scriptFamily)

/**
 * VoxCare Multilingual Typography System:
 * - Inter for English / Latin
 * - Local bundled Noto Sans script fonts for all 22 Indian scheduled languages
 * - Generous line heights (~1.45x - 1.55x) for elderly & clinical clarity
 * - Supports Large Text Mode cleanly without glyph clipping
 */
fun voxTypography(
    language: VoxLanguage = VoxLanguage.ENGLISH,
    largeText: Boolean = false
): Typography {
    val scale = if (largeText) 1.18f else 1.0f
    fun scaledSp(base: Float) = (base * scale).sp

    val displayFamily = voxDisplayFontFamily(language)
    val bodyFamily = voxBodyFontFamily(language)
    val scriptLineBoost = if (language == VoxLanguage.ENGLISH) 1.0f else 1.10f
    fun lineSp(base: Float) = (base * scale * scriptLineBoost).sp

    return Typography(
        displaySmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = scaledSp(30f),
            lineHeight = lineSp(40f),
            letterSpacing = (-0.3).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = scaledSp(24f),
            lineHeight = lineSp(34f),
            letterSpacing = (-0.2).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = scaledSp(20f),
            lineHeight = lineSp(29f)
        ),
        titleLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = scaledSp(20f),
            lineHeight = lineSp(28f)
        ),
        titleMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = scaledSp(17f),
            lineHeight = lineSp(26f)
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = scaledSp(16f),
            lineHeight = lineSp(23f)
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = scaledSp(16.5f),
            lineHeight = lineSp(25f),
            letterSpacing = 0.1.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = scaledSp(15f),
            lineHeight = lineSp(22.5f),
            letterSpacing = 0.1.sp
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = scaledSp(13.5f),
            lineHeight = lineSp(20f)
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = scaledSp(15.5f),
            lineHeight = lineSp(22f)
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = scaledSp(14f),
            lineHeight = lineSp(20f)
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = scaledSp(12.5f),
            lineHeight = lineSp(18f)
        )
    )
}

fun voxMedicalInstructionStyle(
    language: VoxLanguage = VoxLanguage.ENGLISH,
    largeText: Boolean = false
): TextStyle {
    val scale = if (largeText) 1.18f else 1.0f
    val scriptBoost = if (language == VoxLanguage.ENGLISH) 1.0f else 1.10f
    return TextStyle(
        fontFamily = voxBodyFontFamily(language),
        fontWeight = FontWeight.Medium,
        fontSize = (17.5f * scale).sp,
        lineHeight = (26.5f * scale * scriptBoost).sp,
        letterSpacing = 0.1.sp
    )
}

val VoxTypography: Typography = voxTypography()
