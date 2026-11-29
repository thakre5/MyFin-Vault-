package com.example.myfin.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// 1. DESIGN SYSTEM TOKENS (50 - 900 SCALE — Electric Azure & Fresh Mint Mesh)
// ============================================================================

// Primary Scale (Electric Azure Blue)
val Primary50 = Color(0xFFEAF3FF)
val Primary100 = Color(0xFFD2E7FF)
val Primary200 = Color(0xFFAAD2FF)
val Primary300 = Color(0xFF74B7FF)
val Primary400 = Color(0xFF389BFF)
val Primary500 = Color(0xFF0084FF)
val Primary600 = Color(0xFF007BFF)
val Primary700 = Color(0xFF0056D6)
val Primary800 = Color(0xFF0045B0)
val Primary900 = Color(0xFF003285)

// Signature Mesh Accents (Fresh Mint & Cyan)
val MintWave = Color(0xFF1AD986)
val MintSoft = Color(0xFFD6F9EA)
val CyanWave = Color(0xFF0EA5E9)
val CyanWaveSoft = Color(0xFFE0F4FE)

// Neutral Scale (Ice-White Canvas & Cool Slate)
val Neutral50 = Color(0xFFF4F9FF)
val Neutral100 = Color(0xFFECF4FC)
val Neutral200 = Color(0xFFE1EDF8)
val Neutral300 = Color(0xFFCBD5E1)
val Neutral400 = Color(0xFF94A3B8)
val Neutral500 = Color(0xFF64748B)
val Neutral600 = Color(0xFF475569)
val Neutral700 = Color(0xFF334155)
val Neutral800 = Color(0xFF1E293B)
val Neutral900 = Color(0xFF0F172A)

// Success Triad (Fresh Emerald)
val Success100 = Color(0xFFD6F9EA)
val Success500 = Color(0xFF10B981)
val Success700 = Color(0xFF047857)

// Warning Triad (Amber)
val Warning100 = Color(0xFFFEF3C7)
val Warning500 = Color(0xFFF59E0B)
val Warning700 = Color(0xFFB45309)

// Error Triad (Coral Red)
val Error100 = Color(0xFFFEE2E2)
val Error500 = Color(0xFFEF4444)
val Error700 = Color(0xFFB91C1C)

// ============================================================================
// 2. SEMANTIC APP ALIASES (100% Backward-Compatible Across All Screens)
// ============================================================================

val CanvasLight = Neutral50
val CardWhite = Color(0xFFFFFFFF)
val TextDark = Neutral900
val TextMuted = Neutral500
val BorderLight = Neutral200
val InputBorderLight = Color(0xFFBED3E8)

// Mapped Legacy Aliases to the Primary Electric Azure Scale
val AccentPurple = Primary600
val AccentPurpleDark = Primary800
val AccentPurpleLight = Primary50

// Semantic Status Aliases
val SoftGreen = Success500
val SoftGreenLight = Success100
val SoftGreenDark = Success700

val SoftRed = Error500
val SoftRedLight = Error100
val SoftRedDark = Error700

val SoftAmber = Warning500
val SoftAmberLight = Warning100
val SoftAmberDark = Warning700

// Secondary Asset / Wealth Accent (Azure Cyan)
val SoftTeal = CyanWave
val SoftTealLight = CyanWaveSoft

// Shared Gradients
val HeroCardGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFFFFFFF),
        Primary50
    )
)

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
