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
    primary = Primary600,
    onPrimary = CardWhite,
    primaryContainer = Primary100,
    onPrimaryContainer = Primary900,
    secondary = SoftTeal,
    onSecondary = CardWhite,
    secondaryContainer = SoftTealLight,
    onSecondaryContainer = Primary900,
    tertiary = MintWave,
    onTertiary = CardWhite,
    tertiaryContainer = MintSoft,
    onTertiaryContainer = Success700,
    background = Neutral50,
    onBackground = Neutral900,
    surface = CardWhite,
    onSurface = Neutral900,
    surfaceVariant = Neutral100,
    onSurfaceVariant = Neutral500,
    outline = Neutral200,
    outlineVariant = Neutral300,
    error = Error500,
    onError = CardWhite,
    errorContainer = Error100,
    onErrorContainer = Error700
)

private val DarkColorScheme = darkColorScheme(
    primary = Primary400,
    onPrimary = Neutral900,
    primaryContainer = Primary900,
    onPrimaryContainer = Primary100,
    secondary = Primary300,
    onSecondary = Neutral900,
    secondaryContainer = Neutral800,
    onSecondaryContainer = Primary100,
    tertiary = MintWave,
    onTertiary = Neutral900,
    tertiaryContainer = Success700,
    onTertiaryContainer = MintSoft,
    background = Neutral900,
    onBackground = Color.White,
    surface = Neutral800,
    onSurface = Color.White,
    surfaceVariant = Neutral700,
    onSurfaceVariant = Neutral300,
    outline = Neutral700,
    outlineVariant = Neutral600,
    error = Error500,
    onError = Color.White,
    errorContainer = Error700,
    onErrorContainer = Error100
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
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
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
