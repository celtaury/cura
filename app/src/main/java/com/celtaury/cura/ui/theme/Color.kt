package com.celtaury.cura.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ── Brand anchors ─────────────────────────────────────────────
val Petrol = Color(0xFF234B54)          // primary brand — buttons, pills, bars
val PetrolDeep = Color(0xFF1E464E)      // dark containers
val PetrolNight = Color(0xFF0D1416)     // dark background
val Mint = Color(0xFF96D3C6)            // dark-mode primary
val Leaf = Color(0xFF6FA287)            // "fresh & clean" celebration green
val LeafContainer = Color(0xFFDFF2E4)
val AccentOrange = Color(0xFFE8833A)    // Photo Compress accent (per Figma)
val AccentOrangeContainer = Color(0xFFFFE8CC)   // light mode card background
val OnAccentOrange = Color(0xFF7A3E0E)
val AccentOrangeContainerDark = Color(0xFF533012) // dark mode card background
val OnAccentOrangeDark = Color(0xFFFFD9B0)

// Semantic accents (light / dark) so feature badges & swipe reveals stay legible in both themes
val KeepGreen = Color(0xFF2E7D32)
val KeepGreenContainer = Color(0xFFE3F7D8)
val KeepGreenContainerDark = Color(0xFF1A3A27)
val OnKeepGreenDark = Color(0xFF9BE6A5)

val StorageBadgeBg = Color(0xFF234B54)
val StorageBadgeBgDark = Color(0xFF1E464E)

// Storage bar: rich multi-stop petrol -> teal -> vibrant lime double-gradient (per prototype)
val StorageFillGradient = Brush.horizontalGradient(
    colors = listOf(
        Color(0xFF1E564F),
        Color(0xFF2C7E6A),
        Color(0xFF45B07C),
        Color(0xFF75DB6F),
        Color(0xFF8CE865)
    )
)

// Home top glow: dual lime-mint ambient aura matching the prototype
val HomeGlowGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFD6F882),
        Color(0xFFB8F4C8),
        Color(0xFFE8FAF1),
        Color(0xFFF4FAF5),
        Color.Transparent
    )
)

// Dark mode home glow: deep atmospheric petrol-emerald glow
val HomeGlowGradientDark = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF194236),
        Color(0xFF122E2B),
        Color(0xFF0F1E1F),
        Color.Transparent
    )
)

// Quick Clean button glow stroke (Shapeframe): vibrant double gradient
val QuickCleanShapeframeStroke = Brush.horizontalGradient(
    colors = listOf(
        Color(0xFF88EA84),
        Color(0xFF56D69E),
        Color(0xFF7FE2B8)
    )
)

// Ambient card surface gradients
val HeroImpactGradient = Brush.linearGradient(
    colors = listOf(
        Color(0xFFDFF2E4),
        Color(0xFFEFF8F2)
    )
)

val HeroImpactGradientDark = Brush.linearGradient(
    colors = listOf(
        Color(0xFF1B3D2E),
        Color(0xFF142920)
    )
)

