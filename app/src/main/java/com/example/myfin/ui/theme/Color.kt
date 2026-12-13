package com.example.myfin.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class AppLightTheme(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val swatchColors: List<Color>
) {
    CRIMSON_ROSE(
        id = "crimson_rose",
        displayName = "Crimson Rose",
        subtitle = "Ruby Wine & Blush",
        swatchColors = listOf(
            Color(0xFF2B0710), Color(0xFF5C0F21), Color(0xFF921733),
            Color(0xFFC82A4C), Color(0xFFE4677F), Color(0xFFF2A9B7), Color(0xFFFCE3E8)
        )
    ),
    EMERALD_PINE(
        id = "emerald_pine",
        displayName = "Emerald Pine",
        subtitle = "Deep Forest & Mint",
        swatchColors = listOf(
            Color(0xFF06241A), Color(0xFF0A4430), Color(0xFF0F6B4A),
            Color(0xFF159C6B), Color(0xFF43C495), Color(0xFF8FE0C0), Color(0xFFDEF6EB)
        )
    ),
    ROYAL_VIOLET(
        id = "royal_violet",
        displayName = "Royal Violet",
        subtitle = "Indigo & Lavender",
        swatchColors = listOf(
            Color(0xFF34117E), Color(0xFF491AB1), Color(0xFF6631DB),
            Color(0xFF7B45F0), Color(0xFFA981FF), Color(0xFFB796FE), Color(0xFFD0BCFC)
        )
    );

    companion object {
        fun fromId(id: String?): AppLightTheme =
            entries.firstOrNull { it.id == id } ?: ROYAL_VIOLET
    }
}

private data class LightPaletteSpec(
    val p50: Color,
    val p100: Color,
    val p200: Color,
    val p300: Color,
    val p400: Color,
    val p500: Color,
    val p600: Color,
    val p700: Color,
    val p800: Color,
    val p900: Color,
    val darkP50: Color,
    val darkP100: Color,
    val darkP200: Color,
    val darkTextOnSoft: Color,
    val waveSecondary: Color,
    val waveCyan: Color,
    val waveSoftLight: Color,
    val waveSoftDark: Color,
    val waveOverlayTint: Color,
    val waveAccentStops: List<Color>,
    val canvasLight: Color,
    val surfaceSubtleLight: Color,
    val borderLight: Color,
    val borderStrongLight: Color,
    val inputBorderLight: Color,
    val rimBorderLight: Color
)

private val PaletteSpecs = mapOf(
    AppLightTheme.CRIMSON_ROSE to LightPaletteSpec(
        p50 = Color(0xFFFCE3E8),
        p100 = Color(0xFFF7C7D1),
        p200 = Color(0xFFF2A9B7),
        p300 = Color(0xFFE4677F),
        p400 = Color(0xFFD84563),
        p500 = Color(0xFFC82A4C),
        p600 = Color(0xFFAD203F),
        p700 = Color(0xFF921733),
        p800 = Color(0xFF5C0F21),
        p900 = Color(0xFF2B0710),
        darkP50 = Color(0xFF2B0710),
        darkP100 = Color(0xFF420B18),
        darkP200 = Color(0xFF5C0F21),
        darkTextOnSoft = Color(0xFFF2A9B7),
        waveSecondary = Color(0xFFE4677F),
        waveCyan = Color(0xFFF2A9B7),
        waveSoftLight = Color(0xFFFCE3E8),
        waveSoftDark = Color(0xFF2B0710),
        waveOverlayTint = Color(0xFF5C0F21),
        waveAccentStops = listOf(Color(0xFFE4677F), Color(0xFFF2A9B7), Color(0xFFC82A4C)),
        canvasLight = Color(0xFFFFF8F9),
        surfaceSubtleLight = Color(0xFFFCE3E8),
        borderLight = Color(0xFFF4CFD7),
        borderStrongLight = Color(0xFFE5B3BE),
        inputBorderLight = Color(0xFFECA7B6),
        rimBorderLight = Color(0xFFF2A9B7)
    ),
    AppLightTheme.EMERALD_PINE to LightPaletteSpec(
        p50 = Color(0xFFDEF6EB),
        p100 = Color(0xFFB7EAD3),
        p200 = Color(0xFF9EE6CA),
        p300 = Color(0xFF66D4AC),
        p400 = Color(0xFF43C495),
        p500 = Color(0xFF159C6B),
        p600 = Color(0xFF0F7E56),
        p700 = Color(0xFF0A6041),
        p800 = Color(0xFF0A4430),
        p900 = Color(0xFF06241A),
        darkP50 = Color(0xFF06241A),
        darkP100 = Color(0xFF0A4430),
        darkP200 = Color(0xFF0F6B4A),
        darkTextOnSoft = Color(0xFF8FE0C0),
        waveSecondary = Color(0xFF43C495),
        waveCyan = Color(0xFF8FE0C0),
        waveSoftLight = Color(0xFFE4F9F0),
        waveSoftDark = Color(0xFF06241A),
        waveOverlayTint = Color(0xFF06241A),
        waveAccentStops = listOf(Color(0xFF43C495), Color(0xFF8FE0C0), Color(0xFF159C6B)),
        canvasLight = Color(0xFFF4FCF8),
        surfaceSubtleLight = Color(0xFFDEF6EB),
        borderLight = Color(0xFFC5EBDA),
        borderStrongLight = Color(0xFF9FD9C1),
        inputBorderLight = Color(0xFF8FE0C0),
        rimBorderLight = Color(0xFFB3E6CF)
    ),
    AppLightTheme.ROYAL_VIOLET to LightPaletteSpec(
        p50 = Color(0xFFEDE4FE),
        p100 = Color(0xFFD0BCFC),
        p200 = Color(0xFFC0A2FE),
        p300 = Color(0xFF9F75FA),
        p400 = Color(0xFFA981FF),
        p500 = Color(0xFF7B45F0),
        p600 = Color(0xFF6631DB),
        p700 = Color(0xFF491AB1),
        p800 = Color(0xFF3E1894),
        p900 = Color(0xFF280D68),
        darkP50 = Color(0xFF1D0B47),
        darkP100 = Color(0xFF34117E),
        darkP200 = Color(0xFF491AB1),
        darkTextOnSoft = Color(0xFFD0BCFC),
        waveSecondary = Color(0xFFA981FF),
        waveCyan = Color(0xFFB796FE),
        waveSoftLight = Color(0xFFF0EAFF),
        waveSoftDark = Color(0xFF34117E),
        waveOverlayTint = Color(0xFF34117E),
        waveAccentStops = listOf(Color(0xFFA981FF), Color(0xFFD0BCFC), Color(0xFF7B45F0)),
        canvasLight = Color(0xFFF8F5FF),
        surfaceSubtleLight = Color(0xFFEDE4FE),
        borderLight = Color(0xFFD8C8FD),
        borderStrongLight = Color(0xFFB796FE),
        inputBorderLight = Color(0xFFB796FE),
        rimBorderLight = Color(0xFFD0BCFC)
    )
)

