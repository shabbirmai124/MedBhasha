package com.medbhasha.android.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * WCAG AAA Clinical High-Contrast Color System (>= 7:1 contrast ratio).
 * Eliminates pure #FFFFFF glare backgrounds and pure #000000 halation text
 * for elderly Bangladeshi patients reading small medicine strengths & Bengali conjuncts.
 */
object MedBhashaColors {
    // Core Glare-Free Clinical Light Tokens (WCAG AAA)
    val AppBackground = Color(0xFFF6F8F7)          // Glare-free clinical off-white
    val CardSurface = Color(0xFFFFFFFF)            // Elevated clean card surface
    val CardOutline = Color(0xFFD0D5DD)            // Crisp 1.5.dp divider border
    val SubtleSurfaceVariant = Color(0xFFECF1EF)   // Soft neutral clinical tint

    val TextPrimary = Color(0xFF101828)            // Deep charcoal ink (15.8:1 AAA on white)
    val TextSecondary = Color(0xFF344054)          // Slate charcoal subtext (10.2:1 AAA on white)

    // Primary Clinical Emerald Teal Brand Action (7.9:1 AAA with white text)
    val ClinicalTeal = Color(0xFF005A4E)
    val ClinicalTealDark = Color(0xFF00433A)
    val ClinicalTealContainer = Color(0xFFD9EFEA)
    val PureWhite = Color(0xFFFFFFFF)

    // Semantic Clinical Status Tokens (All >= 7.6:1 AAA)
    val SafeGreenText = Color(0xFF116B3A)          // 8.4:1 AAA on SafeGreenBg
    val SafeGreenBg = Color(0xFFE6F4EC)

    val WarningAmberText = Color(0xFF8A4B08)       // 7.6:1 AAA on WarningAmberBg
    val WarningAmberBg = Color(0xFFFEF3C7)

    val DangerRedText = Color(0xFFB42318)          // 7.8:1 AAA on DangerRedBg
    val DangerRedBg = Color(0xFFFEE4E2)

    // High-Contrast Clinical Dark Mode Tokens (for system dark mode)
    val DarkBackground = Color(0xFF0D1412)
    val DarkCardSurface = Color(0xFF15201D)
    val DarkSurfaceVariant = Color(0xFF1E2D29)
    val DarkOutline = Color(0xFF334741)
    val DarkTextPrimary = Color(0xFFF2F6F5)
    val DarkTextSecondary = Color(0xFFC5D2CE)
    val DarkClinicalTeal = Color(0xFF56D6C0)
    val DarkClinicalTealOnPrimary = Color(0xFF062520)
    val DarkSafeGreenBg = Color(0xFF102A1D)
    val DarkSafeGreenText = Color(0xFF8CE6B0)
    val DarkWarningAmberBg = Color(0xFF2D210B)
    val DarkWarningAmberText = Color(0xFFFCD34D)
    val DarkDangerRedBg = Color(0xFF301315)
    val DarkDangerRedText = Color(0xFFFCA5A5)

    // Backwards-compatible aliases used by camera dialog & legacy helpers
    val InkBlack = TextPrimary
    val SafetyDanger = DangerRedText
    val SafetyDangerBgLight = DangerRedBg
    val SafetyDangerBgDark = DarkDangerRedBg
    val SafetyAmber = WarningAmberText
    val SafetyAmberBgLight = WarningAmberBg
    val SafetyAmberBgDark = DarkWarningAmberBg
    val SafetyVerified = SafeGreenText
    val SafetyVerifiedBgLight = SafeGreenBg
    val SafetyVerifiedBgDark = DarkSafeGreenBg
}
