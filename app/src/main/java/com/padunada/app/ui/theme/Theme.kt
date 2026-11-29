package com.padunada.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val PadunadaLightColorScheme = lightColorScheme(
    primary = DeepTeal,
    onPrimary = CreamBackground,
    primaryContainer = LightTeal,
    onPrimaryContainer = CharcoalText,
    secondary = VibrantOrange,
    onSecondary = CardSurface,
    secondaryContainer = OrangeSoftTint,
    onSecondaryContainer = CharcoalText,
    tertiary = LightTeal,
    onTertiary = CharcoalText,
    background = CreamBackground,
    onBackground = CharcoalText,
    surface = CardSurface,
    onSurface = CharcoalText,
    surfaceVariant = SoftBeige,
    onSurfaceVariant = MutedSlate,
    outline = SubtleOutline
)

@Composable
fun PadunadaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PadunadaLightColorScheme,
        typography = PadunadaTypography,
        content = content
    )
}
