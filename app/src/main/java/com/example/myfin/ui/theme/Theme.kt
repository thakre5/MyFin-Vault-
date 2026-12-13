package com.example.myfin.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private fun buildLightColorScheme() = lightColorScheme(
    primary = Primary600,
    onPrimary = contrastOnColor(Primary600),
    primaryContainer = Primary100,
    onPrimaryContainer = Primary900,
    secondary = CyanWave,
    onSecondary = Neutral900,
    secondaryContainer = CyanWaveSoft,
    onSecondaryContainer = Primary900,
    tertiary = MintWave,
    onTertiary = contrastOnColor(MintWave),
    tertiaryContainer = Primary50,
    onTertiaryContainer = Primary800,
    background = CanvasLight,
    onBackground = Neutral900,
    surface = CardWhite,
    onSurface = Neutral900,
    surfaceVariant = Neutral100,
    onSurfaceVariant = Neutral500,
    surfaceDim = Neutral100,
    surfaceBright = CardWhite,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = CanvasLight,
    surfaceContainer = CanvasLight,
    surfaceContainerHigh = CardWhite,
    surfaceContainerHighest = Neutral100,
    inverseSurface = Neutral900,
    inverseOnSurface = Color.White,
    outline = BorderLight,
    outlineVariant = Neutral300,
    error = Error500,
    onError = contrastOnColor(Error500),
    errorContainer = Error100,
    onErrorContainer = Error700
)

private fun buildDarkColorScheme() = darkColorScheme(
    primary = Primary500,
    onPrimary = contrastOnColor(Primary500),
    primaryContainer = Primary50,
    onPrimaryContainer = TextDark,
    secondary = CyanWave,
    onSecondary = contrastOnColor(CyanWave),
    secondaryContainer = CyanWaveSoft,
    onSecondaryContainer = TextDark,
    tertiary = MintWave,
    onTertiary = contrastOnColor(MintWave),
    tertiaryContainer = Primary100,
    onTertiaryContainer = TextDark,
    background = CanvasLight,
    onBackground = TextDark,
    surface = CardWhite,
    onSurface = TextDark,
    surfaceVariant = Neutral100,
    onSurfaceVariant = TextMuted,
    surfaceDim = CanvasLight,
    surfaceBright = BorderLight,
    surfaceContainerLowest = CanvasLight,
    surfaceContainerLow = CardWhite,
    surfaceContainer = SheetSurface,
    surfaceContainerHigh = PopupSurface,
    surfaceContainerHighest = Neutral200,
    inverseSurface = PopupSurface,
    inverseOnSurface = TextDark,
    outline = BorderLight,
    outlineVariant = InputBorderLight,
    error = Error500,
    onError = contrastOnColor(Error500),
    errorContainer = Error100,
    onErrorContainer = Error700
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
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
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
        LaunchedEffect(darkTheme, view) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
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
