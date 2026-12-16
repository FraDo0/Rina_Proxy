package io.github.frado0.rinaproxy.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * Emerald & Obsidian dual-theme design system.
 *
 * Two tokens sets straight from the prototype:
 *  - Obsidian (dark): volcanic near-black surfaces, slate text, sky section labels.
 *  - Emerald (light): mint-alabaster background, white cards, emerald accents.
 */

// ── Obsidian (Dark) ──────────────────────────────────────────────────────────
val ObsidianBg = Color(0xFF090A0D)
val ObsidianSurface = Color(0xFF12141A)      // cards
val ObsidianWell = Color(0xFF191C24)         // inset wells / inactive pills
val ObsidianBorder = Color(0x12FFFFFF)       // 7% white
val ObsidianWellBorder = Color(0x0FFFFFFF)   // 6% white
val ObsidianText = Color(0xFFF8FAFC)
val ObsidianText2 = Color(0xFF94A3B8)
val ObsidianText3 = Color(0xFF64748B)
val ObsidianSectionLabel = Color(0xFF34D399) // emerald-400
val ObsidianAccent = Color(0xFF34D399)       // emerald-400
val ObsidianPillActiveBg = Color(0xFFF1F5F9)
val ObsidianPillActiveFg = Color(0xFF090A0D)
val ObsidianDockBg = Color(0xE60E1015)       // 85% obsidian-850
val ObsidianDanger = Color(0xFFFB7185)       // rose-400
val ObsidianError = Color(0xFFF87171)        // red-400

// ── Emerald (Light) ──────────────────────────────────────────────────────────
val EmeraldBg = Color(0xFFF3F7F5)
val EmeraldSurface = Color(0xFFFFFFFF)
val EmeraldWell = Color(0xFFEBF3EF)
val EmeraldBorder = Color(0xFFE1EBE6)
val EmeraldInk = Color(0xFF0F1F1A)
val EmeraldMuted = Color(0xFF4B635B)
val EmeraldSubtle = Color(0xFF7C938B)
val EmeraldSectionLabel = Color(0xFF047857)  // emerald-700
val EmeraldAccent = Color(0xFF059669)        // emerald-600
val EmeraldPillActiveBg = Color(0xFF059669)
val EmeraldPillActiveFg = Color(0xFFFFFFFF)
val EmeraldDockBg = Color(0xE6FFFFFF)        // 90% white
val EmeraldDanger = Color(0xFFDC2626)
val EmeraldError = Color(0xFFDC2626)

/**
 * Extended theme tokens used across the screens. Material3's ColorScheme only
 * covers part of the prototype's vocabulary (wells, pills, dock, switches),
 * so the rest travels through this CompositionLocal.
 */
@Immutable
data class RinaColors(
    val isLight: Boolean,
    val bg: Color,
    val card: Color,
    val cardBorder: Color,
    val well: Color,
    val wellBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val sectionLabel: Color,
    val accent: Color,
    val accentSoft: Color,
    // "Live / connected" state color: emerald in Emerald (light), near-white in Obsidian (dark)
    val live: Color,
    val liveSoft: Color,
    val pillActiveBg: Color,
    val pillActiveFg: Color,
    val pillInactiveBg: Color,
    val pillInactiveFg: Color,
    val pillInactiveBorder: Color,
    val iconBadgeBg: Color,
    val iconBadgeFg: Color,
    val iconBadgeBorder: Color,
    val primaryBtnBg: Color,
    val primaryBtnFg: Color,
    val danger: Color,
    val dockBg: Color,
    val dockBorder: Color,
    val divider: Color,
    // Telemetry series: Down (sky), Up (violet), Ping (emerald)
    val downColor: Color,
    val upColor: Color,
    val pingColor: Color,
    // Featherweight toggle chips
    val chipOnBg: Color,
    val chipOnFg: Color,
    val chipOnBorder: Color,
    val chipOnDot: Color,
    val chipOffBg: Color,
    val chipOffFg: Color,
    val chipOffBorder: Color,
    val chipOffDot: Color,
    // The active profile card
    val activeCardBg: Color,
    val activeCardBorder: Color,
    // The central power core
    val coreActiveBg: Color,
    val coreActiveFg: Color,
    val coreActiveBorder: Color,
    val coreIdleBg: Color,
    val coreIdleFg: Color,
    val coreIdleBorder: Color,
    // Custom switch
    val switchOffTrack: Color,
    val switchOffTrackBorder: Color,
    val switchOffThumb: Color,
    val switchOnTrackTop: Color,
    val switchOnTrackBottom: Color,
    val switchOnThumb: Color,
    val switchOnGlow: Color,
)

