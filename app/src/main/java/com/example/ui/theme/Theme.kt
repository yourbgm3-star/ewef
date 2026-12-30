package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalEmeColors = staticCompositionLocalOf { DarkEmePalette }

object EmeThemeTokens {
    val colors: EmePalette
        @Composable
        get() = LocalEmeColors.current
}

private val EmeDarkColorScheme = darkColorScheme(
    primary = DarkEmePalette.primary,
    onPrimary = DarkEmePalette.onPrimary,
    primaryContainer = DarkEmePalette.primaryContainer,
    onPrimaryContainer = DarkEmePalette.primaryBright,
    secondary = DarkEmePalette.success,
    onSecondary = DarkEmePalette.onPrimary,
    secondaryContainer = DarkEmePalette.successSoft,
    onSecondaryContainer = DarkEmePalette.success,
    tertiary = DarkEmePalette.warning,
    onTertiary = DarkEmePalette.onPrimary,
    tertiaryContainer = DarkEmePalette.warningSoft,
    onTertiaryContainer = DarkEmePalette.warning,
    background = DarkEmePalette.bgBase,
    onBackground = DarkEmePalette.textPrimary,
    surface = DarkEmePalette.glassSurfaceHigh,
    onSurface = DarkEmePalette.textPrimary,
    surfaceVariant = DarkEmePalette.glassSurfaceElevated,
    onSurfaceVariant = DarkEmePalette.textSecondary,
    error = DarkEmePalette.danger,
    onError = DarkEmePalette.textPrimary,
    errorContainer = DarkEmePalette.dangerSoft,
    onErrorContainer = DarkEmePalette.danger,
    outline = DarkEmePalette.hairline,
    outlineVariant = DarkEmePalette.glassRimTop
)

private val EmeLightColorScheme = lightColorScheme(
    primary = LightEmePalette.primary,
    onPrimary = LightEmePalette.onPrimary,
    primaryContainer = LightEmePalette.primaryContainer,
    onPrimaryContainer = LightEmePalette.primaryBright,
    secondary = LightEmePalette.success,
    onSecondary = LightEmePalette.onPrimary,
    secondaryContainer = LightEmePalette.successSoft,
    onSecondaryContainer = LightEmePalette.success,
    tertiary = LightEmePalette.warning,
    onTertiary = LightEmePalette.onPrimary,
    tertiaryContainer = LightEmePalette.warningSoft,
    onTertiaryContainer = LightEmePalette.warning,
    background = LightEmePalette.bgBase,
    onBackground = LightEmePalette.textPrimary,
    surface = LightEmePalette.glassSurfaceHigh,
    onSurface = LightEmePalette.textPrimary,
    surfaceVariant = LightEmePalette.glassSurfaceElevated,
    onSurfaceVariant = LightEmePalette.textSecondary,
    error = LightEmePalette.danger,
    onError = LightEmePalette.onPrimary,
    errorContainer = LightEmePalette.dangerSoft,
    onErrorContainer = LightEmePalette.danger,
    outline = LightEmePalette.hairline,
    outlineVariant = LightEmePalette.glassRimBottom
)

val EmeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun EmeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkEmePalette else LightEmePalette
    val colorScheme = if (darkTheme) EmeDarkColorScheme else EmeLightColorScheme

    CompositionLocalProvider(LocalEmeColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = EmeShapes,
            content = content
        )
    }
}
