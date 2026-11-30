package com.example.myfin.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Global reactive theme state (driven synchronously by MyfinTheme & BudgetViewModel)
object AppThemeState {
    var isPitchBlack by mutableStateOf(false)
}

// ============================================================================
// 1. DESIGN SYSTEM TOKENS (50 - 900 SCALE — Electric Azure & Fresh Mint Mesh)
// ============================================================================

// Primary Scale (Electric Azure Blue)
val Primary50: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF0B2242) else Color(0xFFEAF3FF)
val Primary100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF112F59) else Color(0xFFD2E7FF)
val Primary200: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF1C4378) else Color(0xFFAAD2FF)
val Primary300 = Color(0xFF74B7FF)
val Primary400 = Color(0xFF389BFF)
val Primary500 = Color(0xFF0084FF)
val Primary600 = Color(0xFF007BFF)
val Primary700 = Color(0xFF0056D6)
val Primary800 = Color(0xFF0045B0)
val Primary900 = Color(0xFF003285)

// Signature Mesh Accents (Fresh Mint & Cyan)
val MintWave = Color(0xFF1AD986)
val MintSoft: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF072C20) else Color(0xFFD6F9EA)
val CyanWave = Color(0xFF0EA5E9)
val CyanWaveSoft: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF08273D) else Color(0xFFE0F4FE)

// Neutral Scale (Ice-White Canvas / Pitch Black AMOLED + Cool Slate)
val Neutral50: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF000000) else Color(0xFFF4F9FF)
val Neutral100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF111827) else Color(0xFFECF4FC)
val Neutral200: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF1A2436) else Color(0xFFE1EDF8)
val Neutral300: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF2B3950) else Color(0xFFCBD5E1)
val Neutral400 = Color(0xFF94A3B8)
val Neutral500 = Color(0xFF64748B)
val Neutral600 = Color(0xFF475569)
val Neutral700 = Color(0xFF334155)
val Neutral800 = Color(0xFF1E293B)
val Neutral900 = Color(0xFF0F172A)

// Success Triad (Fresh Emerald)
val Success100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF072C20) else Color(0xFFD6F9EA)
val Success500 = Color(0xFF10B981)
val Success700: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF34D399) else Color(0xFF047857)

// Warning Triad (Amber)
val Warning100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF2B1C06) else Color(0xFFFEF3C7)
val Warning500 = Color(0xFFF59E0B)
val Warning700: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFFFBBF24) else Color(0xFFB45309)

// Error Triad (Coral Red)
val Error100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF300F14) else Color(0xFFFEE2E2)
val Error500 = Color(0xFFEF4444)
val Error700: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFFF87171) else Color(0xFFB91C1C)

// ============================================================================
// 2. SEMANTIC APP ALIASES (Theme-Aware Across All Screens)
// ============================================================================

val CanvasLight: Color
    get() = Neutral50
val CardWhite: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF0B0F17) else Color(0xFFFFFFFF)
val SheetSurface: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF101827) else Color(0xFFFFFFFF)
val PopupSurface: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF141E30) else Color(0xFFFFFFFF)
val LedgerCockpitSurface: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF0C1629) else Neutral900
val LedgerSheetSurface: Color
    get() = CanvasLight
val ModalRimBorder: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF2B3E5E) else Color(0xFFD5E3F2)
val ModalScrimColor: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF060C18).copy(alpha = 0.78f) else Neutral900.copy(alpha = 0.40f)
val SheetDragHandleColor: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF566B8C) else Neutral300
val TextDark: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFFF8FAFC) else Neutral900
val TextMuted: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF94A3B8) else Neutral500
val BorderLight: Color
    get() = Neutral200
val InputBorderLight: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF283852) else Color(0xFFBED3E8)
val PrimaryTextOnSoft: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF60B2FF) else Primary700

// Mapped Legacy Aliases to the Primary Electric Azure Scale
val AccentPurple = Primary600
val AccentPurpleDark = Primary800
val AccentPurpleLight: Color
    get() = Primary50

// Semantic Status Aliases
val SoftGreen = Success500
val SoftGreenLight: Color
    get() = Success100
val SoftGreenDark: Color
    get() = Success700

val SoftRed = Error500
val SoftRedLight: Color
    get() = Error100
val SoftRedDark: Color
    get() = Error700

val SoftAmber = Warning500
val SoftAmberLight: Color
    get() = Warning100
val SoftAmberDark: Color
    get() = Warning700

// Secondary Asset / Wealth Accent (Azure Cyan)
val SoftTeal = CyanWave
val SoftTealLight: Color
    get() = CyanWaveSoft

// Shared Gradients
val HeroCardGradient: Brush
    get() = if (AppThemeState.isPitchBlack) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0E1624),
                Color(0xFF080D16)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFFFF),
                Color(0xFFEAF3FF)
            )
        )
    }

val PrimaryHeroGradient = Brush.linearGradient(
    colors = listOf(
        Primary500,
        Primary700
    )
)

val MidnightHeroGradient = Brush.linearGradient(
    colors = listOf(
        Neutral900,
        Primary900
    )
)

val AzurePillGradient = Brush.horizontalGradient(
    colors = listOf(
        Primary500,
        Primary700
    )
)

val AzureMintHeroGradient = Brush.linearGradient(
    colors = listOf(
        Primary500,
        CyanWave,
        MintWave
    )
)