// Global reactive theme state (driven synchronously by MyfinTheme & BudgetViewModel)
object AppThemeState {
    var isPitchBlack by mutableStateOf(false)
    var lightTheme by mutableStateOf(AppLightTheme.ROYAL_VIOLET)
}

private val activeSpec: LightPaletteSpec
    get() = PaletteSpecs[AppThemeState.lightTheme] ?: PaletteSpecs.getValue(AppLightTheme.ROYAL_VIOLET)

// ============================================================================
// 1. DESIGN SYSTEM TOKENS (50 - 900 SCALE — Dynamic Light Palettes + AMOLED)
// ============================================================================

val Primary50: Color
    get() = if (AppThemeState.isPitchBlack) activeSpec.darkP50 else activeSpec.p50
val Primary100: Color
    get() = if (AppThemeState.isPitchBlack) activeSpec.darkP100 else activeSpec.p100
val Primary200: Color
    get() = if (AppThemeState.isPitchBlack) activeSpec.darkP200 else activeSpec.p200
val Primary300: Color
    get() = activeSpec.p300
val Primary400: Color
    get() = activeSpec.p400
val Primary500: Color
    get() = activeSpec.p500
val Primary600: Color
    get() = activeSpec.p600
val Primary700: Color
    get() = activeSpec.p700
val Primary800: Color
    get() = activeSpec.p800
val Primary900: Color
    get() = activeSpec.p900

// Signature Mesh Accents
val MintWave: Color
    get() = activeSpec.waveSecondary
val MintSoft: Color
    get() = Success100
val CyanWave: Color
    get() = activeSpec.waveCyan
val CyanWaveSoft: Color
    get() = if (AppThemeState.isPitchBlack) activeSpec.waveSoftDark else activeSpec.waveSoftLight
val WaveAccentColors: List<Color>
    get() = activeSpec.waveAccentStops
val WaveOverlayColor: Color
    get() = activeSpec.waveOverlayTint

// Neutral Scale (Tinted Ice-White Canvas / Pitch Black AMOLED + Cool Slate)
val Neutral50: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF000000) else activeSpec.canvasLight
val Neutral100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF111827) else activeSpec.surfaceSubtleLight
val Neutral200: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF1A2436) else activeSpec.borderLight
val Neutral300: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF2B3950) else activeSpec.borderStrongLight
val Neutral400 = Color(0xFF94A3B8)
val Neutral500 = Color(0xFF64748B)
val Neutral600 = Color(0xFF475569)
val Neutral700 = Color(0xFF334155)
val Neutral800 = Color(0xFF1E293B)
val Neutral900 = Color(0xFF0F172A)

