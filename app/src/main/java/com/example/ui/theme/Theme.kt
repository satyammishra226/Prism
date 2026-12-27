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
    primary = PrismCoral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5EA),
    onPrimaryContainer = Color(0xFF4B0719),
    secondary = PrismViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEE8FF),
    onSecondaryContainer = Color(0xFF2B1065),
    tertiary = PrismAmber,
    onTertiary = Color.White,
    background = PorcelainBg,
    onBackground = InkPrimary,
    surface = PorcelainSurface,
    onSurface = InkPrimary,
    surfaceVariant = PorcelainSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = PorcelainOutline,
    outlineVariant = PorcelainOutlineVariant,
    error = ErrorCrimson,
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = PrismCoral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A1320),
    onPrimaryContainer = Color(0xFFFFD9E0),
    secondary = PrismViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2C1D4F),
    onSecondaryContainer = Color(0xFFE7DEFF),
    tertiary = PrismAmber,
    onTertiary = Color(0xFF2E1200),
    background = ObsidianBg,
    onBackground = ChalkPrimary,
    surface = ObsidianSurface,
    onSurface = ChalkPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ChalkSecondary,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = Color(0xFFFF6B81),
    onError = Color(0xFF2B020A),
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PrismTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