val ObsidianTokens = RinaColors(
    isLight = false,
    bg = ObsidianBg,
    card = ObsidianSurface,
    cardBorder = ObsidianBorder,
    well = ObsidianWell,
    wellBorder = ObsidianWellBorder,
    textPrimary = ObsidianText,
    textSecondary = ObsidianText2,
    textTertiary = ObsidianText3,
    sectionLabel = ObsidianSectionLabel,
    accent = ObsidianAccent,
    accentSoft = Color(0x2934D399),
    live = Color(0xFFF1F5F9),
    liveSoft = Color(0x1AF1F5F9),
    pillActiveBg = ObsidianPillActiveBg,
    pillActiveFg = ObsidianPillActiveFg,
    pillInactiveBg = ObsidianWell,
    pillInactiveFg = ObsidianText2,
    pillInactiveBorder = Color(0x0DFFFFFF),
    iconBadgeBg = ObsidianWell,
    iconBadgeFg = Color(0xFFE2E8F0),
    iconBadgeBorder = Color(0x14FFFFFF),
    primaryBtnBg = ObsidianPillActiveBg,
    primaryBtnFg = ObsidianPillActiveFg,
    danger = ObsidianDanger,
    dockBg = ObsidianDockBg,
    dockBorder = Color(0x1AFFFFFF),
    divider = ObsidianWellBorder,
    downColor = Color(0xFF38BDF8),   // sky-400
    upColor = Color(0xFFA78BFA),     // violet-400
    pingColor = Color(0xFF34D399),   // emerald-400
    chipOnBg = Color(0x17FFFFFF),    // white / 9%
    chipOnFg = Color(0xFFF1F5F9),    // slate-100
    chipOnBorder = Color(0x33FFFFFF), // white / 20%
    chipOnDot = Color(0xFFF1F5F9),
    chipOffBg = ObsidianSurface,
    chipOffFg = ObsidianText2,
    chipOffBorder = ObsidianBorder,
    chipOffDot = Color(0x8094A3B8),  // slate-400 / 50%
    activeCardBg = Color(0x1434D399),    // emerald-500 / 8%
    activeCardBorder = Color(0x6634D399), // emerald-400 / 40%
    coreActiveBg = Color(0xFF10B981),    // emerald-500
    coreActiveFg = Color(0xFF050608),    // obsidian-950
    coreActiveBorder = Color(0xFF34D399), // emerald-400
    coreIdleBg = ObsidianSurface,
    coreIdleFg = Color(0xFFE2E8F0),      // slate-200
    coreIdleBorder = Color(0x1AFFFFFF),   // white / 10%
    switchOffTrack = ObsidianWell,
    switchOffTrackBorder = Color(0x1AFFFFFF),
    switchOffThumb = Color(0xFF64748B),
    switchOnTrackTop = Color(0xFFF8FAFC),
    switchOnTrackBottom = Color(0xFFCBD5E1),
    switchOnThumb = Color(0xFF090A0D),
    switchOnGlow = Color(0x38F8FAFC),
)

