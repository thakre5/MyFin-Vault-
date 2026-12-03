package com.example.myfin.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidGraphicsColor
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private fun buildLightColorScheme() = lightColorScheme(
    primary = Primary600,
    onPrimary = Color.White,
    primaryContainer = Primary100,
    onPrimaryContainer = Primary900,
    secondary = CyanWave,
    onSecondary = Color.White,
    secondaryContainer = CyanWaveSoft,
    onSecondaryContainer = Primary900,
    tertiary = MintWave,
    onTertiary = Color.White,
    tertiaryContainer = Primary50,
    onTertiaryContainer = Primary800,
    background = CanvasLight,
    onBackground = Neutral900,
    surface = Color.White,
    onSurface = Neutral900,
    surfaceVariant = Neutral100,
    onSurfaceVariant = Neutral500,
    surfaceDim = Neutral100,
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = CanvasLight,
    surfaceContainer = CanvasLight,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Neutral100,
    inverseSurface = Neutral900,
    inverseOnSurface = Color.White,
    outline = BorderLight,
    outlineVariant = Neutral300,
    error = Error500,
    onError = Color.White,
    errorContainer = Error100,
    onErrorContainer = Error700
)

private fun buildDarkColorScheme() = darkColorScheme(
    primary = Primary500,
    onPrimary = Color.White,
    primaryContainer = Primary50,
    onPrimaryContainer = Color(0xFFF8FAFC),
    secondary = CyanWave,
    onSecondary = Color.White,
    secondaryContainer = CyanWaveSoft,
    onSecondaryContainer = Color(0xFFF8FAFC),
    tertiary = MintWave,
    onTertiary = Color(0xFF002418),
    tertiaryContainer = Success100,
    onTertiaryContainer = Success700,
    background = Color(0xFF000000),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0B0F17),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF111827),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceDim = Color(0xFF000000),
    surfaceBright = Color(0xFF1A2436),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0B0F17),
    surfaceContainer = Color(0xFF0F1725),
    surfaceContainerHigh = Color(0xFF141E30),
    surfaceContainerHighest = Color(0xFF1B273D),
    inverseSurface = Color(0xFF141E30),
    inverseOnSurface = Color(0xFFF8FAFC),
    outline = Color(0xFF1A2436),
    outlineVariant = Color(0xFF283852),
    error = Error500,
    onError = Color.White,
    errorContainer = Color(0xFF300F14),
    onErrorContainer = Color(0xFFF87171)
)

val MyfinTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Black,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    )
)

object AppShapes {
    val pill = CircleShape
    val inputField = RoundedCornerShape(26.dp)
    val multilineField = RoundedCornerShape(20.dp)
    val chip = RoundedCornerShape(14.dp)
    val panel = RoundedCornerShape(20.dp)
    val card = RoundedCornerShape(22.dp)
    val heroCard = RoundedCornerShape(26.dp)
}

val MyfinShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp)
)

@Composable
fun MyfinTheme(
    darkTheme: Boolean = AppThemeState.isPitchBlack,
    lightTheme: AppLightTheme = AppThemeState.lightTheme,
    content: @Composable () -> Unit
) {
    AppThemeState.isPitchBlack = darkTheme
    AppThemeState.lightTheme = lightTheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = AndroidGraphicsColor.TRANSPARENT
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = if (darkTheme) buildDarkColorScheme() else buildLightColorScheme(),
        typography = MyfinTypography,
        shapes = MyfinShapes,
        content = content
    )
}
