package com.medbhasha.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ClinicalLightColorScheme = lightColorScheme(
    primary = MedBhashaColors.ClinicalTeal,
    onPrimary = MedBhashaColors.PureWhite,
    primaryContainer = MedBhashaColors.ClinicalTealContainer,
    onPrimaryContainer = MedBhashaColors.ClinicalTeal,
    secondary = MedBhashaColors.WarningAmberText,
    onSecondary = MedBhashaColors.PureWhite,
    secondaryContainer = MedBhashaColors.WarningAmberBg,
    onSecondaryContainer = MedBhashaColors.WarningAmberText,
    tertiary = MedBhashaColors.SafeGreenText,
    onTertiary = MedBhashaColors.PureWhite,
    tertiaryContainer = MedBhashaColors.SafeGreenBg,
    onTertiaryContainer = MedBhashaColors.SafeGreenText,
    background = MedBhashaColors.AppBackground,
    onBackground = MedBhashaColors.TextPrimary,
    surface = MedBhashaColors.CardSurface,
    onSurface = MedBhashaColors.TextPrimary,
    surfaceVariant = MedBhashaColors.SubtleSurfaceVariant,
    onSurfaceVariant = MedBhashaColors.TextSecondary,
    outline = MedBhashaColors.CardOutline,
    outlineVariant = MedBhashaColors.SubtleSurfaceVariant,
    error = MedBhashaColors.DangerRedText,
    onError = MedBhashaColors.PureWhite,
    errorContainer = MedBhashaColors.DangerRedBg,
    onErrorContainer = MedBhashaColors.DangerRedText,
)

private val ClinicalDarkColorScheme = darkColorScheme(
    primary = MedBhashaColors.DarkClinicalTeal,
    onPrimary = MedBhashaColors.DarkClinicalTealOnPrimary,
    primaryContainer = MedBhashaColors.ClinicalTeal,
    onPrimaryContainer = MedBhashaColors.PureWhite,
    secondary = MedBhashaColors.DarkWarningAmberText,
    onSecondary = MedBhashaColors.DarkWarningAmberBg,
    secondaryContainer = MedBhashaColors.DarkWarningAmberBg,
    onSecondaryContainer = MedBhashaColors.DarkWarningAmberText,
    tertiary = MedBhashaColors.DarkSafeGreenText,
    onTertiary = MedBhashaColors.DarkSafeGreenBg,
    tertiaryContainer = MedBhashaColors.DarkSafeGreenBg,
    onTertiaryContainer = MedBhashaColors.DarkSafeGreenText,
    background = MedBhashaColors.DarkBackground,
    onBackground = MedBhashaColors.DarkTextPrimary,
    surface = MedBhashaColors.DarkCardSurface,
    onSurface = MedBhashaColors.DarkTextPrimary,
    surfaceVariant = MedBhashaColors.DarkSurfaceVariant,
    onSurfaceVariant = MedBhashaColors.DarkTextSecondary,
    outline = MedBhashaColors.DarkOutline,
    outlineVariant = MedBhashaColors.DarkSurfaceVariant,
    error = MedBhashaColors.DarkDangerRedText,
    onError = MedBhashaColors.DarkDangerRedBg,
    errorContainer = MedBhashaColors.DarkDangerRedBg,
    onErrorContainer = MedBhashaColors.DarkDangerRedText,
)

val MedBhashaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun MedBhashaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) ClinicalDarkColorScheme else ClinicalLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = MedBhashaShapes,
        content = content,
    )
}
