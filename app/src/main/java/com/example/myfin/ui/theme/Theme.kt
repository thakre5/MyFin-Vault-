package com.example.myfin.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidGraphicsColor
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

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF007BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2E7FF),
    onPrimaryContainer = Color(0xFF003285),
    secondary = CyanWave,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F4FE),
    onSecondaryContainer = Color(0xFF003285),
    tertiary = MintWave,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6F9EA),
    onTertiaryContainer = Color(0xFF047857),
    background = Color(0xFFF4F9FF),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFECF4FC),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFE1EDF8),
    outlineVariant = Color(0xFFCBD5E1),
    error = Error500,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFFB91C1C)
)

private val DarkColorScheme = darkColorScheme(
    primary = Primary500,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0B2242),
    onPrimaryContainer = Color(0xFFD2E7FF),
    secondary = CyanWave,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF08273D),
    onSecondaryContainer = Color(0xFFD2E7FF),
    tertiary = MintWave,
    onTertiary = Color(0xFF002418),
    tertiaryContainer = Color(0xFF072C20),
    onTertiaryContainer = Color(0xFF34D399),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0B0F17),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF111827),
    onSurfaceVariant = Color(0xFF94A3B8),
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

val MyfinShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun MyfinTheme(
    darkTheme: Boolean = AppThemeState.isPitchBlack,
    content: @Composable () -> Unit
) {
    AppThemeState.isPitchBlack = darkTheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = AndroidGraphicsColor.TRANSPARENT
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = MyfinTypography,
        shapes = MyfinShapes,
        content = content
    )
}
