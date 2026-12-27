package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand Sunset Prism Accents
val PrismCoral = Color(0xFFFF4D67)
val PrismAmber = Color(0xFFFF8A3D)
val PrismViolet = Color(0xFF8B5CF6)
val PrismBerry = Color(0xFFE03E7D)

// Light Theme — Warm Porcelain Gallery
val PorcelainBg = Color(0xFFFAF8F5)
val PorcelainSurface = Color(0xFFFFFFFF)
val PorcelainSurfaceVariant = Color(0xFFF2EFE9)
val PorcelainOutline = Color(0xFFE5DFD5)
val PorcelainOutlineVariant = Color(0xFFEEE9E1)
val InkPrimary = Color(0xFF141318)
val InkSecondary = Color(0xFF5D5965)
val InkMuted = Color(0xFF8E8997)

// Dark Theme — True Editorial Obsidian
val ObsidianBg = Color(0xFF0A0A0E)
val ObsidianSurface = Color(0xFF13131A)
val ObsidianSurfaceVariant = Color(0xFF1D1C26)
val ObsidianOutline = Color(0xFF2B2A38)
val ObsidianOutlineVariant = Color(0xFF21202B)
val ChalkPrimary = Color(0xFFF7F5F2)
val ChalkSecondary = Color(0xFFB5B0BE)
val ChalkMuted = Color(0xFF7B7686)

val LikeRed = Color(0xFFFF385C)
val SuccessMint = Color(0xFF10B981)
val ErrorCrimson = Color(0xFFD92D4E)

val PrismStoryBrush = Brush.linearGradient(
    colors = listOf(PrismViolet, PrismBerry, PrismCoral, PrismAmber)
)

val PrismButtonBrush = Brush.horizontalGradient(
    colors = listOf(PrismCoral, PrismAmber)
)

val StoryPaletteGradients: List<List<Color>> = listOf(
    listOf(Color(0xFF16132B), Color(0xFF3E1E68), Color(0xFFFF4D67)), // Twilight Prism
    listOf(Color(0xFFFF5F6D), Color(0xFFFF9966)),                    // Sunset Glow
    listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364)), // Midnight Ocean
    listOf(Color(0xFF4776E6), Color(0xFF8E54E9)),                    // Electric Iris
    listOf(Color(0xFF11998E), Color(0xFF38EF7D)),                    // Emerald Mist
    listOf(Color(0xFF232526), Color(0xFF414345)),                    // Charcoal Mono
)