val EmeraldTokens = RinaColors(
    isLight = true,
    bg = EmeraldBg,
    card = EmeraldSurface,
    cardBorder = EmeraldBorder,
    well = EmeraldWell,
    wellBorder = EmeraldBorder,
    textPrimary = EmeraldInk,
    textSecondary = EmeraldMuted,
    textTertiary = EmeraldSubtle,
    sectionLabel = EmeraldSectionLabel,
    accent = EmeraldAccent,
    accentSoft = Color(0x1A059669),
    live = EmeraldAccent,
    liveSoft = Color(0x1A059669),
    pillActiveBg = EmeraldPillActiveBg,
    pillActiveFg = EmeraldPillActiveFg,
    pillInactiveBg = EmeraldWell,
    pillInactiveFg = EmeraldMuted,
    pillInactiveBorder = Color.Transparent,
    iconBadgeBg = Color(0xFFECFDF5),
    iconBadgeFg = Color(0xFF047857),
    iconBadgeBorder = Color(0xCCA7F3D0),
    primaryBtnBg = EmeraldPillActiveBg,
    primaryBtnFg = EmeraldPillActiveFg,
    danger = EmeraldDanger,
    dockBg = EmeraldDockBg,
    dockBorder = EmeraldBorder,
    divider = EmeraldBorder,
    downColor = Color(0xFF0284C7),   // sky-700
    upColor = Color(0xFF7C3AED),     // violet-600
    pingColor = Color(0xFF059669),   // emerald-600
    chipOnBg = Color(0x1A059669),    // emerald-600 / 10%
    chipOnFg = Color(0xFF065F46),    // emerald-800
    chipOnBorder = Color(0x59059669), // emerald-600 / 35%
    chipOnDot = Color(0xFF059669),
    chipOffBg = EmeraldSurface,
    chipOffFg = EmeraldMuted,
    chipOffBorder = EmeraldBorder,
    chipOffDot = Color(0x8094A3B8),  // slate-400 / 50%
    activeCardBg = Color(0xE6ECFDF5),    // emerald-50 / 90%
    activeCardBorder = Color(0x80059669), // emerald-600 / 50%
    coreActiveBg = Color(0xFF059669),    // emerald-600
    coreActiveFg = Color(0xFFFFFFFF),
    coreActiveBorder = Color(0xFF10B981), // emerald-500
    coreIdleBg = EmeraldSurface,
    coreIdleFg = EmeraldInk,
    coreIdleBorder = EmeraldBorder,
    switchOffTrack = Color(0xFFDCE7E2),
    switchOffTrackBorder = Color(0xFFC8D8D1),
    switchOffThumb = Color(0xFFFFFFFF),
    switchOnTrackTop = Color(0xFF10B981),
    switchOnTrackBottom = Color(0xFF059669),
    switchOnThumb = Color(0xFFFFFFFF),
    switchOnGlow = Color(0x47059669),
)

val LocalRinaColors = staticCompositionLocalOf { ObsidianTokens }

val ObsidianColorScheme = darkColorScheme(
    primary = ObsidianAccent,
    onPrimary = Color(0xFF050608),
    primaryContainer = Color(0x2934D399),
    onPrimaryContainer = ObsidianAccent,
    secondary = ObsidianSectionLabel,
    onSecondary = Color(0xFF050608),
    secondaryContainer = ObsidianWell,
    onSecondaryContainer = ObsidianSectionLabel,
    tertiary = ObsidianSectionLabel,
    onTertiary = Color(0xFF050608),
    error = ObsidianError,
    onError = Color(0xFF0B0B0D),
    errorContainer = Color(0x33EF4444),
    onErrorContainer = Color(0xFFFCA5A5),
    background = ObsidianBg,
    onBackground = ObsidianText,
    surface = ObsidianSurface,
    onSurface = ObsidianText,
    surfaceVariant = ObsidianWell,
    onSurfaceVariant = ObsidianText2,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder,
    surfaceContainerLowest = Color(0xFF050608),
    surfaceContainerLow = Color(0xFF0E1015),
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianWell,
    surfaceContainerHighest = ObsidianWell,
    inverseSurface = Color(0xFFF1F5F9),
    inverseOnSurface = ObsidianBg,
)

val EmeraldColorScheme = lightColorScheme(
    primary = EmeraldAccent,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF065F46),
    secondary = Color(0xFF0F766E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = EmeraldWell,
    onSecondaryContainer = Color(0xFF115E59),
    tertiary = Color(0xFF0F766E),
    onTertiary = Color(0xFFFFFFFF),
    error = EmeraldError,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0x1ADC2626),
    onErrorContainer = EmeraldError,
    background = EmeraldBg,
    onBackground = EmeraldInk,
    surface = EmeraldSurface,
    onSurface = EmeraldInk,
    surfaceVariant = EmeraldWell,
    onSurfaceVariant = EmeraldMuted,
    outline = EmeraldBorder,
    outlineVariant = EmeraldBorder,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F7F5),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = EmeraldWell,
    surfaceContainerHighest = EmeraldWell,
    inverseSurface = EmeraldInk,
    inverseOnSurface = EmeraldBg,
)
