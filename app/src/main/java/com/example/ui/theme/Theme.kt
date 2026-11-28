package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.i18n.VoxLanguage

enum class VoxThemeMode(val code: String, val label: String) {
    SYSTEM("SYSTEM", "System Default"),
    LIGHT("LIGHT", "Light Mode"),
    DARK("DARK", "Dark Mode");

    companion object {
        fun fromCode(raw: String?): VoxThemeMode =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

object VoxThemePrefs {
    private const val PREF_NAME = "voxcare_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    fun loadThemeMode(context: Context): VoxThemeMode {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return VoxThemeMode.fromCode(prefs.getString(KEY_THEME_MODE, VoxThemeMode.SYSTEM.code))
    }

    fun saveThemeMode(context: Context, mode: VoxThemeMode) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_THEME_MODE, mode.code).apply()
    }
}

@Immutable
data class VoxSemanticColors(
    val isDark: Boolean = false,
    val isHighContrast: Boolean = false,
    val orangeAccent: Color = VoxOrange,
    val orangeContainer: Color = VoxOrangeContainer,
    val onOrangeContainer: Color = OnVoxOrangeContainer,
    val orangeTint: Color = VoxOrangeTint,
    val orangeOnNavy: Color = VoxOrangeOnNavy,
    val midnightNavy: Color = MidnightNavy,
    val onMidnightNavy: Color = PureWhite,
    val softBlue: Color = SoftBlue,
    val softBlueTint: Color = SoftBlueTint,
    val onSoftBlue: Color = MidnightNavy,
    val headingColor: Color = MidnightNavy,
    val cardBorder: Color = LightOutline,
    val warning: Color = SemanticWarning,
    val warningContainer: Color = SemanticWarningContainer,
    val onWarningContainer: Color = OnSemanticWarningContainer,
    val emergency: Color = SemanticEmergency,
    val emergencyContainer: Color = SemanticEmergencyContainer,
    val onEmergencyContainer: Color = OnSemanticEmergencyContainer,
    val success: Color = SemanticSuccess,
    val successContainer: Color = SemanticSuccessContainer,
    val onSuccessContainer: Color = OnSemanticSuccessContainer
)

val LocalVoxSemanticColors = staticCompositionLocalOf { VoxSemanticColors() }
val LocalReduceAnimations = staticCompositionLocalOf { false }

private val VoxLightColorScheme = lightColorScheme(
    primary = VoxOrange,
    onPrimary = PureWhite,
    primaryContainer = VoxOrangeContainer,
    onPrimaryContainer = OnVoxOrangeContainer,
    secondary = DeepCharcoal,
    onSecondary = PureWhite,
    secondaryContainer = SoftBlue,
    onSecondaryContainer = MidnightNavy,
    tertiary = SemanticSuccess,
    onTertiary = PureWhite,
    tertiaryContainer = SemanticSuccessContainer,
    onTertiaryContainer = OnSemanticSuccessContainer,
    background = CoolOffWhite,
    onBackground = DeepCharcoal,
    surface = PureWhite,
    onSurface = DeepCharcoal,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = MutedGrey,
    outline = LightOutline,
    outlineVariant = SoftBlueBorder,
    error = SemanticEmergency,
    onError = PureWhite,
    errorContainer = SemanticEmergencyContainer,
    onErrorContainer = OnSemanticEmergencyContainer
)

private val VoxHighContrastLightColorScheme = lightColorScheme(
    primary = HighContrastLightOrange,
    onPrimary = PureWhite,
    primaryContainer = VoxOrangeContainer,
    onPrimaryContainer = HighContrastLightText,
    secondary = MidnightNavy,
    onSecondary = PureWhite,
    secondaryContainer = SoftBlue,
    onSecondaryContainer = HighContrastLightText,
    tertiary = OnSemanticSuccessContainer,
    onTertiary = PureWhite,
    tertiaryContainer = SemanticSuccessContainer,
    onTertiaryContainer = HighContrastLightText,
    background = HighContrastLightBg,
    onBackground = HighContrastLightText,
    surface = HighContrastLightSurface,
    onSurface = HighContrastLightText,
    surfaceVariant = SoftBlueTint,
    onSurfaceVariant = HighContrastLightMuted,
    outline = HighContrastLightOutline,
    outlineVariant = MidnightNavy,
    error = OnSemanticEmergencyContainer,
    onError = PureWhite,
    errorContainer = SemanticEmergencyContainer,
    onErrorContainer = HighContrastLightText
)

private val VoxDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF28C28),
    onPrimary = Color(0xFF111315),
    primaryContainer = Color(0xFF5A3515),
    onPrimaryContainer = Color(0xFFFCE8D2),
    secondary = Color(0xFFF4F1EB),
    onSecondary = MidnightNavyDeep,
    secondaryContainer = MidnightNavyElevated,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkSuccess,
    onTertiary = MidnightNavyDeep,
    tertiaryContainer = DarkSuccessContainer,
    onTertiaryContainer = DarkTextPrimary,
    background = MidnightNavyDeep,
    onBackground = DarkTextPrimary,
    surface = MidnightNavyCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = MidnightNavyElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = MidnightNavySoft,
    error = DarkEmergency,
    onError = DarkOnEmergency,
    errorContainer = DarkEmergencyContainer,
    onErrorContainer = DarkOnEmergencyContainer
)

