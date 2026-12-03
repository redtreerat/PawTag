package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Brand & Surface Tokens — Synth-Plush Twilight Palette
val TwilightAbyss = Color(0xFF0E0B1A)
val TwilightSurface = Color(0xFF161229)
val TwilightCard = Color(0xFF1F1A38)
val TwilightCardElevated = Color(0xFF2A234A)
val TwilightOutline = Color(0xFF3E3568)

val SunsetCoral = Color(0xFFFF6B4A)
val SunsetCoralDeep = Color(0xFFCC4528)
val SunsetCoralSoft = Color(0xFFFFB5A3)

val ElectricTeal = Color(0xFF2EE6D6)
val ElectricTealDeep = Color(0xFF008F84)
val ElectricTealContainer = Color(0xFF103E42)

val PlushLavender = Color(0xFFC28CFF)
val PlushLavenderDeep = Color(0xFF6B3EC4)
val PlushLavenderContainer = Color(0xFF33215A)

val StarlightWhite = Color(0xFFF6F3FF)
val MistLavender = Color(0xFFB9B0D9)

// Light Mode Surfaces
val CloudCanvas = Color(0xFFF8F5FF)
val CloudSurface = Color(0xFFFFFFFF)
val CloudCard = Color(0xFFF1ECFE)
val CloudOutline = Color(0xFFD6CBEF)
val InkDeep = Color(0xFF18122E)
val InkMuted = Color(0xFF564D73)

// Social Brand Accents
val TelegramBlue = Color(0xFF2AABEE)
val DiscordBlurple = Color(0xFF5865F2)

data class SonaAccentPreset(
    val key: String,
    val label: String,
    val primary: Color,
    val secondary: Color,
)

object SonaAccentPalette {
    val presets: List<SonaAccentPreset> = listOf(
        SonaAccentPreset("coral", "Sunset Fox", Color(0xFFFF6B4A), Color(0xFFFF9F68)),
        SonaAccentPreset("teal", "Electric Teal", Color(0xFF2EE6D6), Color(0xFF38BDF8)),
        SonaAccentPreset("lavender", "Plush Violet", Color(0xFFC28CFF), Color(0xFFF472B6)),
        SonaAccentPreset("amber", "Golden Sun", Color(0xFFFFB830), Color(0xFFFF6B4A)),
        SonaAccentPreset("mint", "Mint Dragon", Color(0xFF34D399), Color(0xFF2EE6D6)),
        SonaAccentPreset("berry", "Neon Berry", Color(0xFFFF4D8D), Color(0xFFC28CFF)),
        SonaAccentPreset("arctic", "Arctic Wolf", Color(0xFF60A5FA), Color(0xFF2EE6D6)),
        SonaAccentPreset("crimson", "Ember Red", Color(0xFFF43F5E), Color(0xFFFF8A4C)),
    )

    fun resolve(key: String): SonaAccentPreset =
        presets.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: presets.first()
}
