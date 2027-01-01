package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Light Theme — Nordic Ice & Finnish Blue (User-specified exact tokens)
val LightBackground = Color(0xFFF3F7FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE7EFF6)
val LightOnBackground = Color(0xFF14253D)
val LightOnSurfaceVariant = Color(0xFF4B607A)
val LightPrimary = Color(0xFF1756A9)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFD9E8FF)
val LightOnPrimaryContainer = Color(0xFF0A2E62)
val LightSecondary = Color(0xFF0F766E)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFCCFBF1)
val LightOnSecondaryContainer = Color(0xFF0B3B37)
val LightOutline = Color(0xFFC8D6E5)
val LightOutlineVariant = Color(0xFFDDE7F0)
val LightError = Color(0xFFC81E1E)
val LightErrorContainer = Color(0xFFFEE2E2)
val LightOnErrorContainer = Color(0xFF7F1D1D)

// Dark Theme — Nordic Midnight Fjord (User-specified exact tokens)
val DarkBackground = Color(0xFF0F1B2B)
val DarkSurface = Color(0xFF182A40)
val DarkSurfaceVariant = Color(0xFF213652)
val DarkOnBackground = Color(0xFFE8EEF6)
val DarkOnSurfaceVariant = Color(0xFFA2B5CC)
val DarkPrimary = Color(0xFF85BAFF)
val DarkOnPrimary = Color(0xFF07264D)
val DarkPrimaryContainer = Color(0xFF1B3F6E)
val DarkOnPrimaryContainer = Color(0xFFD9E8FF)
val DarkSecondary = Color(0xFF5EEAD4)
val DarkOnSecondary = Color(0xFF073632)
val DarkSecondaryContainer = Color(0xFF134E4A)
val DarkOnSecondaryContainer = Color(0xFFCCFBF1)
val DarkOutline = Color(0xFF334B69)
val DarkOutlineVariant = Color(0xFF253B56)
val DarkError = Color(0xFFF87171)
val DarkErrorContainer = Color(0xFF5C1D24)
val DarkOnErrorContainer = Color(0xFFFECACA)

// Semantic Study & FSRS Rating Tokens
data class SuomiExtendedColors(
    val ratingAgainBg: Color,
    val ratingAgainFg: Color,
    val ratingHardBg: Color,
    val ratingHardFg: Color,
    val ratingGoodBg: Color,
    val ratingGoodFg: Color,
    val ratingEasyBg: Color,
    val ratingEasyFg: Color,
    val newBadgeBg: Color,
    val newBadgeFg: Color,
    val learningBadgeBg: Color,
    val learningBadgeFg: Color,
    val reviewBadgeBg: Color,
    val reviewBadgeFg: Color,
    val leechBadgeBg: Color,
    val leechBadgeFg: Color,
    val streakAccent: Color
)

val LightSuomiExtendedColors = SuomiExtendedColors(
    ratingAgainBg = Color(0xFFFDE8E8),
    ratingAgainFg = Color(0xFFB91C1C),
    ratingHardBg = Color(0xFFFEF3C7),
    ratingHardFg = Color(0xFFB45309),
    ratingGoodBg = Color(0xFFD9E8FF),
    ratingGoodFg = Color(0xFF1756A9),
    ratingEasyBg = Color(0xFFDCFCE7),
    ratingEasyFg = Color(0xFF15803D),
    newBadgeBg = Color(0xFFD9E8FF),
    newBadgeFg = Color(0xFF1756A9),
    learningBadgeBg = Color(0xFFFEF3C7),
    learningBadgeFg = Color(0xFFB45309),
    reviewBadgeBg = Color(0xFFDCFCE7),
    reviewBadgeFg = Color(0xFF15803D),
    leechBadgeBg = Color(0xFFFEE2E2),
    leechBadgeFg = Color(0xFFB91C1C),
    streakAccent = Color(0xFFD97706)
)

val DarkSuomiExtendedColors = SuomiExtendedColors(
    ratingAgainBg = Color(0xFF4A1D24),
    ratingAgainFg = Color(0xFFFCA5A5),
    ratingHardBg = Color(0xFF493414),
    ratingHardFg = Color(0xFFFCD34D),
    ratingGoodBg = Color(0xFF193C6A),
    ratingGoodFg = Color(0xFF85BAFF),
    ratingEasyBg = Color(0xFF143D29),
    ratingEasyFg = Color(0xFF6EE7B7),
    newBadgeBg = Color(0xFF1B3F6E),
    newBadgeFg = Color(0xFF85BAFF),
    learningBadgeBg = Color(0xFF493414),
    learningBadgeFg = Color(0xFFFCD34D),
    reviewBadgeBg = Color(0xFF143D29),
    reviewBadgeFg = Color(0xFF6EE7B7),
    leechBadgeBg = Color(0xFF4A1D24),
    leechBadgeFg = Color(0xFFFCA5A5),
    streakAccent = Color(0xFFFBBF24)
)
