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

// Sparking Pathshala design palette
val SurfaceCanvasLight = Color(0xFFF8FAFC)
val SurfaceCardLight = Color(0xFFFFFFFF)
val SurfaceSubtleLight = Color(0xFFF1F5F9)
val BorderSubtleLight = Color(0xFFE2E8F0)
val BorderFocusLight = Color(0xFF2563EB)

val BrandPrimary = Color(0xFF2563EB)
val BrandPrimaryDark = Color(0xFF1E3A8A)
val BrandPrimaryContainer = Color(0xFFEFF6FF)

val StatusSuccess = Color(0xFF10B981)
val StatusSuccessBg = Color(0xFFECFDF5)
val BrandAccent = Color(0xFFF59E0B)
val BrandAccentBg = Color(0xFFFEF3C7)
val StatusError = Color(0xFFEF4444)
val StatusErrorBg = Color(0xFFFEF2F2)
val AccentIndigo = Color(0xFF6366F1)
val AccentIndigoBg = Color(0xFFEEF2FF)

// Dark surface palette
val SurfaceCanvasDark = Color(0xFF090D16)
val SurfaceSubtleDark = Color(0xFF0F172A)
val SurfaceCardDark = Color(0xFF111827)

// Screen background gradients
val BackgroundGradientLight = Brush.verticalGradient(
    colors = listOf(SurfaceCanvasLight, BrandPrimaryContainer)
)
val BackgroundGradientDark = Brush.verticalGradient(
    colors = listOf(SurfaceCanvasDark, SurfaceSubtleDark)
)

// Institutional header branding
val BrandCrimson = Color(0xFF881337)
val BrandRuby = Color(0xFF9F1239)

val BrandGradient = Brush.horizontalGradient(
    colors = listOf(BrandCrimson, BrandRuby, Color(0xFFBE123C))
)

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
    onPrimaryContainer = Color(0xFF1E40AF),
    secondary = BrandAccent,
    onSecondary = Color.White,
    secondaryContainer = BrandAccentBg,
    onSecondaryContainer = Color(0xFF92400E),
    tertiary = StatusSuccess,
    onTertiary = Color.White,
    background = SurfaceCanvasLight,
    onBackground = SurfaceSubtleDark,
    surface = SurfaceCardLight,
    onSurface = SurfaceSubtleDark,
    surfaceVariant = SurfaceSubtleLight,
    onSurfaceVariant = Color(0xFF475569),
    outline = BorderSubtleLight,
    outlineVariant = Color(0xFFCBD5E1),
    error = StatusError,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = SurfaceSubtleDark,
    primaryContainer = BrandPrimaryDark,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF451A03),
    secondaryContainer = Color(0xFF78350F),
    onSecondaryContainer = BrandAccentBg,
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    background = SurfaceCanvasDark,
    onBackground = SurfaceCanvasLight,
    surface = SurfaceCardDark,
    onSurface = SurfaceSubtleLight,
    surfaceVariant = Color(0xFF1F2937),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF374151),
    outlineVariant = Color(0xFF1F2937),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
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
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(activity.window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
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
