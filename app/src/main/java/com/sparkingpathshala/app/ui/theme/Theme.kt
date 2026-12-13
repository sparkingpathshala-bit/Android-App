package com.sparkingpathshala.app.ui.theme

import android.app.Activity
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.view.WindowCompat

// Sparking Pathshala unified Material 3 brand palette
val SurfaceCanvasLight = Color(0xFFF8FAFC)
val SurfaceCardLight = Color(0xFFFFFFFF)
val SurfaceSubtleLight = Color(0xFFF1F5F9)
val BorderSubtleLight = Color(0xFFE2E8F0)
val BorderFocusLight = Color(0xFFA91D3A)

val BrandPrimary = Color(0xFFA91D3A)
val BrandPrimaryDarkMode = Color(0xFFE11D48)
val BrandPrimaryDark = Color(0xFF3B0F1D)
val BrandPrimaryContainer = Color(0xFFFFF1F2)

val StatusSuccess = Color(0xFF059669)
val StatusSuccessDark = Color(0xFF34D399)
val StatusSuccessBg = Color(0xFFECFDF5)
val StatusWarning = Color(0xFFB45309)
val StatusWarningDark = Color(0xFFFBBF24)
val BrandAccent = Color(0xFFD97706)
val BrandAccentDarkMode = Color(0xFFF59E0B)
val BrandAccentBg = Color(0xFFFEF3C7)
val StatusError = Color(0xFFDC2626)
val StatusErrorDark = Color(0xFFF87171)
val StatusErrorBg = Color(0xFFFEF2F2)
val AccentIndigo = Color(0xFF6366F1)
val AccentIndigoBg = Color(0xFFEEF2FF)

// Dark surface palette
val SurfaceCanvasDark = Color(0xFF0B1120)
val SurfaceSubtleDark = Color(0xFF1A2438)
val SurfaceCardDark = Color(0xFF131C2E)
val BorderSubtleDark = Color(0xFF233047)

// Screen background gradients
val BackgroundGradientLight = Brush.verticalGradient(
    colors = listOf(SurfaceCanvasLight, BrandPrimaryContainer)
)
val BackgroundGradientDark = Brush.verticalGradient(
    colors = listOf(SurfaceCanvasDark, SurfaceCardDark)
)

// Institutional header branding (Home hero & Drawer header only)
val BrandCrimson = Color(0xFF881337)
val BrandRuby = Color(0xFFA91D3A)

val BrandGradient = Brush.horizontalGradient(
    colors = listOf(BrandCrimson, BrandRuby, Color(0xFFBE123C))
)

enum class SemanticTone {
    PRIMARY, SUCCESS, WARNING, ERROR, INFO
}

data class SemanticSurfaceColors(
    val container: Color,
    val border: Color,
    val content: Color
)

@Composable
fun semanticSurfaceColors(tone: SemanticTone): SemanticSurfaceColors {
    val isDark = LocalThemeIsDark.current
    return when (tone) {
        SemanticTone.PRIMARY -> if (isDark) {
            SemanticSurfaceColors(
                container = BrandPrimaryDarkMode.copy(alpha = 0.14f),
                border = BrandPrimaryDarkMode.copy(alpha = 0.30f),
                content = Color(0xFFFDA4AF)
            )
        } else {
            SemanticSurfaceColors(
                container = BrandPrimaryContainer,
                border = BrandPrimary.copy(alpha = 0.25f),
                content = BrandPrimary
            )
        }
        SemanticTone.SUCCESS -> if (isDark) {
            SemanticSurfaceColors(
                container = Color(0xFF10B981).copy(alpha = 0.14f),
                border = Color(0xFF10B981).copy(alpha = 0.30f),
                content = StatusSuccessDark
            )
        } else {
            SemanticSurfaceColors(
                container = StatusSuccessBg,
                border = StatusSuccess.copy(alpha = 0.30f),
                content = StatusSuccess
            )
        }
        SemanticTone.WARNING -> if (isDark) {
            SemanticSurfaceColors(
                container = Color(0xFFF59E0B).copy(alpha = 0.14f),
                border = Color(0xFFF59E0B).copy(alpha = 0.30f),
                content = StatusWarningDark
            )
        } else {
            SemanticSurfaceColors(
                container = BrandAccentBg,
                border = BrandAccent.copy(alpha = 0.45f),
                content = StatusWarning
            )
        }
        SemanticTone.ERROR -> if (isDark) {
            SemanticSurfaceColors(
                container = Color(0xFFEF4444).copy(alpha = 0.14f),
                border = Color(0xFFEF4444).copy(alpha = 0.30f),
                content = StatusErrorDark
            )
        } else {
            SemanticSurfaceColors(
                container = StatusErrorBg,
                border = StatusError.copy(alpha = 0.35f),
                content = StatusError
            )
        }
        SemanticTone.INFO -> if (isDark) {
            SemanticSurfaceColors(
                container = AccentIndigo.copy(alpha = 0.16f),
                border = AccentIndigo.copy(alpha = 0.32f),
                content = Color(0xFFA5B4FC)
            )
        } else {
            SemanticSurfaceColors(
                container = AccentIndigoBg,
                border = AccentIndigo.copy(alpha = 0.30f),
                content = AccentIndigo
            )
        }
    }
}

enum class ThemeMode(val storageValue: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        private const val PREF_KEY = "theme_mode"

        fun fromStorage(raw: String?): ThemeMode =
            entries.firstOrNull { it.storageValue.equals(raw, ignoreCase = true) } ?: SYSTEM

        fun readFromPrefs(prefs: SharedPreferences): ThemeMode =
            fromStorage(prefs.getString(PREF_KEY, SYSTEM.storageValue))

        fun saveToPrefs(prefs: SharedPreferences, mode: ThemeMode) {
            prefs.edit { putString(PREF_KEY, mode.storageValue) }
        }
    }
}

private val LightColorScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = BrandPrimaryContainer,
    onPrimaryContainer = BrandPrimary,
    secondary = BrandAccent,
    onSecondary = Color.White,
    secondaryContainer = BrandAccentBg,
    onSecondaryContainer = StatusWarning,
    tertiary = StatusSuccess,
    onTertiary = Color.White,
    background = SurfaceCanvasLight,
    onBackground = Color(0xFF0F172A),
    surface = SurfaceCardLight,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = SurfaceSubtleLight,
    onSurfaceVariant = Color(0xFF475569),
    outline = BorderSubtleLight,
    outlineVariant = BorderSubtleLight,
    error = StatusError,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandPrimaryDarkMode,
    onPrimary = Color.White,
    primaryContainer = BrandPrimaryDark,
    onPrimaryContainer = Color(0xFFFFE4E6),
    secondary = BrandAccentDarkMode,
    onSecondary = Color(0xFF451A03),
    secondaryContainer = Color(0xFF451A03),
    onSecondaryContainer = BrandAccentBg,
    tertiary = StatusSuccessDark,
    onTertiary = Color(0xFF022C22),
    background = SurfaceCanvasDark,
    onBackground = Color(0xFFF8FAFC),
    surface = SurfaceCardDark,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = SurfaceSubtleDark,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = BorderSubtleDark,
    outlineVariant = BorderSubtleDark,
    error = StatusErrorDark,
    onError = Color.White
)

val LocalThemeIsDark = compositionLocalOf { false }

val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.15.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.5.sp
    )
)

val Shapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SparkingPathshalaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useLightStatusBarIcons: Boolean = darkTheme,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(activity.window, view)
            insetsController.isAppearanceLightStatusBars = !useLightStatusBarIcons
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalThemeIsDark provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
