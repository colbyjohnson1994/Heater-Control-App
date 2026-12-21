package com.colby.garageheater.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Warm "heater" palette
val HeatOrange = Color(0xFFEF6C00)
val HeatOrangeDark = Color(0xFFFF8D42)
val EmberRed = Color(0xFFD84315)
val CoolBlue = Color(0xFF29B6F6)
val WarmBackground = Color(0xFFFFF8E1)

private val LightColors = lightColorScheme(
    primary = HeatOrange,
    secondary = CoolBlue,
    tertiary = EmberRed,
    background = Color(0xFFFFFDF7),
    surface = Color(0xFFFFFDF7),
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F)
)

private val DarkColors = darkColorScheme(
    primary = HeatOrangeDark,
    secondary = Color(0xFF80D8F8),
    tertiary = Color(0xFFFF8A65),
    background = Color(0xFF171212),
    surface = Color(0xFF211B1B),
    onBackground = Color(0xFFECE1DF),
    onSurface = Color(0xFFECE1DF)
)

@Composable
fun GarageHeaterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, content = content)
}