private val VoxHighContrastDarkColorScheme = darkColorScheme(
    primary = HighContrastDarkOrange,
    onPrimary = MidnightNavyDeep,
    primaryContainer = DarkOrangeContainer,
    onPrimaryContainer = HighContrastDarkText,
    secondary = SoftBlue,
    onSecondary = HighContrastDarkBg,
    secondaryContainer = DarkSoftBlueContainer,
    onSecondaryContainer = HighContrastDarkText,
    tertiary = DarkSuccess,
    onTertiary = HighContrastDarkBg,
    tertiaryContainer = DarkSuccessContainer,
    onTertiaryContainer = HighContrastDarkText,
    background = HighContrastDarkBg,
    onBackground = HighContrastDarkText,
    surface = HighContrastDarkSurface,
    onSurface = HighContrastDarkText,
    surfaceVariant = MidnightNavyElevated,
    onSurfaceVariant = HighContrastDarkMuted,
    outline = HighContrastDarkOutline,
    outlineVariant = SoftBlue,
    error = DarkEmergency,
    onError = HighContrastDarkBg,
    errorContainer = DarkEmergencyContainer,
    onErrorContainer = HighContrastDarkText
)

private val LightSemanticColors = VoxSemanticColors(isDark = false, isHighContrast = false)

private val HighContrastLightSemanticColors = VoxSemanticColors(
    isDark = false,
    isHighContrast = true,
    orangeAccent = HighContrastLightOrange,
    onOrangeContainer = HighContrastLightText,
    cardBorder = HighContrastLightOutline,
    headingColor = HighContrastLightText,
    onWarningContainer = HighContrastLightText,
    onEmergencyContainer = HighContrastLightText,
    onSuccessContainer = HighContrastLightText
)

private val DarkSemanticColors = VoxSemanticColors(
    isDark = true,
    isHighContrast = false,
    orangeAccent = VoxOrange,
    orangeContainer = DarkOrangeContainer,
    onOrangeContainer = DarkOnOrangeContainer,
    orangeTint = DarkOrangeTint,
    orangeOnNavy = VoxOrangeOnNavy,
    midnightNavy = MidnightNavyCard,
    onMidnightNavy = DarkTextPrimary,
    softBlue = DarkSoftBlueContainer,
    softBlueTint = MidnightNavyElevated,
    onSoftBlue = DarkTextPrimary,
    headingColor = DarkTextPrimary,
    cardBorder = DarkOutline,
    warning = DarkWarning,
    warningContainer = DarkWarningContainer,
    onWarningContainer = DarkOnWarningContainer,
    emergency = DarkEmergency,
    emergencyContainer = DarkEmergencyContainer,
    onEmergencyContainer = DarkOnEmergencyContainer,
    success = DarkSuccess,
    successContainer = DarkSuccessContainer,
    onSuccessContainer = DarkTextPrimary
)

private val HighContrastDarkSemanticColors = DarkSemanticColors.copy(
    isHighContrast = true,
    orangeAccent = HighContrastDarkOrange,
    midnightNavy = HighContrastDarkSurface,
    onMidnightNavy = HighContrastDarkText,
    headingColor = HighContrastDarkText,
    cardBorder = HighContrastDarkOutline,
    onOrangeContainer = HighContrastDarkText,
    onWarningContainer = HighContrastDarkText,
    onEmergencyContainer = HighContrastDarkText,
    onSuccessContainer = HighContrastDarkText
)

val VoxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun VoxCareTheme(
    themeMode: VoxThemeMode = VoxThemeMode.SYSTEM,
    darkTheme: Boolean = when (themeMode) {
        VoxThemeMode.SYSTEM -> isSystemInDarkTheme()
        VoxThemeMode.LIGHT -> false
        VoxThemeMode.DARK -> true
    },
    language: VoxLanguage = VoxLanguage.ENGLISH,
    largeText: Boolean = false,
    highContrast: Boolean = false,
    reduceAnimations: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme && highContrast -> VoxHighContrastDarkColorScheme
        darkTheme -> VoxDarkColorScheme
        highContrast -> VoxHighContrastLightColorScheme
        else -> VoxLightColorScheme
    }
    val semanticColors = when {
        darkTheme && highContrast -> HighContrastDarkSemanticColors
        darkTheme -> DarkSemanticColors
        highContrast -> HighContrastLightSemanticColors
        else -> LightSemanticColors
    }
    val typography = remember(language, largeText) {
        voxTypography(language = language, largeText = largeText)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalVoxSemanticColors provides semanticColors,
        LocalReduceAnimations provides reduceAnimations
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = VoxShapes,
            content = content
        )
    }
}
