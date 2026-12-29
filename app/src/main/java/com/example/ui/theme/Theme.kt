package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LivingSeasonsColorScheme = darkColorScheme(
    primary = HearthAmber,
    onPrimary = AlpineInk,
    primaryContainer = HearthAmberDim,
    onPrimaryContainer = AlpineInk,
    secondary = FrostCyan,
    onSecondary = AlpineInk,
    secondaryContainer = MistSurface,
    onSecondaryContainer = SnowText,
    tertiary = PineSage,
    onTertiary = AlpineInk,
    background = AlpineInk,
    onBackground = SnowText,
    surface = TwilightSlate,
    onSurface = SnowText,
    surfaceVariant = DeepFjord,
    onSurfaceVariant = MistText,
    outline = FrostedBorder,
    outlineVariant = Color(0x22FFFFFF),
    error = Color(0xFFFF8F7C),
    onError = AlpineInk
)

@Composable
fun LivingSeasonsTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LivingSeasonsColorScheme,
        typography = Typography,
        content = content
    )
}
