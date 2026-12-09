package com.messenger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Caducei — дизайн-система 2026
 * Палитра специально не повторяет Telegram (голубой) и WhatsApp (зелёный).
 * Идея: ночной космос + неон-акценты, тёплый человечный вайб.
 */

// Light — "Lavender Mist"
private val CaduceiPrimary = Color(0xFF3B2A8A)      // Midnight Indigo — основной
private val CaduceiOnPrimary = Color.White
private val CaduceiPrimaryContainer = Color(0xFFE9E6FF) // лёгкий лавандовый
private val CaduceiSecondary = Color(0xFF6C5CE7) // Electric Violet
private val CaduceiTertiary = Color(0xFFFF5E78)   // Coral — для записи/алертов
private val CaduceiAccentMint = Color(0xFF00D9C0) // Aqua Mint — online/успех
private val CaduceiBackground = Color(0xFFF8F7FF) // Lavender Mist фон
private val CaduceiSurface = Color.White
private val CaduceiSurfaceVariant = Color(0xFFF0EEFF)
private val CaduceiOutline = Color(0xFFD9D4F5)

// Dark — "Midnight Cosmos"
private val CaduceiDarkPrimary = Color(0xFF9F8BFF)
private val CaduceiDarkOnPrimary = Color(0xFF1A1333)
private val CaduceiDarkPrimaryContainer = Color(0xFF2E245E)
private val CaduceiDarkSecondary = Color(0xFFB69CFF)
private val CaduceiDarkTertiary = Color(0xFFFF7B8A)
private val CaduceiDarkBackground = Color(0xFF0F0C1F)
private val CaduceiDarkSurface = Color(0xFF1A1333)
private val CaduceiDarkSurfaceVariant = Color(0xFF231B44)

private val CaduceiLightColors = lightColorScheme(
    primary = CaduceiPrimary,
    onPrimary = CaduceiOnPrimary,
    primaryContainer = CaduceiPrimaryContainer,
    onPrimaryContainer = CaduceiPrimary,
    secondary = CaduceiSecondary,
    onSecondary = Color.White,
    tertiary = CaduceiTertiary,
    onTertiary = Color.White,
    background = CaduceiBackground,
    onBackground = Color(0xFF1A1333),
    surface = CaduceiSurface,
    onSurface = Color(0xFF1A1333),
    surfaceVariant = CaduceiSurfaceVariant,
    outline = CaduceiOutline,
    error = Color(0xFFD92D20)
)

private val CaduceiDarkColors = darkColorScheme(
    primary = CaduceiDarkPrimary,
    onPrimary = CaduceiDarkOnPrimary,
    primaryContainer = CaduceiDarkPrimaryContainer,
    secondary = CaduceiDarkSecondary,
    tertiary = CaduceiDarkTertiary,
    background = CaduceiDarkBackground,
    onBackground = Color(0xFFF8F7FF),
    surface = CaduceiDarkSurface,
    onSurface = Color(0xFFF0EEFF),
    surfaceVariant = CaduceiDarkSurfaceVariant,
    error = Color(0xFFFF8A8A)
)

@Composable
fun CaduceiTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) CaduceiDarkColors else CaduceiLightColors, content = content)
}

// Backward compat alias
@Composable
fun MessengerTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CaduceiTheme(dark, content)
}

// Public colors for manual use
object CaduceiColors {
    val Indigo = CaduceiPrimary
    val Violet = CaduceiSecondary
    val Coral = CaduceiTertiary
    val Mint = CaduceiAccentMint
    val GradStart = Color(0xFF3B2A8A)
    val GradEnd = Color(0xFF6C5CE7)
    val GradAccent = Color(0xFFFF5E78)
}
