package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Deep White, Cobalt Blue & Obsidian Black brand tokens
val BrandCobaltDark = Color(0xFF2563EB)
val BrandElectricBlueDark = Color(0xFF60A5FA)
val BrandCobaltLight = Color(0xFF1D4ED8)
val BrandDeepNavyLight = Color(0xFF0A1020)

val BrandSuccessDark = Color(0xFF10B981)
val BrandSuccessLight = Color(0xFF059669)
val BrandDangerDark = Color(0xFFEF4444)
val BrandDangerLight = Color(0xFFDC2626)
val BrandOrangeDark = Color(0xFFF59E0B)
val BrandOrangeLight = Color(0xFFD97706)

@Immutable
data class EmePalette(
    val isDark: Boolean,
    val bgBase: Color,
    val bgBaseAlt: Color,
    val bgOrbPrimary: Color,
    val bgOrbSecondary: Color,
    val bgOrbTertiary: Color,
    val glassSurface: Color,
    val glassSurfaceHigh: Color,
    val glassSurfaceElevated: Color,
    val glassSurfaceInner: Color,
    val glassSheenTop: Color,
    val glassSheenBottom: Color,
    val glassRimTop: Color,
    val glassRimBottom: Color,
    val glassBarBgTop: Color,
    val glassBarBgBottom: Color,
    val glassBarPill: Color,
    val glassBarShadow: Color,
    val hairline: Color,
    val segmentTrack: Color,
    val segmentActive: Color,
    val primary: Color,
    val primaryBright: Color,
    val primaryContainer: Color,
    val primaryBorder: Color,
    val onPrimary: Color,
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val amber: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textDisabled: Color,
    val switchTrackOff: Color,
    val badgePillBg: Color,
    val fabContainer: Color,
    val fabContent: Color,
    val dialogContainer: Color,
    val shadowAmbient: Color
)

/**
 * Tungi — Deep Obsidian Black + Luminous Cobalt-Cyan Blue + Pure Crisp White.
 */
val DarkEmePalette = EmePalette(
    isDark = true,
    bgBase = Color(0xFF04060D),
    bgBaseAlt = Color(0xFF080E1E),
    bgOrbPrimary = Color(0xFF2563EB).copy(alpha = 0.34f),
    bgOrbSecondary = Color(0xFF38BDF8).copy(alpha = 0.16f),
    bgOrbTertiary = Color(0xFF6366F1).copy(alpha = 0.18f),
    glassSurface = Color(0xFF0B1222).copy(alpha = 0.78f),
    glassSurfaceHigh = Color(0xFF121D35).copy(alpha = 0.86f),
    glassSurfaceElevated = Color(0xFF162442).copy(alpha = 0.92f),
    glassSurfaceInner = Color(0xFF060A14).copy(alpha = 0.84f),
    glassSheenTop = Color.White.copy(alpha = 0.12f),
    glassSheenBottom = Color(0xFF3B82F6).copy(alpha = 0.05f),
    glassRimTop = Color.White.copy(alpha = 0.34f),
    glassRimBottom = Color(0xFF60A5FA).copy(alpha = 0.24f),
    glassBarBgTop = Color(0xFF111C34).copy(alpha = 0.72f),
    glassBarBgBottom = Color(0xFF060A14).copy(alpha = 0.86f),
    glassBarPill = Color(0xFF3B82F6).copy(alpha = 0.26f),
    glassBarShadow = Color(0xFF000000).copy(alpha = 0.78f),
    hairline = Color.White.copy(alpha = 0.11f),
    segmentTrack = Color(0xFF060B15).copy(alpha = 0.86f),
    segmentActive = Color(0xFF2563EB).copy(alpha = 0.92f),
    primary = BrandCobaltDark,
    primaryBright = Color(0xFF60A5FA),
    primaryContainer = Color(0xFF0F2659).copy(alpha = 0.92f),
    primaryBorder = Color(0xFF60A5FA),
    onPrimary = Color(0xFFFFFFFF),
    success = BrandSuccessDark,
    successSoft = Color(0xFF06281E),
    danger = BrandDangerDark,
    dangerSoft = Color(0xFF361214),
    warning = BrandOrangeDark,
    warningSoft = Color(0xFF332006),
    amber = Color(0xFFFBBF24),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFA0AEC0),
    textTertiary = Color(0xFF64748B),
    textDisabled = Color(0xFF475569),
    switchTrackOff = Color(0xFF1B2436),
    badgePillBg = Color(0xFF111E38).copy(alpha = 0.90f),
    fabContainer = Color(0xFF1D4ED8),
    fabContent = Color(0xFFFFFFFF),
    dialogContainer = Color(0xFF0B1325),
    shadowAmbient = Color(0xFF000000).copy(alpha = 0.58f)
)

/**
 * Kunduzgi — Pure Crisp White + Luminous Optical Blue + Obsidian Black Ink.
 */
val LightEmePalette = EmePalette(
    isDark = false,
    bgBase = Color(0xFFF2F5FA),
    bgBaseAlt = Color(0xFFE5ECF8),
    bgOrbPrimary = Color(0xFF3B82F6).copy(alpha = 0.22f),
    bgOrbSecondary = Color(0xFF38BDF8).copy(alpha = 0.14f),
    bgOrbTertiary = Color(0xFFFFFFFF).copy(alpha = 0.90f),
    glassSurface = Color.White.copy(alpha = 0.80f),
    glassSurfaceHigh = Color.White.copy(alpha = 0.90f),
    glassSurfaceElevated = Color.White.copy(alpha = 0.96f),
    glassSurfaceInner = Color(0xFFEBF1FB).copy(alpha = 0.90f),
    glassSheenTop = Color.White.copy(alpha = 0.96f),
    glassSheenBottom = Color(0xFFDBEAFE).copy(alpha = 0.24f),
    glassRimTop = Color.White,
    glassRimBottom = Color(0xFF0F172A).copy(alpha = 0.14f),
    glassBarBgTop = Color.White.copy(alpha = 0.78f),
    glassBarBgBottom = Color(0xFFE8EFFB).copy(alpha = 0.86f),
    glassBarPill = Color(0xFF2563EB).copy(alpha = 0.15f),
    glassBarShadow = Color(0xFF0A1020).copy(alpha = 0.18f),
    hairline = Color(0xFF0F172A).copy(alpha = 0.09f),
    segmentTrack = Color(0xFFDDE5F2).copy(alpha = 0.88f),
    segmentActive = Color(0xFF0A1020),
    primary = BrandCobaltLight,
    primaryBright = Color(0xFF1D4ED8),
    primaryContainer = Color(0xFFDBEAFE),
    primaryBorder = Color(0xFF2563EB),
    onPrimary = Color.White,
    success = BrandSuccessLight,
    successSoft = Color(0xFFD1FAE5),
    danger = BrandDangerLight,
    dangerSoft = Color(0xFFFEE2E2),
    warning = BrandOrangeLight,
    warningSoft = Color(0xFFFEF3C7),
    amber = Color(0xFFB45309),
    textPrimary = Color(0xFF050811),
    textSecondary = Color(0xFF334155),
    textTertiary = Color(0xFF64748B),
    textDisabled = Color(0xFF94A3B8),
    switchTrackOff = Color(0xFFCBD5E1),
    badgePillBg = Color(0xFFE2E8F5),
    fabContainer = BrandDeepNavyLight,
    fabContent = Color.White,
    dialogContainer = Color(0xFFFFFFFF),
    shadowAmbient = Color(0xFF0A1020).copy(alpha = 0.12f)
)
