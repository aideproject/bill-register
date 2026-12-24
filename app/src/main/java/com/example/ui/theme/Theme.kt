package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = BlueprintNavy,
    onPrimary = Color.White,
    primaryContainer = BlueprintSky,
    onPrimaryContainer = BlueprintNavyDark,
    secondary = BlueprintTeal,
    onSecondary = Color.White,
    secondaryContainer = PaperSand,
    onSecondaryContainer = InkPrimary,
    tertiary = AmberPending,
    onTertiary = Color.White,
    tertiaryContainer = AmberPendingBg,
    onTertiaryContainer = Color(0xFF78350F),
    background = PaperIvory,
    onBackground = InkPrimary,
    surface = PaperWhite,
    onSurface = InkPrimary,
    surfaceVariant = PaperSand,
    onSurfaceVariant = InkSecondary,
    outline = LedgerBorder,
    outlineVariant = Color(0xFFEAE8E1),
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorCrimsonBg,
    onErrorContainer = ErrorCrimson
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7EC0EE),
    onPrimary = BlueprintNavyDark,
    primaryContainer = BlueprintSkyDark,
    onPrimaryContainer = Color(0xFFE2F1FC),
    secondary = Color(0xFF6BB7D4),
    onSecondary = Color(0xFF062533),
    secondaryContainer = DarkSurfaceElevated,
    onSecondaryContainer = DarkInk,
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = AmberPendingDarkBg,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = DarkCanvas,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkInkSecondary,
    outline = LedgerBorderDark,
    outlineVariant = Color(0xFF1F2F3E),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF451212),
    onErrorContainer = Color(0xFFFECACA)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun BillRegisterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