// Success Triad (Vibrant Emerald Green — 100/500/700 + AMOLED)
val Success100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF0A2E1A) else Color(0xFFD9F9E6)
val Success500: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF28B86A) else Color(0xFF1E9E5A)
val Success700: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF4ADE80) else Color(0xFF146B3C)

// Warning Triad (Rich Golden Amber — 100/500/700 + AMOLED)
val Warning100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF2E1E05) else Color(0xFFFEF3C7)
val Warning500: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFFFBBF24) else Color(0xFFF59E0B)
val Warning700: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFFFCD34D) else Color(0xFFB45309)

// Error Triad (Vibrant Crimson Red — 100/500/700 + AMOLED)
val Error100: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF330F11) else Color(0xFFFEE2E2)
val Error500: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFFEF4444) else Color(0xFFE03131)
val Error700: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFFFF7B72) else Color(0xFFB71C1C)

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
    get() = if (AppThemeState.isPitchBlack) Color(0xFF2B3E5E) else activeSpec.rimBorderLight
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
    get() = if (AppThemeState.isPitchBlack) Color(0xFF283852) else activeSpec.inputBorderLight
val PrimaryTextOnSoft: Color
    get() = if (AppThemeState.isPitchBlack) activeSpec.darkTextOnSoft else activeSpec.p700

/**
 * Contrast-safe primary accent for icons, links, borders, and highlights on any card/sheet surface.
 * Resolves to a vibrant mid-light tone on AMOLED black and deep primary on light surfaces.
 */
val PrimaryAccent: Color
    get() = if (AppThemeState.isPitchBlack) activeSpec.p400 else activeSpec.p600

/**
 * Contrast-safe subtle secondary copy color for dark Hero gradient cards.
 */
val HeroSubtextColor: Color = Color(0xFFF8FAFC).copy(alpha = 0.78f)
val HeroSuccessText: Color = Color(0xFF6EE7B7)
val HeroWarningText: Color = Color(0xFFFDE68A)
val HeroErrorText: Color = Color(0xFFFCA5A5)

/**
 * Returns dark or white ink to maintain WCAG-compliant contrast against an arbitrary container color
 * using linearized sRGB relative luminance.
 */
fun contrastOnColor(background: Color): Color {
    fun linearize(channel: Float): Float =
        if (channel <= 0.03928f) channel / 12.92f else Math.pow(((channel + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    val luminance = 0.2126f * linearize(background.red) +
        0.7152f * linearize(background.green) +
        0.0722f * linearize(background.blue)
    return if (luminance > 0.18f) Color(0xFF0F172A) else Color.White
}

// Mapped Legacy Aliases to Active Primary Scale
val AccentPurple: Color
    get() = PrimaryAccent
val AccentPurpleDark: Color
    get() = Primary800
val AccentPurpleLight: Color
    get() = Primary50

// Semantic Status Aliases
val SoftGreen: Color
    get() = Success500
val SoftGreenLight: Color
    get() = Success100
val SoftGreenDark: Color
    get() = Success700

val SoftRed: Color
    get() = Error500
val SoftRedLight: Color
    get() = Error100
val SoftRedDark: Color
    get() = Error700

val SoftAmber: Color
    get() = Warning500
val SoftAmberLight: Color
    get() = Warning100
val SoftAmberDark: Color
    get() = Warning700

// Semantic Asset / Investment Accent (Ocean Cyan — stays distinct from Crimson/Emerald/Violet palettes)
val SoftTeal: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF22D3EE) else Color(0xFF0891B2)
val SoftTealLight: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF08273D) else Color(0xFFCFFAFE)
val SoftTealTextOnSoft: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF67E8F9) else Color(0xFF0E7490)

// Semantic Internal Transfer Accent (Royal Cobalt/Indigo — stays distinct from Expense Red & Income Green)
val TransferAccent: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF818CF8) else Color(0xFF4F46E5)
val TransferSoft: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFF1E1B4B) else Color(0xFFE0E7FF)
val TransferTextOnSoft: Color
    get() = if (AppThemeState.isPitchBlack) Color(0xFFA5B4FC) else Color(0xFF4338CA)

// Shared Dynamic Gradients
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
                Primary50
            )
        )
    }

val PrimaryHeroGradient: Brush
    get() = Brush.linearGradient(
        colors = listOf(
            Primary500,
            Primary700
        )
    )

val MidnightHeroGradient: Brush
    get() = if (AppThemeState.isPitchBlack) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF0E1624),
                activeSpec.darkP100
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Neutral900,
                Primary900
            )
        )
    }

val AzurePillGradient: Brush
    get() = Brush.horizontalGradient(
        colors = listOf(
            Primary500,
            Primary700
        )
    )

val AzureMintHeroGradient: Brush
    get() = Brush.linearGradient(
        colors = listOf(
            Primary500,
            CyanWave,
            MintWave
        )
    )
