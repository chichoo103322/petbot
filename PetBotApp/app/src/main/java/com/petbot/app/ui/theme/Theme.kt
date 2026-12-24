package com.petbot.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PetBotLightColorScheme = lightColorScheme(
    primary = CoralPrimary,
    onPrimary = Color.White,
    primaryContainer = CoralPrimaryLight,
    onPrimaryContainer = CoralPrimaryDark,
    secondary = MintSecondary,
    onSecondary = Color.White,
    secondaryContainer = MintSecondaryLight,
    onSecondaryContainer = Color(0xFF146B5F),
    background = AppBackground,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFF1F3F6),
    onSurfaceVariant = TextSecondary,
    error = StatusAlert,
    onError = Color.White
)

@Composable
fun PetBotTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PetBotLightColorScheme,
        typography = PetBotTypography,
        content = content
    )
}
